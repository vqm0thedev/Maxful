package dev.maxful.client.bench;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * Per-frame time split into phases, recorded only during a benchmark run. Render thread only.
 * Phases: TASKS (packets + scheduled tasks), TICK (client ticks), GPU_ASYNC (RenderSystem pending tasks),
 * RENDER (GameRenderer.render), SWAP (Window.updateDisplay), OTHER = frame − sum.
 */
public final class FramePhases {
	public static final int TASKS = 0, TICK = 1, GPU_ASYNC = 2, RENDER = 3, SWAP = 4, GPU = 5, COUNT = 6;
	private static final String[] NAMES = {"tasks", "tick", "gpuAsync", "render", "swap", "gpuRender"};

	private static boolean recording;
	private static long[] data = new long[0];
	private static int frames;
	private static final long[] current = new long[COUNT];
	private static final long[] started = new long[COUNT];
	private static long frameStart;
	private static long recordStart;

	private FramePhases() {}

	public static void start() {
		data = new long[(COUNT + 2) * 65536];
		frames = 0;
		recordStart = System.nanoTime();
		frameStart = 0;
		recording = true;
	}

	/** Index the frame now in progress will get when it closes; -1 when not recording. */
	public static long currentFrameIndex() { return recording ? frames : -1; }

	/** GPU time arrives a few frames late; store it into that frame's row. */
	public static void setGpu(long frameIndex, long nanos) {
		if (frameIndex < 0 || frameIndex >= frames) return;
		data[(int) frameIndex * (COUNT + 2) + 2 + GPU] = nanos;
	}

	public static boolean recording() { return recording; }

	public static void cancel() {
		recording = false;
	}

	public static void begin(int phase) {
		if (recording) started[phase] = System.nanoTime();
	}

	public static void end(int phase) {
		if (recording && started[phase] != 0) {
			current[phase] += System.nanoTime() - started[phase];
			started[phase] = 0;
		}
	}

	/** Called at the start of every frame: closes the previous one. */
	public static void frameBoundary() {
		if (!recording) return;
		long now = System.nanoTime();
		if (frameStart != 0) {
			int base = frames * (COUNT + 2);
			if (base + COUNT + 2 > data.length) data = Arrays.copyOf(data, data.length * 2);
			data[base] = frameStart - recordStart;
			data[base + 1] = now - frameStart;
			System.arraycopy(current, 0, data, base + 2, COUNT);
			frames++;
		}
		Arrays.fill(current, 0);
		frameStart = now;
	}

	/** Stops recording and writes one CSV row per frame (milliseconds). */
	public static void stopAndWrite(Path csv) throws IOException {
		recording = false;
		Files.createDirectories(csv.getParent());
		try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(csv))) {
			w.println("t_ms,frame_ms," + String.join(",", NAMES) + ",other");
			for (int f = 0; f < frames; f++) {
				int base = f * (COUNT + 2);
				long sum = 0;
				StringBuilder sb = new StringBuilder();
				sb.append(String.format(java.util.Locale.ROOT, "%.2f,%.3f", data[base] / 1e6, data[base + 1] / 1e6));
				for (int p = 0; p < COUNT; p++) {
					if (p != GPU) sum += data[base + 2 + p];
					sb.append(String.format(java.util.Locale.ROOT, ",%.3f", data[base + 2 + p] / 1e6));
				}
				sb.append(String.format(java.util.Locale.ROOT, ",%.3f", (data[base + 1] - sum) / 1e6));
				w.println(sb);
			}
		}
	}
}
