package dev.maxful.client.bench;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/**
 * GPU time of each frame's world rendering, via GL_TIMESTAMP queries placed before and after GameRenderer.render.
 * Results are read RING frames later so the CPU never waits for them. Render thread only, benchmark runs only.
 */
public final class GpuTimer {
	private static final int RING = 8;
	private static int[] begin, end;
	private static final long[] frameOf = new long[RING];
	private static long frame;

	private GpuTimer() {}

	public static void beginFrame() {
		if (begin == null) {
			begin = new int[RING];
			end = new int[RING];
			GL15.glGenQueries(begin);
			GL15.glGenQueries(end);
			java.util.Arrays.fill(frameOf, -1);
		}
		frame++;
		int slot = (int) (frame % RING);
		// collect the result written RING frames ago into that frame's row
		if (frameOf[slot] >= 0 && GL15.glGetQueryObjecti(end[slot], GL15.GL_QUERY_RESULT_AVAILABLE) != 0) {
			long ns = GL33.glGetQueryObjecti64(end[slot], GL15.GL_QUERY_RESULT) - GL33.glGetQueryObjecti64(begin[slot], GL15.GL_QUERY_RESULT);
			FramePhases.setGpu(frameOf[slot], ns);
		}
		frameOf[slot] = FramePhases.currentFrameIndex();
		GL33.glQueryCounter(begin[slot], GL33.GL_TIMESTAMP);
	}

	public static void endFrame() {
		if (begin == null) return;
		GL33.glQueryCounter(end[(int) (frame % RING)], GL33.GL_TIMESTAMP);
	}
}
