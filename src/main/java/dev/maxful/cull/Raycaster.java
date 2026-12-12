package dev.maxful.cull;

/**
 * Occlusion test by 3D DDA (Amanatides & Woo) through an {@link OccupancyGrid}. All coordinates are in world
 * space as floats; they are converted to grid-local space internally so float precision stays high.
 * This must match {@code assets/maxful/shaders/cull.comp} step for step.
 */
public final class Raycaster {
	/** Corners are pulled this far inward so a corner exactly on a block face doesn't land in that block. */
	private static final float INSET = 0.05f;

	private Raycaster() {}

	/** @param box minX,minY,minZ,maxX,maxY,maxZ (world). True if any sample point is reachable. */
	public static boolean visible(OccupancyGrid g, float camX, float camY, float camZ, float[] box) {
		return visible(g, camX, camY, camZ, box, 0);
	}

	/** Tests a six-float box starting at {@code offset} in a packed array. */
	public static boolean visible(OccupancyGrid g, float camX, float camY, float camZ, float[] boxes, int offset) {
		return visibleLocal(g, camX - g.originX(), camY - g.originY(), camZ - g.originZ(), boxes, offset,
				g.originX(), g.originY(), g.originZ());
	}

	/** Box at {@code boxes[off..off+6)} in world coords; camera already local. */
	static boolean visibleLocal(OccupancyGrid g, float cx, float cy, float cz, float[] b, int off,
								int ox, int oy, int oz) {
		int n = g.size();
		int camCellX = floor(cx), camCellY = floor(cy), camCellZ = floor(cz);
		if (!g.inside(camCellX, camCellY, camCellZ)) return true;
		if (g.opaqueLocal(camCellX, camCellY, camCellZ)) return true;

		float x0 = b[off] - ox + INSET, y0 = b[off + 1] - oy + INSET, z0 = b[off + 2] - oz + INSET;
		float x1 = b[off + 3] - ox - INSET, y1 = b[off + 4] - oy - INSET, z1 = b[off + 5] - oz - INSET;
		if (x1 < x0) { float m = (x0 + x1) * 0.5f; x0 = x1 = m; }
		if (y1 < y0) { float m = (y0 + y1) * 0.5f; y0 = y1 = m; }
		if (z1 < z0) { float m = (z0 + z1) * 0.5f; z0 = z1 = m; }
		// any part of the box outside the grid: we can't prove it hidden
		if (!(x0 >= 0 && y0 >= 0 && z0 >= 0 && x1 < n && y1 < n && z1 < n)) return true;

		if (clear(g, cx, cy, cz, (x0 + x1) * 0.5f, (y0 + y1) * 0.5f, (z0 + z1) * 0.5f)) return true;
		for (int i = 0; i < 8; i++) {
			float tx = (i & 1) == 0 ? x0 : x1;
			float ty = (i & 2) == 0 ? y0 : y1;
			float tz = (i & 4) == 0 ? z0 : z1;
			if (clear(g, cx, cy, cz, tx, ty, tz)) return true;
		}
		return false;
	}

	/** Walks cells from (cx,cy,cz) to (tx,ty,tz). Start and end cells never count as occluders. */
	static boolean clear(OccupancyGrid g, float cx, float cy, float cz, float tx, float ty, float tz) {
		int x = floor(cx), y = floor(cy), z = floor(cz);
		int ex = floor(tx), ey = floor(ty), ez = floor(tz);
		int rx = Math.abs(ex - x), ry = Math.abs(ey - y), rz = Math.abs(ez - z);
		int maxSteps = rx + ry + rz;
		if (maxSteps <= 1) return true;
		float dx = tx - cx, dy = ty - cy, dz = tz - cz;
		int sx = dx > 0 ? 1 : dx < 0 ? -1 : 0;
		int sy = dy > 0 ? 1 : dy < 0 ? -1 : 0;
		int sz = dz > 0 ? 1 : dz < 0 ? -1 : 0;
		float inf = Float.POSITIVE_INFINITY;
		float tdx = sx != 0 ? Math.abs(1f / dx) : inf;
		float tdy = sy != 0 ? Math.abs(1f / dy) : inf;
		float tdz = sz != 0 ? Math.abs(1f / dz) : inf;
		float tmx = rx == 0 ? inf : sx > 0 ? (x + 1 - cx) * tdx : (cx - x) * tdx;
		float tmy = ry == 0 ? inf : sy > 0 ? (y + 1 - cy) * tdy : (cy - y) * tdy;
		float tmz = rz == 0 ? inf : sz > 0 ? (z + 1 - cz) * tdz : (cz - z) * tdz;
		int n = g.size(), index = (y * n + z) * n + x;
		int strideY = sy * n * n, strideZ = sz * n;
		int[] words = g.words();
		for (int step = 1; step < maxSteps; step++) {
			if (tmx < tmy && tmx < tmz) {
				index += sx;
				tmx = --rx > 0 ? tmx + tdx : inf;
			} else if (tmy < tmz) {
				index += strideY;
				tmy = --ry > 0 ? tmy + tdy : inf;
			} else {
				index += strideZ;
				tmz = --rz > 0 ? tmz + tdz : inf;
			}
			if ((words[index >>> 5] & (1 << (index & 31))) != 0) return false;
		}
		return true;
	}

	private static int floor(float v) {
		int i = (int) v;
		return v < i ? i - 1 : i;
	}
}
