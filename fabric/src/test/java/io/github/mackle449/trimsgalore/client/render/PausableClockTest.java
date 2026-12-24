package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PausableClockTest {
	private static final long TICK = 50_000_000L;

	@Test
	void plainGameTimeUntilPaused() {
		PausableClock clock = new PausableClock();
		assertEquals(100.5, clock.time(100.5, false, 0));
		assertEquals(140.25, clock.time(140.25, false, 40 * TICK));
	}

	@Test
	void runsOnRealTimeWhilePausedAndContinuesAfter() {
		PausableClock clock = new PausableClock();
		assertEquals(100, clock.time(100, false, 0));
		// Paused: game time frozen at 100, the clock keeps moving at 20 ticks a second.
		assertEquals(100, clock.time(100, true, 0));
		assertEquals(110, clock.time(100, true, 10 * TICK), 1e-9);
		assertEquals(130, clock.time(100, true, 30 * TICK), 1e-9);
		// Unpaused: game time resumes from 100; the offset stays, so the clock never goes back.
		assertEquals(130, clock.time(100, false, 31 * TICK), 1e-9);
		assertEquals(135, clock.time(105, false, 36 * TICK), 1e-9);
		// A second pause starts counting from its own first frame.
		assertEquals(135, clock.time(105, true, 100 * TICK), 1e-9);
		assertEquals(137, clock.time(105, true, 102 * TICK), 1e-9);
	}

	@Test
	void resetDropsTheOffset() {
		PausableClock clock = new PausableClock();
		clock.time(0, true, 0);
		clock.time(0, true, 20 * TICK);
		clock.reset();
		assertEquals(7, clock.time(7, false, 30 * TICK));
	}
}
