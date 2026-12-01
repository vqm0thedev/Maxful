package dev.maxful.client.chunk;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.maxful.Maxful;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.joml.Matrix4f;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

/**
 * GPU occlusion culling of chunk sections (Hi-Z). After opaque terrain is drawn, its depth buffer is reduced into a
 * max-depth pyramid and every drawn section's box is tested against it by a compute shader. Results come back a
 * few frames later through a persistently mapped buffer guarded by a fence (the CPU never waits) and hide sections
 * only while the camera, projection, viewport and terrain meshes still match the tested frame.
 * Raw OpenGL on the render thread; every piece of GL state touched is restored or unused by vanilla.
 */
public final class GpuSectionCuller {
	private static final int RING = 3, MAX_SECTIONS = 65536;
	private static final int SAMPLER_UNIT = 13;
	private static final int REFRESH_FRAMES = 24;
	private static final float BOX_PADDING = 1;
	/** Sections closer than this (blocks, box to camera) are never culled. */
	private static final float NEAR_KEEP = 24;

	private static boolean initFailed, ready;
	private static int progFirst, progDown, progCull, depthSampler, hizSampler;
	private static int uFirstSrc, uFirstDst, uDownSrc, uDownDst, uViewProj, uCount, uDepthSize, uHizLevels;
	private static FloatBuffer boxUpload, matUpload;
	private static int hizTex, hizW, hizH, hizLevels;
	private static final int[] boxBuf = new int[RING], resultBuf = new int[RING];
	private static final IntBuffer[] resultMap = new IntBuffer[RING];
	private static final long[] fence = new long[RING];
	private static final long[][] nodes = new long[RING][];
	private static final int[] counts = new int[RING];
	private static final long[] testView = new long[RING];
	private static int slot;
	private static long frame;

	// this frame's candidates, recorded while vanilla builds its draw list
	private static long[] frameNodes = new long[4096];
	private static float[] frameBoxes = new float[4096 * 8];
	private static int frameCount;
	private static final Matrix4f viewProj = new Matrix4f();
	private static final Matrix4f previousViewProj = new Matrix4f();
	private static final AtomicLong terrainRevision = new AtomicLong();
	private static volatile boolean tracking;
	private static long terrain, view, lastSubmitted, pendingView = -1;
	private static double camX, camY, camZ;
	private static int width, height, stableFrames;
	private static boolean collect, applyHidden;

	// results in use
	private static final LongOpenHashSet hidden = new LongOpenHashSet();
	public static volatile int lastTested, lastHidden;

	private GpuSectionCuller() {}

	public static boolean enabled() {
		return Maxful.config().gpuOcclusionCulling && !initFailed && !Maxful.isLoaded("sodium");
	}

	public static void terrainChanged() {
		if (tracking) terrainRevision.incrementAndGet();
	}

	public static void stopTracking() {
		if (!tracking) return;
		tracking = false;
		collect = applyHidden = false;
		stableFrames = 0;
		view++;
		hidden.clear();
		lastTested = lastHidden = 0;
	}

	/** Start of draw-list construction, after vanilla's render-thread terrain updates. */
	public static void beginFrame(Matrix4f modelView, Matrix4f projection, double cx, double cy, double cz, int w, int h) {
		frame++;
		frameCount = 0;
		projection.mul(modelView, viewProj);
		long revision = terrainRevision.get();
		if (!tracking || cx != camX || cy != camY || cz != camZ || !viewProj.equals(previousViewProj)
				|| w != width || h != height || terrain != revision) {
			tracking = true;
			terrain = revision;
			camX = cx;
			camY = cy;
			camZ = cz;
			width = w;
			height = h;
			previousViewProj.set(viewProj);
			stableFrames = 0;
			view++;
			lastSubmitted = frame - REFRESH_FRAMES;
			hidden.clear();
			lastTested = lastHidden = 0;
		} else {
			stableFrames++;
		}
		if (stableFrames >= 2) pollResults();
		collect = stableFrames >= 2 && w > 0 && h > 0 && pendingView != view
				&& frame - lastSubmitted >= REFRESH_FRAMES;
		if (collect) lastSubmitted = frame;
		// Refresh against a complete opaque pass, so cached omissions never become part of the next test.
		applyHidden = !collect && !hidden.isEmpty();
	}

	/** Whether the draw-list hook has work to do at all for this view. */
	public static boolean activeForSections() {
		return collect || applyHidden;
	}

	public static boolean recordAndShouldHide(long node, int ox, int oy, int oz) {
		if (!collect) return applyHidden && hidden.contains(node) && terrain == terrainRevision.get();

		float lx = (float) (ox - camX), ly = (float) (oy - camY), lz = (float) (oz - camZ);
		float dx = Math.max(Math.max(lx, -(lx + 16)), 0);
		float dy = Math.max(Math.max(ly, -(ly + 16)), 0);
		float dz = Math.max(Math.max(lz, -(lz + 16)), 0);
		if (dx * dx + dy * dy + dz * dz < NEAR_KEEP * NEAR_KEEP || frameCount == MAX_SECTIONS) return false;
		if (frameCount == frameNodes.length) {
			frameNodes = Arrays.copyOf(frameNodes, frameCount * 2);
			frameBoxes = Arrays.copyOf(frameBoxes, frameCount * 16);
		}
		int b = frameCount * 8;
		frameBoxes[b] = lx - BOX_PADDING;
		frameBoxes[b + 1] = ly - BOX_PADDING;
		frameBoxes[b + 2] = lz - BOX_PADDING;
		frameBoxes[b + 4] = lx + 16 + BOX_PADDING;
		frameBoxes[b + 5] = ly + 16 + BOX_PADDING;
		frameBoxes[b + 6] = lz + 16 + BOX_PADDING;
		frameNodes[frameCount++] = node;
		return false;
	}

	/** After opaque terrain is drawn into {@code target}: build the depth pyramid and test this frame's sections. */
	public static void afterOpaque(RenderTarget target) {
		if (!collect || frameCount == 0 || terrain != terrainRevision.get()
				|| width != target.width || height != target.height
				|| !(target.getDepthTexture() instanceof GlTexture depth)) return;
		if (!ready && !init()) return;
		int s = slot;
		if (fence[s] != 0) return; // All slots are polled before a new test. Never wait for space.
		int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		try {
			ensureHiz(target.width, target.height);
			// level 0 from the depth buffer
			GL20.glUseProgram(progFirst);
			ARBDirectStateAccess.glBindTextureUnit(SAMPLER_UNIT, depth.glId());
			GL33.glBindSampler(SAMPLER_UNIT, depthSampler);
			ARBSeparateShaderObjects.glProgramUniform2i(progFirst, uFirstSrc, target.width, target.height);
			ARBSeparateShaderObjects.glProgramUniform2i(progFirst, uFirstDst, hizW, hizH);
			ARBShaderImageLoadStore.glBindImageTexture(0, hizTex, 0, false, 0, GL15.GL_WRITE_ONLY, GL30.GL_R32F);
			ARBComputeShader.glDispatchCompute((hizW + 7) / 8, (hizH + 7) / 8, 1);
			// remaining levels
			GL20.glUseProgram(progDown);
			for (int l = 1; l < hizLevels; l++) {
				ARBShaderImageLoadStore.glMemoryBarrier(ARBShaderImageLoadStore.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
				ARBShaderImageLoadStore.glBindImageTexture(0, hizTex, l - 1, false, 0, GL15.GL_READ_ONLY, GL30.GL_R32F);
				ARBShaderImageLoadStore.glBindImageTexture(1, hizTex, l, false, 0, GL15.GL_WRITE_ONLY, GL30.GL_R32F);
				int w = Math.max(1, hizW >> l), h = Math.max(1, hizH >> l);
				ARBSeparateShaderObjects.glProgramUniform2i(progDown, uDownSrc, Math.max(1, hizW >> (l - 1)), Math.max(1, hizH >> (l - 1)));
				ARBSeparateShaderObjects.glProgramUniform2i(progDown, uDownDst, w, h);
				ARBComputeShader.glDispatchCompute((w + 7) / 8, (h + 7) / 8, 1);
			}
			ARBShaderImageLoadStore.glMemoryBarrier(ARBShaderImageLoadStore.GL_TEXTURE_FETCH_BARRIER_BIT | ARBShaderImageLoadStore.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);

			// section test
			int n = frameCount;
			boxUpload.clear();
			boxUpload.put(frameBoxes, 0, n * 8).flip();
			ARBDirectStateAccess.glNamedBufferSubData(boxBuf[s], 0, boxUpload);
			matUpload.clear();
			viewProj.get(matUpload);
			ARBSeparateShaderObjects.glProgramUniformMatrix4fv(progCull, uViewProj, false, matUpload);
			ARBSeparateShaderObjects.glProgramUniform1ui(progCull, uCount, n);
			ARBSeparateShaderObjects.glProgramUniform2i(progCull, uDepthSize, width, height);
			ARBSeparateShaderObjects.glProgramUniform1i(progCull, uHizLevels, hizLevels);
			GL20.glUseProgram(progCull);
			ARBDirectStateAccess.glBindTextureUnit(SAMPLER_UNIT, hizTex);
			GL33.glBindSampler(SAMPLER_UNIT, hizSampler);
			GL30.glBindBufferBase(ARBShaderStorageBufferObject.GL_SHADER_STORAGE_BUFFER, 5, boxBuf[s]);
			GL30.glBindBufferBase(ARBShaderStorageBufferObject.GL_SHADER_STORAGE_BUFFER, 6, resultBuf[s]);
			ARBComputeShader.glDispatchCompute((n + 63) / 64, 1, 1);
			ARBShaderImageLoadStore.glMemoryBarrier(ARBBufferStorage.GL_CLIENT_MAPPED_BUFFER_BARRIER_BIT);
			fence[s] = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);

			if (nodes[s] == null || nodes[s].length < n) nodes[s] = new long[Math.max(n, 4096)];
			System.arraycopy(frameNodes, 0, nodes[s], 0, n);
			counts[s] = n;
			testView[s] = pendingView = view;
			slot = (slot + 1) % RING;
		} finally {
			GL30.glBindBufferBase(ARBShaderStorageBufferObject.GL_SHADER_STORAGE_BUFFER, 5, 0);
			GL30.glBindBufferBase(ARBShaderStorageBufferObject.GL_SHADER_STORAGE_BUFFER, 6, 0);
			ARBDirectStateAccess.glBindTextureUnit(SAMPLER_UNIT, 0);
			GL33.glBindSampler(SAMPLER_UNIT, 0);
			GL20.glUseProgram(prevProgram);
		}
	}

	private static void pollResults() {
		if (!ready) return;
		for (int s = 0; s < RING; s++) {
			if (fence[s] == 0) continue;
			int status = GL32.glClientWaitSync(fence[s], 0, 0);
			if (status == GL32.GL_TIMEOUT_EXPIRED) continue;
			GL32.glDeleteSync(fence[s]);
			fence[s] = 0;
			if (testView[s] != view) continue;
			pendingView = -1;
			if (status == GL32.GL_WAIT_FAILED) {
				hidden.clear();
				continue;
			}
			hidden.clear();
			IntBuffer result = resultMap[s];
			for (int i = 0; i < counts[s]; i++) {
				if (result.get(i) == 0) hidden.add(nodes[s][i]);
			}
			lastTested = counts[s];
			lastHidden = hidden.size();
		}
	}

	private static void ensureHiz(int w, int h) {
		int nw = Math.max(1, (w + 1) / 2), nh = Math.max(1, (h + 1) / 2);
		if (hizTex != 0 && nw == hizW && nh == hizH) return;
		if (hizTex != 0) GL11.glDeleteTextures(hizTex);
		hizW = nw; hizH = nh;
		hizLevels = 32 - Integer.numberOfLeadingZeros(Math.max(nw, nh));
		hizTex = ARBDirectStateAccess.glCreateTextures(GL11.GL_TEXTURE_2D);
		ARBDirectStateAccess.glTextureStorage2D(hizTex, hizLevels, GL30.GL_R32F, nw, nh);
	}

	private static boolean init() {
		try {
			GLCapabilities caps = GL.getCapabilities();
			Maxful.LOG.info("GL context {} — compute {} imageLS {} ssbo {} bufferStorage {} dsa {} sso {} texStorage {} 420pack {}",
					GL11.glGetString(GL11.GL_VERSION), caps.GL_ARB_compute_shader, caps.GL_ARB_shader_image_load_store,
					caps.GL_ARB_shader_storage_buffer_object, caps.GL_ARB_buffer_storage, caps.GL_ARB_direct_state_access,
					caps.GL_ARB_separate_shader_objects, caps.GL_ARB_texture_storage, caps.GL_ARB_shading_language_420pack);
			if (!(caps.GL_ARB_compute_shader && caps.GL_ARB_shader_image_load_store && caps.GL_ARB_shader_storage_buffer_object
					&& caps.GL_ARB_buffer_storage && caps.GL_ARB_direct_state_access && caps.GL_ARB_separate_shader_objects
					&& caps.GL_ARB_texture_storage && caps.GL_ARB_shading_language_420pack)) {
				throw new IllegalStateException("missing a required OpenGL extension");
			}
			progFirst = program("hiz_first");
			progDown = program("hiz_down");
			progCull = program("section_cull");
			uFirstSrc = GL20.glGetUniformLocation(progFirst, "srcSize");
			uFirstDst = GL20.glGetUniformLocation(progFirst, "dstSize");
			uDownSrc = GL20.glGetUniformLocation(progDown, "srcSize");
			uDownDst = GL20.glGetUniformLocation(progDown, "dstSize");
			uViewProj = GL20.glGetUniformLocation(progCull, "viewProj");
			uCount = GL20.glGetUniformLocation(progCull, "count");
			uDepthSize = GL20.glGetUniformLocation(progCull, "depthSize");
			uHizLevels = GL20.glGetUniformLocation(progCull, "hizLevels");
			boxUpload = MemoryUtil.memAllocFloat(MAX_SECTIONS * 8);
			matUpload = MemoryUtil.memAllocFloat(16);
			depthSampler = createSampler(GL11.GL_NEAREST);
			hizSampler = createSampler(GL11.GL_NEAREST_MIPMAP_NEAREST);
			for (int s = 0; s < RING; s++) {
				boxBuf[s] = ARBDirectStateAccess.glCreateBuffers();
				ARBDirectStateAccess.glNamedBufferStorage(boxBuf[s], (long) MAX_SECTIONS * 32, ARBBufferStorage.GL_DYNAMIC_STORAGE_BIT);
				resultBuf[s] = ARBDirectStateAccess.glCreateBuffers();
				int flags = GL30.GL_MAP_READ_BIT | ARBBufferStorage.GL_MAP_PERSISTENT_BIT | ARBBufferStorage.GL_MAP_COHERENT_BIT;
				ARBDirectStateAccess.glNamedBufferStorage(resultBuf[s], (long) MAX_SECTIONS * 4, flags);
				var mapped = ARBDirectStateAccess.glMapNamedBufferRange(resultBuf[s], 0, (long) MAX_SECTIONS * 4, flags);
				if (mapped == null) throw new IllegalStateException("could not map culling results");
				resultMap[s] = mapped.order(java.nio.ByteOrder.nativeOrder()).asIntBuffer();
			}
			ready = true;
			Maxful.LOG.info("GPU section occlusion culling ready");
			return true;
		} catch (Exception e) {
			initFailed = true;
			Maxful.LOG.warn("GPU section occlusion culling unavailable: {}", e.getMessage());
			return false;
		}
	}

	private static int createSampler(int minFilter) {
		int sampler = GL33.glGenSamplers();
		GL33.glSamplerParameteri(sampler, GL11.GL_TEXTURE_MIN_FILTER, minFilter);
		GL33.glSamplerParameteri(sampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		GL33.glSamplerParameteri(sampler, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
		return sampler;
	}

	private static int program(String name) throws IOException {
		String src;
		try (InputStream in = GpuSectionCuller.class.getResourceAsStream("/assets/maxful/shaders/" + name + ".comp")) {
			if (in == null) throw new IOException(name + ".comp missing");
			src = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		int sh = GL20.glCreateShader(ARBComputeShader.GL_COMPUTE_SHADER);
		GL20.glShaderSource(sh, src);
		GL20.glCompileShader(sh);
		if (GL20.glGetShaderi(sh, GL20.GL_COMPILE_STATUS) == 0) throw new IOException(name + ": " + GL20.glGetShaderInfoLog(sh));
		int p = GL20.glCreateProgram();
		GL20.glAttachShader(p, sh);
		GL20.glLinkProgram(p);
		GL20.glDeleteShader(sh);
		if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IOException(name + ": " + GL20.glGetProgramInfoLog(p));
		return p;
	}
}
