package dev.maxful.compute;

import dev.maxful.cull.OccupancyGrid;
import org.junit.jupiter.api.Test;

import java.util.BitSet;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ComputeBackendTest {
	static OccupancyGrid randomGrid(long seed) {
		OccupancyGrid g = new OccupancyGrid(128);
		g.setOrigin(-64, 0, -64);
		Random r = new Random(seed);
		for (int y = 0; y < 128; y++) for (int z = 0; z < 128; z++) for (int x = 0; x < 128; x++) {
			if (r.nextInt(100) < 8) g.setLocal(x, y, z, true);
		}
		g.setLocal(64, 64, 64, false);
		return g;
	}

	static float[] randomBoxes(long seed, int n) {
		Random r = new Random(seed);
		float[] b = new float[n * 6];
		for (int i = 0; i < n; i++) {
			float x = -60 + r.nextFloat() * 120, y = 4 + r.nextFloat() * 120, z = -60 + r.nextFloat() * 120;
			float w = 0.3f + r.nextFloat(), h = 0.5f + r.nextFloat() * 2;
			b[i * 6] = x; b[i * 6 + 1] = y; b[i * 6 + 2] = z;
			b[i * 6 + 3] = x + w; b[i * 6 + 4] = y + h; b[i * 6 + 5] = z + w;
		}
		return b;
	}

	@Test
	void cpuBackendCullsSome() {
		OccupancyGrid g = randomGrid(1);
		float[] boxes = randomBoxes(2, 2000);
		try (ComputeBackend cpu = new CpuBackend(4)) {
			BitSet v = cpu.cull(g, new float[]{0.5f, 64.5f, 0.5f}, boxes, 2000);
			assertTrue(v.cardinality() > 0, "some visible");
			assertTrue(v.cardinality() < 2000, "some hidden");
			// cpu backend must equal the single-threaded reference
			try (ComputeBackend single = new CpuBackend(1)) {
				assertEquals(v, single.cull(g, new float[]{0.5f, 64.5f, 0.5f}, boxes, 2000));
			}
		}
	}

	@Test
	void vulkanMatchesCpu() {
		ComputeBackend vk = VulkanBackend.tryCreate(VulkanBackend.Preference.ANY, null);
		assumeTrue(vk != null, () -> "no Vulkan compute device: " + VulkanBackend.lastError());
		try (vk; ComputeBackend cpu = new CpuBackend(1)) {
			OccupancyGrid g = randomGrid(3);
			float[] boxes = randomBoxes(4, 2000);
			float[] cam = {0.5f, 64.5f, 0.5f};
			BitSet a = cpu.cull(g, cam, boxes, 2000);
			BitSet b = vk.cull(g, cam, boxes, 2000);
			BitSet diff = (BitSet) a.clone();
			diff.xor(b);
			// float rounding on GPU may flip a ray that grazes an edge; allow ≤0.5%
			assertTrue(diff.cardinality() <= 10, "mismatches: " + diff.cardinality() + " cpu=" + a.cardinality() + " gpu=" + b.cardinality());
		}
	}

	@Test
	void secondaryPicksNonGameGpuAndTimesIt() {
		ComputeBackend vk = VulkanBackend.tryCreate(VulkanBackend.Preference.SECONDARY, "NVIDIA Corporation");
		assumeTrue(vk != null, () -> "no secondary device among " + VulkanBackend.listDevices() + ": " + VulkanBackend.lastError());
		try (vk; ComputeBackend cpu = new CpuBackend(2)) {
			assertFalse(vk.name().toLowerCase().contains("nvidia"), vk.name());
			OccupancyGrid g = randomGrid(5);
			float[] boxes = randomBoxes(6, 3000);
			float[] cam = {0.5f, 64.5f, 0.5f};
			for (ComputeBackend b : new ComputeBackend[]{cpu, vk}) {
				for (int i = 0; i < 5; i++) b.cull(g, cam, boxes, 3000); // warm-up
				long t = System.nanoTime();
				for (int i = 0; i < 20; i++) b.cull(g, cam, boxes, 3000);
				System.out.printf("BENCH %s: %.2f ms per 3000-box batch%n", b.name(), (System.nanoTime() - t) / 20 / 1e6);
			}
		}
	}

	@Test
	void vulkanRefreshesChangedGridAndHandlesLargerBatches() {
		ComputeBackend vk = VulkanBackend.tryCreate(VulkanBackend.Preference.ANY, null);
		assumeTrue(vk != null, VulkanBackend.lastError());
		try (vk) {
			OccupancyGrid grid = new OccupancyGrid(32);
			float[] cam = {2.5f, 2.5f, 2.5f};
			float[] box = {9.25f, 2.25f, 2.25f, 9.75f, 2.75f, 2.75f};
			assertTrue(vk.cull(grid, cam, box, 1).get(0));
			grid.setSectionRow(0, 2, 2, 1 << 5);
			assertFalse(vk.cull(grid, cam, box, 1).get(0));

			int count = 1200;
			float[] boxes = new float[count * 6];
			for (int i = 0; i < count; i++) System.arraycopy(box, 0, boxes, i * 6, 6);
			assertEquals(0, vk.cull(grid, cam, boxes, count).cardinality());
			grid.clear();
			assertEquals(count, vk.cull(grid, cam, boxes, count).cardinality());
		}
	}

	@Test
	void vendorMatchingUsesWholeWords() {
		assertTrue(VulkanBackend.vendorMatches(0x10DE, "NVIDIA Corporation"));
		assertFalse(VulkanBackend.vendorMatches(0x1002, "NVIDIA Corporation"));
		assertTrue(VulkanBackend.vendorMatches(0x1002, "AMD"));
		assertTrue(VulkanBackend.vendorMatches(0x1002, "ATI Technologies Inc."));
		assertTrue(VulkanBackend.vendorMatches(0x8086, "Intel"));
		assertTrue(VulkanBackend.vendorMatches(0x1002, "AMD Radeon Graphics (AMD)"));
	}
}
