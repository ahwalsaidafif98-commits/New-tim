package io.github.mackle449.trimsgalore.client.render.echoing;

import static org.junit.jupiter.api.Assertions.*;

import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import org.junit.jupiter.api.Test;

/** The lit base plus full-bright overlay add up to the workbench {@code sculkColor}. */
class EchoingShadingTest {
	private static final TrimPalette TEAL = TrimPalette.of(
		0xFFC8FFF6, 0xFF5CD6CF, 0xFF2A8C8F, 0xFF164D59, 0xFF11414C, 0xFF0D3640, 0xFF0A2A33, 0xFF051D25);

	@Test
	void specksGlowBelowIndexTwo() {
		assertEquals(1.0, EchoingShading.glow(0), 1e-9);
		assertEquals(1.0, EchoingShading.glow(0.5), 1e-9);
		assertEquals(0.5, EchoingShading.glow(1.25), 1e-9);
		assertEquals(0.0, EchoingShading.glow(2), 1e-9);
		assertEquals(0.0, EchoingShading.glow(7), 1e-9);
	}

	@Test
	void twoPassesComposeToTheWorkbenchLook() {
		EchoingShading.Shades shades = EchoingShading.shades(TEAL);
		for (double v = 0; v <= 7; v += 0.25) {
			for (double b : new double[] {0, 0.2, 0.5, 0.74, 0.8, 1}) {
				for (double tf : new double[] {0, 0.3, 1}) {
					int base = EchoingShading.base(shades, v);
					int over = EchoingShading.overlay(shades, v, b);
					double a = (over >>> 24) / 255.0;
					double[] want = EchoingShading.look(shades, v, b, tf);
					for (int j = 0; j < 3; j++) {
						int shift = 16 - 8 * j;
						double got = ((base >> shift) & 0xFF) * tf * (1 - a) + ((over >> shift) & 0xFF) * a;
						assertEquals(want[j], got, 2.5, "v=" + v + " b=" + b + " tf=" + tf + " channel " + j);
					}
				}
			}
		}
	}

	@Test
	void strongBloomsTurnNearWhiteAndWeakOnesLiftTowardLightShades() {
		EchoingShading.Shades shades = EchoingShading.shades(TEAL);
		int hot = EchoingShading.bloomColor(shades, 6, 0.8);
		assertEquals(shades.hot(), hot);
		assertTrue(LavaShading.lab(hot)[0] >= EchoingShading.HOT_LIGHTNESS - 0.01);
		// b = 0.4 lifts index 6 by 2 shades.
		assertEquals(shades.at(4), EchoingShading.bloomColor(shades, 6, 0.4));
		// No bloom on a dark texel: no overlay at all.
		assertEquals(0, EchoingShading.overlay(shades, 6, 0) >>> 24);
		// Full bloom: opaque overlay.
		assertEquals(255, EchoingShading.overlay(shades, 6, 1) >>> 24);
	}
}
