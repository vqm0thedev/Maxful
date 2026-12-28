package dev.maxful.client.chunk;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Flood the four layers underfoot. Open sides admit paths from outside the sampled area. */
public final class GroundVisibility {
	private static volatile long revision;
	private long built = -1;
	private int left, bottom, north;
	private Vec3 eye;
	private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
	private final boolean[] open = new boolean[1024];
	private final int[] queue = new int[1024];
	private final int[] exits = new int[16];
	private int tail;
	private boolean allOpen, sealed;
	private static int sampleX, sampleY, sampleZ;

	public static void blockChanged(BlockPos pos) {
		if ((pos.getX() - sampleX >>> 4) == 0 && (pos.getZ() - sampleZ >>> 4) == 0
				&& (pos.getY() - sampleY >>> 2) == 0) invalidate();
	}

	public static void chunkChanged(int x, int z) {
		if (x <= sampleX + 15 && x + 15 >= sampleX && z <= sampleZ + 15 && z + 15 >= sampleZ) invalidate();
	}

	public static void invalidate() { revision++; }

	public void prepare(ClientLevel level, Vec3 camera, int feet) {
		eye = camera;
		int x = ((int)Math.floor(camera.x) & ~3) - 6;
		int z = ((int)Math.floor(camera.z) & ~3) - 6;
		long version = revision;
		if (built == version && left == x && north == z && bottom == feet - 4) return;
		sampleX = left = x;
		sampleZ = north = z;
		sampleY = bottom = feet - 4;
		tail = 0;
		java.util.Arrays.fill(exits, 0);
		for (int i = 0; i < 1024; i++) {
			int dx = i & 15, dz = (i >> 4) & 15, dy = i >> 8;
			cursor.set(x + dx, bottom + dy, z + dz);
			open[i] = !level.getBlockState(cursor).isSolidRender();
			if (dy == 3 || dx == 0 || dx == 15 || dz == 0 || dz == 15) visit(i);
		}
		for (int head = 0; head < tail; head++) {
			int i = queue[head];
			if (i < 256) exits[i >> 4] |= 1 << (i & 15);
			if ((i & 15) != 0) visit(i - 1);
			if ((i & 15) != 15) visit(i + 1);
			if ((i & 240) != 0) visit(i - 16);
			if ((i & 240) != 240) visit(i + 16);
			if (i >= 256) visit(i - 256);
			if (i < 768) visit(i + 256);
		}
		int any = 0, every = 0xffff;
		for (int row : exits) {
			any |= row;
			every &= row;
		}
		allOpen = every == 0xffff;
		sealed = any == 0;
		built = version;
	}

	private void visit(int i) {
		if (open[i]) {
			open[i] = false;
			queue[tail++] = i;
		}
	}

	// Bound every sightline through the section at the bottom of the flood.
	// Include a block of mesh overhang and keep anything outside our known footprint.
	public boolean hidden(BlockPos origin) {
		if (allOpen || origin.getY() + 17 >= bottom || eye.y <= bottom) return false;
		double near = (eye.y - bottom) / (eye.y - origin.getY() - 17);
		double far = (eye.y - bottom) / (eye.y - origin.getY() + 1);
		double x = origin.getX() - 1 - eye.x, z = origin.getZ() - 1 - eye.z;
		int x0 = (int)Math.floor(eye.x - left + x * (x < 0 ? near : far) - 0.01);
		int z0 = (int)Math.floor(eye.z - north + z * (z < 0 ? near : far) - 0.01);
		int x1 = (int)Math.floor(eye.x - left + (x + 18) * (x + 18 > 0 ? near : far) + 0.01);
		int z1 = (int)Math.floor(eye.z - north + (z + 18) * (z + 18 > 0 ? near : far) + 0.01);
		if (x0 < 0 || z0 < 0 || x1 >= 16 || z1 >= 16) return false;
		if (sealed) return true;
		int mask = (2 << x1) - (1 << x0);
		for (int row = z0; row <= z1; row++) if ((exits[row] & mask) != 0) return false;
		return true;
	}
}
