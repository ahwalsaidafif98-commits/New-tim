package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.config.TrimsGaloreClientConfig;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The "reduce trim effects" client option: a frozen style clock and no Twinkling sparkles; off = unchanged. */
class ReducedEffectsTest {
	@AfterEach
	void restore() {
		TrimsGaloreClientConfig.setReduceEffects(false);
		StyleRenderer.overrideClock(null);
	}

	@Test
	void reducedFreezesTheClockOverEvenATestOverride() {
		StyleRenderer.overrideClock(1234.5);
		assertEquals(1234.5, StyleRenderer.clientTime());
		TrimsGaloreClientConfig.setReduceEffects(true);
		assertEquals(StyleRenderer.REDUCED_TIME, StyleRenderer.clientTime());
	}

	@Test
	void reducedDropsTwinklingSparkles() {
		assertTrue(StyleRenderer.overlay(new StyleEffect.Twinkling()).isPresent());
		TrimsGaloreClientConfig.setReduceEffects(true);
		assertTrue(StyleRenderer.overlay(new StyleEffect.Twinkling()).isEmpty());
	}
}
