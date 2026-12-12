package dev.maxful.compute;

import dev.maxful.cull.OccupancyGrid;
import dev.maxful.cull.Raycaster;

import java.util.BitSet;
import java.util.concurrent.ForkJoinPool;
import java.util.stream.IntStream;

/** Runs on CPU worker threads (own pool so it never competes with the common pool used by chunk loading). */
public final class CpuBackend implements ComputeBackend {
	private static final int CHUNK = Long.SIZE;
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
		if (pool == null || count < CHUNK * 2) {
			BitSet out = new BitSet(count);
			for (int i = 0; i < count; i++) {
				if (Raycaster.visible(g, cam[0], cam[1], cam[2], boxes, i * 6)) out.set(i);
			}
			return out;
		}
		int chunks = (count + CHUNK - 1) / CHUNK;
		long[] words = new long[chunks];
		pool.submit(() -> IntStream.range(0, chunks).parallel().forEach(c -> {
			int first = c * CHUNK;
			int end = Math.min(count, first + CHUNK);
			long word = 0;
			for (int i = first; i < end; i++) {
				if (Raycaster.visible(g, cam[0], cam[1], cam[2], boxes, i * 6)) word |= 1L << (i - first);
			}
			words[c] = word;
		})).join();
		return BitSet.valueOf(words);
	}

	@Override
	public void close() {
		if (pool != null) pool.shutdownNow();
	}
}
