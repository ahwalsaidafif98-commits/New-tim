package io.github.mackle449.trimsgalore.client.station;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WalkCycleTest {
	private static final float EPS = 1.0e-3f;

	@Test
	void legsSwingThirtyArmsTwentyOpposite() {
		assertEquals(0.0f, WalkCycle.leg(0.0f), EPS);
		assertEquals(30.0f, WalkCycle.leg(0.25f), EPS);
		assertEquals(-20.0f, WalkCycle.arm(0.25f), EPS); // the right arm swings against the right leg
		assertEquals(-30.0f, WalkCycle.leg(0.75f), EPS);
		assertEquals(20.0f, WalkCycle.arm(0.75f), EPS);
	}

	@Test
	void oneCyclePerSecondFromSmoothTime() {
		assertEquals(WalkCycle.leg(0.3f), WalkCycle.leg(1.3f), EPS);
		assertEquals(0.5f, WalkCycle.seconds(10, 0.0f), EPS);
		assertEquals(0.525f, WalkCycle.seconds(10, 0.5f), EPS); // partial ticks move it between ticks
		// Wrapping keeps the phase continuous: the last frame before the wrap meets the first after it.
		assertEquals(WalkCycle.leg(WalkCycle.seconds(1999, 1.0f)), WalkCycle.leg(WalkCycle.seconds(2000, 0.0f)), EPS);
		assertEquals(WalkCycle.leg(WalkCycle.seconds(123, 0.4f)), WalkCycle.leg(WalkCycle.seconds(123 + 2000L * 7, 0.4f)), EPS);
	}
}
