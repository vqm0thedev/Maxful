package dev.maxful.cull;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OccupancyGridTest {
	@Test
	void adjacentSectionRowsShareAWordWithoutOverwritingEachOther() {
		OccupancyGrid grid = new OccupancyGrid(32);
		grid.setSectionRow(0, 2, 3, 0x8001);
		long written = grid.revision();
		grid.setSectionRow(16, 2, 3, 0x8002);
		assertTrue(grid.revision() > written);
		assertTrue(grid.opaqueLocal(0, 2, 3));
		assertTrue(grid.opaqueLocal(15, 2, 3));
		assertFalse(grid.opaqueLocal(16, 2, 3));
		assertTrue(grid.opaqueLocal(17, 2, 3));
		assertTrue(grid.opaqueLocal(31, 2, 3));
		grid.setSectionRow(0, 2, 3, 0);
		assertFalse(grid.opaqueLocal(15, 2, 3));
		assertTrue(grid.opaqueLocal(31, 2, 3));
	}
}
