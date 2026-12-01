package dev.maxful.bench;

import com.google.gson.JsonObject;

import java.util.Arrays;

/** Collects frame times. Not thread safe: record from the render thread only. */
public final class FrameStats {
	private long[] times = new long[4096];
	private int count;

	public void record(long frameNanos) {
		if (count == times.length) times = Arrays.copyOf(times, count * 2);
		times[count++] = frameNanos;
	}

	public int frames() { return count; }

	public void reset() { count = 0; }

	public double avgFps() {
		if (count == 0) return 0;
		long total = 0;
		for (int i = 0; i < count; i++) total += times[i];
		return count / (total / 1e9);
	}

	/** Average FPS over the slowest 1% of frames (at least one frame). */
	public double low1Fps() { return lowFps(0.01); }

	public double low01Fps() { return lowFps(0.001); }

	private double lowFps(double fraction) {
		if (count == 0) return 0;
		long[] s = sorted();
		int n = Math.max(1, (int) Math.floor(count * fraction));
		long total = 0;
		for (int i = count - n; i < count; i++) total += s[i];
		return n / (total / 1e9);
	}

	/** Frame time in ms at percentile p (0–100, nearest rank). */
	public double percentileMs(double p) {
		if (count == 0) return 0;
		long[] s = sorted();
		int idx = (int) Math.ceil(p / 100.0 * count) - 1;
		idx = Math.max(0, Math.min(count - 1, idx));
		return s[idx] / 1e6;
	}

	private long[] sorted() {
		long[] s = Arrays.copyOf(times, count);
		Arrays.sort(s);
		return s;
	}

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("frames", count);
		o.addProperty("avgFps", avgFps());
		o.addProperty("low1Fps", low1Fps());
		o.addProperty("low01Fps", low01Fps());
		o.addProperty("p50Ms", percentileMs(50));
		o.addProperty("p99Ms", percentileMs(99));
		o.addProperty("maxMs", percentileMs(100));
		return o;
	}
}
