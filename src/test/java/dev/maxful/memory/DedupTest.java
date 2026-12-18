package dev.maxful.memory;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DedupTest {
	@Test
	void equalValuesShareOneInstance() {
		Dedup<Vector3f> d = new Dedup<>();
		Vector3f a = new Vector3f(1, 0, 1), b = new Vector3f(1, 0, 1), c = new Vector3f(0, 1, 0);
		assertSame(a, d.intern(a));
		assertSame(a, d.intern(b));
		assertSame(c, d.intern(c));
		assertEquals(3, d.requests());
		assertEquals(2, d.unique());
	}

	@Test
	void fullPoolStillReusesExistingValues() {
		Dedup<String> pool = new Dedup<>(1);
		String first = pool.intern(new String("first"));
		assertEquals("second", pool.intern("second"));
		assertSame(first, pool.intern(new String("first")));
		assertEquals(1, pool.unique());
	}

	@Test
	void nullPassesThrough() {
		assertNull(new Dedup<Vector3f>().intern(null));
	}
}
