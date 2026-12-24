package io.github.mackle449.trimsgalore.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UiSoundsTest {
	@Test
	void pitchRunsFromHighAtTopToLowAtBottom() {
		assertEquals(1.6F, UiSounds.tickPitch(0), 1e-6);
		assertEquals(1.2F, UiSounds.tickPitch(0.5), 1e-6);
		assertEquals(0.8F, UiSounds.tickPitch(1), 1e-6);
		assertEquals(1.6F, UiSounds.tickPitch(-3), 1e-6);
		assertEquals(0.8F, UiSounds.tickPitch(7), 1e-6);
	}

	@Test
	void tickRateLimitIsOneEvery100Ms() {
		assertFalse(UiSounds.tickDue(1099, 1000));
		assertTrue(UiSounds.tickDue(1100, 1000));
		assertTrue(UiSounds.tickDue(5000, 1000));
	}
}
