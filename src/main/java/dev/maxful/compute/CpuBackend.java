package dev.maxful.compute;

import dev.maxful.cull.OccupancyGrid;
import dev.maxful.cull.Raycaster;

import java.util.BitSet;
import java.util.concurrent.ForkJoinPool;
import java.util.stream.IntStream;

/** Runs on CPU worker threads (own pool so it never competes with the common pool used by chunk loading). */
public final class CpuBackend implements ComputeBackend {
	private static final int CHUNK = 64;
	private final ForkJoinPool pool;
	private final int threads;

	public CpuBackend(int threads) {
		this.threads = Math.max(1, threads);
		this.pool = this.threads > 1 ? new ForkJoinPool(this.threads) : null;
	}

	@Override
	public String name() { return "cpu(" + threads + " threads)"; }

	@Override
	public BitSet cull(OccupancyGrid g, float[] cam, float[] boxes, int count) {
		BitSet out = new BitSet(count);
		if (pool == null || count < CHUNK * 2) {
			cullRange(g, cam, boxes, 0, count, out);
			return out;
		}
		int chunks = (count + CHUNK - 1) / CHUNK;
		BitSet[] parts = new BitSet[chunks];
		pool.submit(() -> IntStream.range(0, chunks).parallel().forEach(c -> {
			BitSet p = new BitSet();
			cullRange(g, cam, boxes, c * CHUNK, Math.min(count, (c + 1) * CHUNK), p);
			parts[c] = p;
		})).join();
		for (BitSet p : parts) out.or(p);
		return out;
	}

	private static void cullRange(OccupancyGrid g, float[] cam, float[] boxes, int from, int to, BitSet out) {
		float[] box = new float[6];
		for (int i = from; i < to; i++) {
			System.arraycopy(boxes, i * 6, box, 0, 6);
			if (Raycaster.visible(g, cam[0], cam[1], cam[2], box)) out.set(i);
		}
	}

	@Override
	public void close() {
		if (pool != null) pool.shutdownNow();
	}
}
