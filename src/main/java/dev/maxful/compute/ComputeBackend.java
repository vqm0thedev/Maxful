package dev.maxful.compute;

import dev.maxful.cull.OccupancyGrid;

import java.util.BitSet;

/** Batch number-crunching that can run on the CPU or on a GPU. Call from worker threads only. */
public interface ComputeBackend extends AutoCloseable {
	String name();

	/**
	 * Occlusion-tests {@code count} boxes ({@code boxes} holds minX,minY,minZ,maxX,maxY,maxZ per box, world space).
	 * @param camera world-space camera x,y,z
	 * @return bit i set = box i visible
	 */
	BitSet cull(OccupancyGrid grid, float[] camera, float[] boxes, int count);

	@Override
	void close();
}
