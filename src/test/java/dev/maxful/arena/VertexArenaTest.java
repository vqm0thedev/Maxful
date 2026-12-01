package dev.maxful.arena;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class VertexArenaTest {
	@Test
	void allocatesSequentiallyInOnePage() {
		VertexArena a = new VertexArena(1000, 4);
		VertexArena.Allocation x = a.allocate(100), y = a.allocate(200);
		assertEquals(0, x.page());
		assertEquals(0, x.offset());
		assertEquals(100, y.offset());
		assertEquals(1, a.pages());
		assertEquals(300, a.usedVertices());
	}

	@Test
	void freedSpaceIsReusedAndCoalesced() {
		VertexArena a = new VertexArena(1000, 1);
		VertexArena.Allocation x = a.allocate(100), y = a.allocate(100), z = a.allocate(100);
		a.free(x);
		a.free(y); // x+y coalesce into one 200 hole at 0
		VertexArena.Allocation w = a.allocate(200);
		assertEquals(0, w.offset());
		a.free(z);
		a.free(w);
		assertEquals(0, a.usedVertices());
		assertEquals(0, a.allocate(1000).offset()); // fully coalesced back to one free block
	}

	@Test
	void opensNewPageWhenFullAndStopsAtLimit() {
		VertexArena a = new VertexArena(100, 2);
		assertEquals(0, a.allocate(80).page());
		assertEquals(1, a.allocate(80).page());
		assertNull(a.allocate(80), "no third page");
		assertNull(a.allocate(101), "larger than a page");
		assertEquals(0, a.allocate(20).page(), "small one still fits in page 0");
	}

	@Test
	void rejectsNonPositiveSizes() {
		VertexArena a = new VertexArena(100, 1);
		assertThrows(IllegalArgumentException.class, () -> a.allocate(0));
	}

	@Test
	void doubleFreeIsRejected() {
		VertexArena a = new VertexArena(100, 1);
		VertexArena.Allocation x = a.allocate(10);
		a.free(x);
		assertThrows(IllegalStateException.class, () -> a.free(x));
	}

	@Test
	void randomChurnNeverOverlaps() {
		VertexArena a = new VertexArena(10_000, 3);
		Random r = new Random(42);
		List<VertexArena.Allocation> live = new ArrayList<>();
		for (int i = 0; i < 20_000; i++) {
			if (!live.isEmpty() && (r.nextBoolean() || live.size() > 200)) {
				a.free(live.remove(r.nextInt(live.size())));
			} else {
				VertexArena.Allocation x = a.allocate(1 + r.nextInt(400));
				if (x != null) live.add(x);
			}
		}
		long sum = 0;
		for (VertexArena.Allocation x : live) {
			sum += x.count();
			for (VertexArena.Allocation y : live) {
				if (x == y || x.page() != y.page()) continue;
				assertTrue(x.offset() + x.count() <= y.offset() || y.offset() + y.count() <= x.offset(), x + " overlaps " + y);
			}
		}
		assertEquals(sum, a.usedVertices());
	}
}
