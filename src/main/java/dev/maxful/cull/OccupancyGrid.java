package dev.maxful.cull;

import java.util.Arrays;

/**
 * Cubic bitmask of "opaque" blocks around the camera. Stored as int[] so the same array is uploaded to
 * GPU compute backends unchanged. Bit index = (y * size + z) * size + x in local (origin-relative) coords.
 */
public final class OccupancyGrid {
	private final int size;
	private final int[] bits;
	private int originX, originY, originZ;
	private long revision;

	public OccupancyGrid(int size) {
		if (size <= 0 || ((long) size * size * size & 31) != 0) throw new IllegalArgumentException("size^3 must be a multiple of 32");
		this.size = size;
		this.bits = new int[size * size * size / 32];
	}

	public int size() { return size; }
	public int originX() { return originX; }
	public int originY() { return originY; }
	public int originZ() { return originZ; }
	/** Backing words for read-only bulk upload. Mutate the grid through its methods. */
	public int[] words() { return bits; }
	public long revision() { return revision; }

	public void setOrigin(int x, int y, int z) { originX = x; originY = y; originZ = z; }

	public void clear() {
		Arrays.fill(bits, 0);
		revision++;
	}

	/** World coordinates. Outside the grid is ignored. */
	public void set(int wx, int wy, int wz, boolean opaque) {
		setLocal(wx - originX, wy - originY, wz - originZ, opaque);
	}

	public void setLocal(int x, int y, int z, boolean opaque) {
		if (!inside(x, y, z)) return;
		int i = (y * size + z) * size + x;
		int word = i >>> 5, mask = 1 << (i & 31);
		bits[word] = opaque ? bits[word] | mask : bits[word] & ~mask;
		revision++;
	}

	/** Writes a row of one 16-block section, with bit 0 at its lowest X coordinate. */
	public void setSectionRow(int x, int y, int z, int mask) {
		if ((size & 15) != 0 || (x & 15) != 0 || !inside(x, y, z)) {
			throw new IllegalArgumentException("section row is not aligned inside the grid");
		}
		int i = (y * size + z) * size + x;
		int shift = i & 31, word = i >>> 5;
		bits[word] = (bits[word] & ~(0xffff << shift)) | ((mask & 0xffff) << shift);
		revision++;
	}

	/** World coordinates; outside the grid is never opaque. */
	public boolean opaque(int wx, int wy, int wz) {
		return opaqueLocal(wx - originX, wy - originY, wz - originZ);
	}

	public boolean opaqueLocal(int x, int y, int z) {
		if (!inside(x, y, z)) return false;
		int i = (y * size + z) * size + x;
		return (bits[i >>> 5] & (1 << (i & 31))) != 0;
	}

	public boolean inside(int x, int y, int z) {
		return x >= 0 && y >= 0 && z >= 0 && x < size && y < size && z < size;
	}

	public void copyFrom(OccupancyGrid other) {
		if (other.size != size) throw new IllegalArgumentException("size mismatch");
		System.arraycopy(other.bits, 0, bits, 0, bits.length);
		setOrigin(other.originX, other.originY, other.originZ);
		revision++;
	}
}
