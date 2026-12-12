package dev.maxful.client.bench;

import dev.maxful.bench.FrameStats;

/** Measures time between frames (start of Minecraft.runTick to the next one). Render thread only. */
public final class FrameClock {
	private static long last;
	private static FrameStats sink;

	private FrameClock() {}

	public static void onFrame() {
		if (sink == null) return;
		long now = System.nanoTime();
		if (last != 0) sink.record(now - last);
		last = now;
	}

	public static void recordInto(FrameStats stats) {
		sink = stats;
		last = stats == null ? 0 : System.nanoTime();
	}
}
