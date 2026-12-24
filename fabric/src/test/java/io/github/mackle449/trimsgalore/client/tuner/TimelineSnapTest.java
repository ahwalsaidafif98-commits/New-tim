package io.github.mackle449.trimsgalore.client.tuner;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TimelineSnapTest {
	private static final double[] OTHERS = {10, 50, 52};

	@Test
	void snapsToTheNearestWithinTheRadius() {
		assertEquals(10, TimelineSnap.snap(12, OTHERS, 3, false));
		assertEquals(50, TimelineSnap.snap(50.6, OTHERS, 3, false));
		assertEquals(52, TimelineSnap.snap(51.5, OTHERS, 3, false));
	}

	@Test
	void staysPutOutsideTheRadius() {
		assertEquals(14, TimelineSnap.snap(14, OTHERS, 3, false));
		assertEquals(13, TimelineSnap.snap(13, OTHERS, 3, false), "exactly the radius away does not snap");
		assertEquals(5, TimelineSnap.snap(5, new double[0], 3, false));
	}

	@Test
	void freeDragNeverSnaps() {
		assertEquals(12, TimelineSnap.snap(12, OTHERS, 3, true));
	}
}
