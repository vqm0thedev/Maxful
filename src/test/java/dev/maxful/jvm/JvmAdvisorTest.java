package dev.maxful.jvm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JvmAdvisorTest {
	private static final long GB = 1L << 30;

	@Test
	void warnsHeapTooBig() {
		List<String> a = JvmAdvisor.advise(List.of("-Xmx12G", "-XX:+UseZGC"), 12 * GB, 8, 14 * GB);
		assertTrue(a.stream().anyMatch(s -> s.contains("more than half")), a.toString());
	}

	@Test
	void warnsHeapTooSmall() {
		List<String> a = JvmAdvisor.advise(List.of("-Xmx1G", "-XX:+UseZGC"), GB, 8, 16 * GB);
		assertTrue(a.stream().anyMatch(s -> s.contains("below 2 GB")), a.toString());
	}

	@Test
	void recommendsGcWhenNoneSet() {
		List<String> a = JvmAdvisor.advise(List.of("-Xmx4G"), 4 * GB, 8, 16 * GB);
		assertTrue(a.stream().anyMatch(s -> s.contains("-XX:+UseZGC")), a.toString());
	}

	@Test
	void goodSetupHasNoWarnings() {
		List<String> a = JvmAdvisor.advise(List.of("-Xmx4G", "-Xms4G", "-XX:+UseZGC", "-XX:+AlwaysPreTouch"), 4 * GB, 8, 16 * GB);
		assertEquals(List.of(JvmAdvisor.ALL_GOOD), a);
	}
}
