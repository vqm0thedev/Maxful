package dev.maxful.cull;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RaycasterTest {
	/** grid origin (0,0,0), wall of opaque blocks at x=20 spanning y,z 0..40 */
	private static OccupancyGrid wall() {
		OccupancyGrid g = new OccupancyGrid(64);
		g.setOrigin(0, 0, 0);
		for (int y = 0; y < 40; y++) for (int z = 0; z < 40; z++) g.set(20, y, z, true);
		return g;
	}

	private static float[] box(float x, float y, float z) {
		return new float[]{x - 0.3f, y, z - 0.3f, x + 0.3f, y + 1.8f, z + 0.3f};
	}

	@Test
	void wallHidesEntity() {
		assertFalse(Raycaster.visible(wall(), 10.5f, 10.5f, 10.5f, box(30.5f, 10f, 10.5f)));
	}

	@Test
	void sameSideIsVisible() {
		assertTrue(Raycaster.visible(wall(), 10.5f, 10.5f, 10.5f, box(15.5f, 10f, 10.5f)));
	}

	@Test
	void gapInWallLetsItThrough() {
		OccupancyGrid g = wall();
		g.set(20, 10, 10, false);
		g.set(20, 11, 10, false);
		assertTrue(Raycaster.visible(g, 10.5f, 10.5f, 10.5f, box(30.5f, 10f, 10.5f)));
	}

	@Test
	void cameraInsideBlockNeverCulls() {
		OccupancyGrid g = wall();
		g.set(10, 10, 10, true);
		assertTrue(Raycaster.visible(g, 10.5f, 10.5f, 10.5f, box(30.5f, 10f, 10.5f)));
	}

	@Test
	void targetOutsideGridIsVisible() {
		assertTrue(Raycaster.visible(wall(), 10.5f, 10.5f, 10.5f, box(200f, 10f, 10.5f)));
	}

	@Test
	void entityHalfInWallStillVisible() {
		// entity centre cell is the wall itself: target cell never counts as an occluder
		assertTrue(Raycaster.visible(wall(), 10.5f, 10.5f, 10.5f, new float[]{19.6f, 10f, 10.2f, 20.4f, 11.8f, 10.8f}));
	}

	@Test
	void gridOutOfBoundsReadsAsEmpty() {
		OccupancyGrid g = new OccupancyGrid(16);
		g.setOrigin(100, 0, 100);
		assertFalse(g.opaque(99, 0, 100));
		assertFalse(g.opaque(116, 0, 100));
		g.set(100, 0, 100, true);
		assertTrue(g.opaque(100, 0, 100));
	}
}
