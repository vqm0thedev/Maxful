package dev.maxful.client.cull;

import dev.maxful.client.mixin.cull.FrustumAccessor;
import dev.maxful.client.mixin.cull.ParticlePositionAccessor;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Util;

import java.util.Collection;
import java.util.concurrent.RejectedExecutionException;

/** Partitions a dense group in iterator order. The worker sees coordinates only. */
public final class ParticleBatches {
	private static final int BATCH = 64;
	private static final int MIN_PARTICLES = BATCH * 16;
	private static final double EPSILON = 0.001;

	private record Snapshot(long revision, int count, double[] bounds) {}

	private volatile Snapshot finished;
	private volatile boolean busy;
	private double[] positions = new double[0];
	private Snapshot active;
	private int[] visibility = new int[0];

	public void prepare(Collection<? extends Particle> particles, long revision, Frustum frustum) {
		active = null;
		int size = particles.size();
		if (size < MIN_PARTICLES) return;
		Snapshot snapshot = finished;
		if (snapshot != null && snapshot.revision == revision && snapshot.count == size) {
			active = snapshot;
			int batches = snapshot.bounds.length / 6;
			if (visibility.length < batches) visibility = new int[batches];
			FrustumAccessor planes = (FrustumAccessor) frustum;
			for (int batch = 0; batch < batches; batch++) {
				int o = batch * 6;
				double[] b = snapshot.bounds;
				visibility[batch] = planes.maxful$testBox(b[o] - EPSILON, b[o + 1] - EPSILON, b[o + 2] - EPSILON,
						b[o + 3] + EPSILON, b[o + 4] + EPSILON, b[o + 5] + EPSILON);
			}
		} else if (!busy) {
			capture(particles, revision, size);
		}
	}

	/** -1 uses the original per-particle test, 0 is outside, 1 is inside. */
	public int test(int index, double x, double y, double z) {
		if (active == null || index >= active.count) return -1;
		int batch = index / BATCH;
		int result = visibility[batch];
		if (result == -1) return -1;
		int o = batch * 6;
		double[] b = active.bounds;
		if (!(x >= b[o] && y >= b[o + 1] && z >= b[o + 2]
				&& x <= b[o + 3] && y <= b[o + 4] && z <= b[o + 5])) return -1;
		return result == -2 ? 1 : 0;
	}

	private void capture(Collection<? extends Particle> particles, long revision, int size) {
		if (positions.length < size * 3) positions = new double[size * 3];
		int i = 0;
		for (Particle particle : particles) {
			ParticlePositionAccessor point = (ParticlePositionAccessor) particle;
			positions[i++] = point.maxful$x();
			positions[i++] = point.maxful$y();
			positions[i++] = point.maxful$z();
		}
		double[] points = positions;
		busy = true;
		try {
			Util.backgroundExecutor().execute(() -> {
				try {
					finished = new Snapshot(revision, size, bounds(points, size));
				} finally {
					busy = false;
				}
			});
		} catch (RejectedExecutionException ignored) {
			busy = false;
		}
	}

	private static double[] bounds(double[] points, int count) {
		double[] result = new double[((count + BATCH - 1) / BATCH) * 6];
		for (int first = 0, o = 0; first < count; first += BATCH, o += 6) {
			int p = first * 3;
			for (int axis = 0; axis < 3; axis++) {
				result[o + axis] = result[o + axis + 3] = points[p + axis];
			}
			int end = Math.min(first + BATCH, count) * 3;
			for (p += 3; p < end; p += 3) {
				for (int axis = 0; axis < 3; axis++) {
					double value = points[p + axis];
					result[o + axis] = Math.min(result[o + axis], value);
					result[o + axis + 3] = Math.max(result[o + axis + 3], value);
				}
			}
		}
		return result;
	}
}
