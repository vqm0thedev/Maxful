package dev.maxful.bench;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FrameStatsTest {
	private static final long MS = 1_000_000L;

	@Test
	void averagesAndLows() {
		FrameStats s = new FrameStats();
		for (int i = 0; i < 99; i++) s.record(10 * MS);
		s.record(100 * MS);
		assertEquals(100, s.frames());
		assertEquals(100.0 / 1.09, s.avgFps(), 0.01); // 100 frames in 1.09 s
		assertEquals(10.0, s.low1Fps(), 0.001);
		assertEquals(10.0, s.percentileMs(50), 0.001);
		assertEquals(100.0, s.percentileMs(100), 0.001);
	}

	@Test
	void emptyIsZero() {
		FrameStats s = new FrameStats();
		assertEquals(0, s.avgFps());
		assertEquals(0, s.low1Fps());
		assertNotNull(s.toJson());
	}
}
