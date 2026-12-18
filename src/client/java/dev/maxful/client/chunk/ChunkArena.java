package dev.maxful.client.chunk;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.maxful.Maxful;
import dev.maxful.arena.VertexArena;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared GPU vertex memory for chunk meshes: a few big buffers (pages) created once, sub-allocated per
 * section layer. Uploading a mesh is a write into an existing buffer — no buffer creation, no driver allocation.
 */
public final class ChunkArena {
	public static final int STRIDE = DefaultVertexFormat.BLOCK.getVertexSize();
	private static final long PAGE_BYTES = 64L << 20;
	/** usage flags vanilla uses for section vertex buffers: VERTEX | COPY_DST */
	private static final int USAGE = GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST;

	public record Slice(GpuBuffer page, VertexArena.Allocation allocation) {
		public int baseVertex() { return allocation.offset(); }
	}

	private static VertexArena arena;
	private static final List<GpuBuffer> pages = new ArrayList<>();
	private static int failures;

	private ChunkArena() {}

	public static boolean enabled() {
		return Maxful.config().chunkArena && !Maxful.isLoaded("sodium");
	}

	/** Render thread. Writes {@code vertices} into a fresh slice; null if it doesn't fit (caller falls back). */
	public static synchronized Slice allocate(ByteBuffer vertices) {
		int bytes = vertices.remaining();
		if (bytes == 0 || bytes % STRIDE != 0) return null;
		if (arena == null) arena = new VertexArena((int) (PAGE_BYTES / STRIDE), Math.max(1, Maxful.config().chunkArenaMaxPages));
		VertexArena.Allocation a = arena.allocate(bytes / STRIDE);
		if (a == null) {
			failures++;
			return null;
		}
		while (pages.size() <= a.page()) {
			int n = pages.size();
			pages.add(RenderSystem.getDevice().createBuffer(() -> "Maxful chunk arena page " + n, USAGE, PAGE_BYTES));
		}
		Slice s = new Slice(pages.get(a.page()), a);
		write(s, vertices);
		return s;
	}

	/**
	 * Render thread. Rewrites an existing slice in place (the new mesh must fit).
	 * The bytes go into this frame's staging buffer (one the GPU finished with frames ago), then a GPU-side copy moves
	 * them into the page. Writing straight into a page the GPU is drawing from makes the driver stall or shadow-copy.
	 */
	public static void write(Slice s, ByteBuffer vertices) {
		frameBytes += vertices.remaining();
		var enc = RenderSystem.getDevice().createCommandEncoder();
		var dst = s.page.slice((long) s.allocation.offset() * STRIDE, vertices.remaining());
		int bytes = vertices.remaining();
		GpuBuffer staging = stagingFor(bytes);
		if (staging == null) {
			enc.writeToBuffer(dst, vertices);
			return;
		}
		long off = stagingUsed - bytes;
		enc.writeToBuffer(staging.slice(off, bytes), vertices);
		enc.copyToBuffer(staging.slice(off, bytes), dst);
	}

	// ---- staging ring: one buffer per frame, reused every STAGING_FRAMES frames ----
	private static final int STAGING_FRAMES = 4;
	private static final long STAGING_BYTES = 8L << 20;
	private static final GpuBuffer[] staging = new GpuBuffer[STAGING_FRAMES];
	private static int stagingFrame;
	private static long stagingUsed;

	/** Once per frame, before uploads. */
	private static long frameBytes;

	/** Vertex bytes uploaded since {@link #beginFrame()}. */
	public static long frameBytes() { return frameBytes; }

	public static void beginFrame() {
		frameBytes = 0;
		stagingFrame = (stagingFrame + 1) % STAGING_FRAMES;
		stagingUsed = 0;
	}

	private static GpuBuffer stagingFor(int bytes) {
		if (bytes > STAGING_BYTES || stagingUsed + bytes > STAGING_BYTES) return null;
		GpuBuffer b = staging[stagingFrame];
		if (b == null) {
			int n = stagingFrame;
			b = staging[n] = RenderSystem.getDevice().createBuffer(() -> "Maxful chunk staging " + n,
					GpuBuffer.USAGE_COPY_SRC | GpuBuffer.USAGE_COPY_DST, STAGING_BYTES);
		}
		stagingUsed += bytes;
		return b;
	}

	public static boolean fits(Slice s, ByteBuffer vertices) {
		return (long) s.allocation.count() * STRIDE >= vertices.remaining();
	}

	public static synchronized void free(Slice s) {
		if (arena != null) arena.free(s.allocation);
	}

	public static synchronized void releaseUnused() {
		if (arena == null || arena.usedVertices() != 0) return;
		for (GpuBuffer page : pages) page.close();
		pages.clear();
		arena = null;
		for (int i = 0; i < staging.length; i++) {
			if (staging[i] != null) staging[i].close();
			staging[i] = null;
		}
		stagingUsed = 0;
	}

	public static synchronized String stats() {
		if (arena == null) return "arena unused";
		return String.format(java.util.Locale.ROOT, "arena pages=%d used=%dMB fallbacks=%d",
				arena.pages(), arena.usedVertices() * STRIDE >> 20, failures);
	}
}
