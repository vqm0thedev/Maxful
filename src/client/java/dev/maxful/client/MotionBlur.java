package dev.maxful.client;

import com.mojang.blaze3d.opengl.GlTexture;
import dev.maxful.Maxful;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL45C.*;

/** Reproject current world pixels into the previous camera before hand and HUD rendering. */
public final class MotionBlur {
	private static final boolean CUSTOM = Maxful.isLoaded("iris") || Maxful.isLoaded("canvas");
	private static final Matrix4f previous = new Matrix4f(), current = new Matrix4f(), transform = new Matrix4f(), inverse = new Matrix4f();
	private static final float[] upload = new float[16];
	private static Vec3 position = Vec3.ZERO;
	private static Object cameraEntity;
	private static long last;
	private static int program, sampler, output, width, height;
	private static boolean failed, checked;

	private MotionBlur() {}

	public static void render(Camera camera, Matrix4f view, Matrix4f projection) {
		Minecraft mc = Minecraft.getInstance();
		float strength = Maxful.config().motionBlurStrength;
		if (!checked) {
			checked = true;
			var caps = GL.getCapabilities();
			Maxful.LOG.info("Motion blur context {} GLSL {} GL45 {} compute {} DSA {} screen {}",
					glGetString(GL_VERSION), glGetString(GL_SHADING_LANGUAGE_VERSION), caps.OpenGL45,
					caps.GL_ARB_compute_shader, caps.GL_ARB_direct_state_access, mc.screen);
			if (!(caps.OpenGL45 || (caps.GL_ARB_compute_shader && caps.GL_ARB_shader_image_load_store
					&& caps.GL_ARB_shading_language_420pack && caps.GL_ARB_explicit_uniform_location
					&& caps.GL_ARB_direct_state_access && caps.GL_ARB_copy_image && caps.GL_ARB_separate_shader_objects))) {
				failed = true;
			}
		}
		if (!mc.isWindowActive() || mc.getWindow().isMinimized() || CUSTOM || failed || strength <= 0 || mc.screen != null || mc.getOverlay() != null
				|| mc.gameRenderer.isPanoramicMode()) {
			last = 0;
			return;
		}
		var target = mc.getMainRenderTarget();
		if (!(target.getColorTexture() instanceof GlTexture color)
				|| !(target.getDepthTexture() instanceof GlTexture depth)) return;
		long now = System.nanoTime();
		float seconds = (now - last) * 1e-9f;
		Vec3 next = camera.position();
		Vec3 delta = next.subtract(position);
		current.set(projection).mul(view);
		boolean continuous = last != 0 && seconds > 0 && seconds < 0.1f && delta.lengthSqr() < 16
				&& cameraEntity == mc.getCameraEntity() && width == target.width && height == target.height;
		if (continuous && (delta.lengthSqr() > 1e-12 || !previous.equals(current, 1e-6f))) {
			// Minecraft uses camera-relative coordinates. Subtract positions in double precision first.
			transform.set(previous).translate((float) delta.x, (float) delta.y, (float) delta.z)
					.mul(current.invert(inverse));
			try {
				if (transform.isFinite()) dispatch(color.glId(), depth.glId(), strength / (60f * Math.max(seconds, 0.001f)));
			} catch (IOException | RuntimeException e) {
				failed = true;
				Maxful.LOG.warn("Disabling motion blur for this session", e);
			}
		}
		if (width != target.width || height != target.height) {
			if (output != 0) glDeleteTextures(output);
			output = 0;
			width = target.width;
			height = target.height;
		}
		previous.set(current);
		position = next;
		cameraEntity = mc.getCameraEntity();
		last = now;
	}

	private static void dispatch(int color, int depth, float exposure) throws IOException {
		if (program == 0) {
			try (var stream = MotionBlur.class.getResourceAsStream("/assets/maxful/shaders/motion_blur.comp")) {
				if (stream == null) throw new IOException("Missing motion blur shader");
				program = glCreateShaderProgramv(GL_COMPUTE_SHADER, new String(stream.readAllBytes(), StandardCharsets.UTF_8));
				if (glGetProgrami(program, GL_LINK_STATUS) == 0) throw new IOException(glGetProgramInfoLog(program));
			}
			sampler = glCreateSamplers();
			glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
			glSamplerParameteri(sampler, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
			glSamplerParameteri(sampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
			glSamplerParameteri(sampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
		}
		if (output == 0) {
			output = glCreateTextures(GL_TEXTURE_2D);
			glTextureStorage2D(output, 1, GL_RGBA8, width, height);
			Maxful.LOG.info("Motion blur target ready at {}x{}", width, height);
		}
		int oldProgram = glGetInteger(GL_CURRENT_PROGRAM);
		int oldColor = glGetIntegeri(GL_TEXTURE_BINDING_2D, 12);
		int oldDepth = glGetIntegeri(GL_TEXTURE_BINDING_2D, 13);
		int colorSampler = glGetIntegeri(GL_SAMPLER_BINDING, 12);
		int depthSampler = glGetIntegeri(GL_SAMPLER_BINDING, 13);
		// Avoid taking over an image binding in use by another renderer.
		if (glGetIntegeri(GL_IMAGE_BINDING_NAME, 7) != 0) return;
		try {
			glUseProgram(program);
			glBindTextureUnit(12, color);
			glBindTextureUnit(13, depth);
			glBindSampler(12, sampler);
			glBindSampler(13, sampler);
			glBindImageTexture(7, output, 0, false, 0, GL_WRITE_ONLY, GL_RGBA8);
			glProgramUniformMatrix4fv(program, 0, false, transform.get(upload));
			glProgramUniform1f(program, 4, exposure);
			glDispatchCompute((width + 7) / 8, (height + 7) / 8, 1);
			glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT);
			glCopyImageSubData(output, GL_TEXTURE_2D, 0, 0, 0, 0, color, GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
		} finally {
			glBindImageTexture(7, 0, 0, false, 0, GL_WRITE_ONLY, GL_RGBA8);
			glBindTextureUnit(12, oldColor);
			glBindTextureUnit(13, oldDepth);
			glBindSampler(12, colorSampler);
			glBindSampler(13, depthSampler);
			glUseProgram(oldProgram);
		}
	}

	public static void resetHistory() {
		cameraEntity = null;
		last = 0;
	}

	public static void close() {
		resetHistory();
		if (output != 0) glDeleteTextures(output);
		if (sampler != 0) glDeleteSamplers(sampler);
		if (program != 0) glDeleteProgram(program);
		output = sampler = program = 0;
	}
}
