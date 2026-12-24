package io.github.mackle449.trimsgalore.client.render.lava;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LavaAnimationTest {
	private static final float EPS = 1e-5f;

	/** 4x2 source with 3 frames; luminance 0..100 (stretched to 0..1 over all frames). */
	private static float[][] luma() {
		return new float[][] {
			{0, 10, 20, 30, 40, 50, 60, 70},
			{70, 60, 50, 40, 30, 20, 10, 100},
			{5, 5, 5, 5, 5, 5, 5, 5}};
	}

	private static LavaAnimation anim() {
		return new LavaAnimation(4, 2, luma(), new int[] {0, 1, 2}, new int[] {3, 3, 3});
	}

	@Test
	void sampledOneToOneWithTilingAndStretchedLuminance() {
		LavaAnimation a = anim();
		// frame 0 = start of entry 0 = source frame 0; stretch: min 0, max 100.
		for (int y = 0; y < 2; y++) {
			for (int x = 0; x < 4; x++) {
				assertEquals(luma()[0][y * 4 + x] / 100f, a.value(0, x, y), EPS);
				// Tiled in both directions, including negatives, never stretched.
				assertEquals(a.value(0, x, y), a.value(0, x + 4, y + 2), EPS);
				assertEquals(a.value(0, x, y), a.value(0, x - 8, y - 6), EPS);
			}
		}
		float lo = 1, hi = 0;
		for (int f = 0; f < a.frameCount(); f++) {
			for (int y = 0; y < 2; y++) {
				for (int x = 0; x < 4; x++) {
					float v = a.value(f, x, y);
					assertTrue(v >= -EPS && v <= 1 + EPS);
					lo = Math.min(lo, v);
					hi = Math.max(hi, v);
				}
			}
		}
		assertEquals(0f, lo, EPS);
		assertEquals(1f, hi, EPS);
	}

	@Test
	void interpolationMidpointIsTheAverageOfNeighbouringFrames() {
		LavaAnimation a = anim();
		int mid = LavaAnimation.STEPS / 2;
		for (int e = 0; e < 3; e++) {
			for (int i = 0; i < 8; i++) {
				int x = i % 4, y = i / 4;
				float from = a.value(e * LavaAnimation.STEPS, x, y);
				float to = a.value(((e + 1) % 3) * LavaAnimation.STEPS, x, y); // the last frame flows into the first
				assertEquals((from + to) / 2, a.value(e * LavaAnimation.STEPS + mid, x, y), EPS, "entry " + e + " px " + i);
			}
		}
		// Linear in between.
		float a0 = a.value(0, 1, 0), a4 = a.value(LavaAnimation.STEPS, 1, 0);
		for (int k = 0; k <= LavaAnimation.STEPS; k++) {
			assertEquals(a0 + (a4 - a0) * k / LavaAnimation.STEPS, a.value(k, 1, 0), EPS);
		}
		assertEquals(3 * LavaAnimation.STEPS, a.frameCount());
	}

	@Test
	void pingPongOrderIsPlayedAsListed() {
		// lava_still style: 0..3 then back down to 1; the last entry flows into the first.
		int[] order = {0, 1, 2, 3, 2, 1};
		float[][] four = new float[4][8];
		for (int f = 0; f < 4; f++) {
			java.util.Arrays.fill(four[f], f * 10f);
		}
		LavaAnimation a = new LavaAnimation(4, 2, four, order, new int[] {2, 2, 2, 2, 2, 2});
		assertEquals(order.length * LavaAnimation.STEPS, a.frameCount());
		for (int e = 0; e < order.length; e++) {
			assertEquals(order[e], a.sourceFrame(e * LavaAnimation.STEPS));
			// Entry e starts exactly on its source frame.
			assertEquals(order[e] / 3f, a.value(e * LavaAnimation.STEPS, 0, 0), EPS);
		}
		// The loop is seamless: the last entry fades toward the first (source frame 1 -> 0).
		assertEquals(1 / 3f, a.value(5 * LavaAnimation.STEPS, 0, 0), EPS);
		assertEquals(1 / 3f - 1 / 3f / 2, a.value(5 * LavaAnimation.STEPS + LavaAnimation.STEPS / 2, 0, 0), EPS);
		// Frame times follow the order: brightest at entry 3, mirrored on the way down.
		assertEquals(a.value(2 * LavaAnimation.STEPS, 0, 0), a.value(4 * LavaAnimation.STEPS, 0, 0), EPS);
		assertEquals(a.sourceFrame(a.frameAt(0, 1)), 0);
		assertEquals(3, a.sourceFrame(a.frameAt(6.0, 1))); // entry 3 starts at tick 6 (2 ticks each)
		assertEquals(2, a.sourceFrame(a.frameAt(8.0, 1)));
	}

	@Test
	void frameAtIsInRangePeriodicAndDeterministicWithSpeed() {
		LavaAnimation a = new LavaAnimation(4, 2, luma(), new int[] {0, 1, 2}, new int[] {3, 1, 8}); // unequal times
		assertEquals(12.0, a.cycleTicks(), 1e-9);
		assertEquals(0, a.frameAt(0, 1));
		assertEquals(1, a.frameAt(0.76, 1)); // each entry is split into STEPS equal sub-steps
		assertEquals(3, a.frameAt(2.99, 1) - 0);
		assertEquals(LavaAnimation.STEPS, a.frameAt(3.0, 1)); // entry 1 begins after 3 ticks
		assertEquals(2 * LavaAnimation.STEPS, a.frameAt(4.0, 1));
		assertEquals(a.frameCount() - 1, a.frameAt(11.99, 1));
		for (double speed : new double[] {1, 0.5, 2.5}) {
			for (double t = -50; t < 50; t += 0.173) {
				int f = a.frameAt(t, speed);
				assertTrue(f >= 0 && f < a.frameCount(), "t=" + t + " -> " + f);
				assertEquals(f, a.frameAt(t, speed));
				assertEquals(f, a.frameAt(t + 12 / speed * 3, speed), "periodic at t=" + t + " speed " + speed);
			}
		}
		// Speed multiplies time.
		assertEquals(a.frameAt(7.0, 1), a.frameAt(3.5, 2));
		assertEquals(0, a.frameAt(Double.NaN, 1));
	}

	@Test
	void rejectsBadInput() {
		assertThrows(IllegalArgumentException.class, () -> new LavaAnimation(4, 2, new float[0][], new int[] {0}, new int[] {1}));
		assertThrows(IllegalArgumentException.class, () -> new LavaAnimation(4, 2, luma(), new int[] {3}, new int[] {1}));
		assertThrows(IllegalArgumentException.class, () -> new LavaAnimation(4, 2, luma(), new int[] {0}, new int[] {0}));
		assertThrows(IllegalArgumentException.class, () -> new LavaAnimation(4, 2, luma(), new int[] {0, 1}, new int[] {1}));
		assertThrows(IllegalArgumentException.class, () -> new LavaAnimation(4, 3, luma(), new int[] {0}, new int[] {1}));
	}
}
