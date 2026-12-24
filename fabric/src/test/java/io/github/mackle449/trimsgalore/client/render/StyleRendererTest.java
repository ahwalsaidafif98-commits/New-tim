package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import net.minecraft.util.LightCoordsUtil;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StyleRendererTest {
	private static final float EPS = 1e-5f;
	private static final StyleEffect.Pulsing PULSE = new StyleEffect.Pulsing(40, 7f);
	private static final int SOME_LIGHT = LightCoordsUtil.pack(3, 5);
	private static final TrimPalette GOLD = TrimPalette.of(
		0xFFFFF9C4, 0xFFFFE066, 0xFFFFC107, 0xFFE0A100, 0xFFB57F00, 0xFF8A5F00, 0xFF5C3F00, 0xFF2E1F00);

	// ---- shift curve and palette shift ----

	@Test
	void shiftIsZeroAtThePeriodStartAndDepthHalfAPeriodLater() {
		assertEquals(0f, StyleRenderer.shift(PULSE, 0, 0f), EPS);
		assertEquals(0f, StyleRenderer.shift(PULSE, 40L * 1_000_000_000L, 0f), EPS);
		assertEquals(7f, StyleRenderer.shift(PULSE, 20, 0f), EPS);
		assertEquals(3.5f, StyleRenderer.shift(PULSE, 10, 0f), EPS);
		assertEquals(7f, StyleRenderer.shift(PULSE, 19, 1f), EPS); // partial tick carries into the phase
		assertEquals(2f, StyleRenderer.shift(new StyleEffect.Pulsing(40, 2f), 20, 0f), EPS);
		assertEquals(StyleRenderer.shift(PULSE, 7, 0.5f), StyleRenderer.shift(PULSE, 7 - 400, 0.5f), EPS); // periodic, negative time
	}

	@Test
	void shiftPaletteIsIdentityAtZeroAndAllIndexSevenAtSeven() {
		assertSame(GOLD, StyleRenderer.shiftPalette(GOLD, 0f));
		TrimPalette dark = StyleRenderer.shiftPalette(GOLD, 7f);
		for (int i = 0; i < TrimPalette.SIZE; i++) {
			assertEquals(GOLD.color(7), dark.color(i), "index " + i);
		}
		TrimPalette one = StyleRenderer.shiftPalette(GOLD, 1f);
		for (int i = 0; i < 7; i++) {
			assertEquals(GOLD.color(i + 1), one.color(i), "whole step moves index " + i);
		}
		assertEquals(GOLD.color(7), one.color(7));
	}

	@Test
	void shiftPaletteQuantizesToQuarterStepsAndInterpolatesAlpha() {
		assertSame(GOLD, StyleRenderer.shiftPalette(GOLD, 0.1f)); // rounds to 0
		assertEquals(StyleRenderer.shiftPalette(GOLD, 0.25f), StyleRenderer.shiftPalette(GOLD, 0.3f));
		assertNotEquals(StyleRenderer.shiftPalette(GOLD, 0.25f), StyleRenderer.shiftPalette(GOLD, 0.5f));
		TrimPalette translucent = TrimPalette.of(0xFFFFFFFF, 0x00000000, 0, 0, 0, 0, 0, 0);
		assertEquals(0x80, StyleRenderer.shiftPalette(translucent, 0.5f).color(0) >>> 24);
	}

	@Test
	void flatPalettePulsesNowhereFurtherThanItsOwnShade() {
		TrimPalette flat = TrimPalette.of(0xFFC0C0C0, 0xFFC0C0C0, 0xFFC0C0C0, 0xFFC0C0C0, 0xFFC0C0C0, 0xFFC0C0C0, 0xFFC0C0C0, 0xFFC0C0C0);
		for (int i = 0; i < TrimPalette.SIZE; i++) {
			assertEquals(flat.color(7), StyleRenderer.shiftPalette(flat, 7f).color(i), "index " + i);
		}
	}

	// ---- light raise ----

	@Test
	void raiseComponentFollowsTheFormula() {
		assertEquals(15, StyleRenderer.raiseComponent(0, 1f));
		assertEquals(0, StyleRenderer.raiseComponent(0, 0f));
		assertEquals(7, StyleRenderer.raiseComponent(3, 0.3f)); // 3 + 12 * 0.3 = 6.6
		assertEquals(15, StyleRenderer.raiseComponent(15, 0.5f));
		for (int c = 0; c <= 15; c++) {
			assertEquals(15, StyleRenderer.raiseComponent(c, 1f), "full glow at " + c);
			assertEquals(c, StyleRenderer.raiseComponent(c, 0f), "no glow at " + c);
			int last = c;
			for (float glow = 0f; glow <= 1f; glow += 0.05f) {
				int raised = StyleRenderer.raiseComponent(c, glow);
				assertTrue(raised >= last, "monotonic in glow at c=" + c + " glow=" + glow);
				assertTrue(raised >= c && raised <= 15);
				last = raised;
			}
		}
		for (float glow : new float[] {0f, 0.2f, 0.5f, 0.9f, 1f}) {
			for (int c = 0; c < 15; c++) {
				assertTrue(StyleRenderer.raiseComponent(c + 1, glow) >= StyleRenderer.raiseComponent(c, glow), "monotonic in c");
			}
		}
	}

	@Test
	void raiseLightRaisesBlockAndSkyAndKeepsColorChannelsOut() {
		assertEquals(LightCoordsUtil.FULL_BRIGHT, StyleRenderer.raiseLight(0, 1f));
		assertEquals(LightCoordsUtil.FULL_BRIGHT, StyleRenderer.raiseLight(SOME_LIGHT, 1f));
		assertEquals(SOME_LIGHT, StyleRenderer.raiseLight(SOME_LIGHT, 0f));
		assertEquals(LightCoordsUtil.pack(9, 10), StyleRenderer.raiseLight(SOME_LIGHT, 0.5f)); // 3 + 6, 5 + 5
	}

	// ---- looks ----

	@Test
	void looksKeepLightForGlowAndNeverTouchLightForPulsing() {
		StyleRenderer.Look glowing = StyleRenderer.look(Optional.empty(), true); // glow without a style
		assertEquals(LightCoordsUtil.FULL_BRIGHT, glowing.light(SOME_LIGHT));
		assertEquals(15, glowing.lightEmission());
		StyleRenderer.Look pulsing = StyleRenderer.look(PULSE);
		assertEquals(new StyleRenderer.Look(-1, 0f, true), pulsing); // animated, no light or color change
		assertEquals(SOME_LIGHT, pulsing.light(SOME_LIGHT));
		assertTrue(StyleRenderer.look(new StyleEffect.Twinkling()).isNone());
		StyleRenderer.Look lava = StyleRenderer.look(new StyleEffect.Magmatic());
		assertTrue(lava.animated());
		assertEquals(15, lava.lightEmission());
		assertEquals(SOME_LIGHT, StyleRenderer.Look.NONE.light(SOME_LIGHT));
		assertEquals(ItemTrimQuads.Variant.PLAIN, ItemTrimQuads.Variant.of(StyleRenderer.Look.NONE));
		assertEquals(new ItemTrimQuads.Variant(false, 15), ItemTrimQuads.Variant.of(glowing));
	}

	@Test
	void glowIsFullBrightOverEveryStylesOwnLook() {
		assertEquals(StyleRenderer.Look.NONE, StyleRenderer.look(Optional.empty(), false));
		// Pulsing, Slime, Echoing: their animation flag stays, the light goes full-bright.
		for (StyleEffect effect : new StyleEffect[] {PULSE, new StyleEffect.Slime(), new StyleEffect.Echoing(), new StyleEffect.Twinkling(), new StyleEffect.Magmatic()}) {
			StyleRenderer.Look plain = StyleRenderer.designedLook(effect);
			StyleRenderer.Look lit = plain.glowing();
			assertEquals(plain.animated(), lit.animated(), effect.kind().toString());
			assertEquals(LightCoordsUtil.FULL_BRIGHT, lit.light(SOME_LIGHT), effect.kind().toString());
			assertEquals(15, lit.lightEmission(), effect.kind().toString());
		}
		// Magmatic is already full-bright: glow changes nothing.
		StyleRenderer.Look lava = StyleRenderer.designedLook(new StyleEffect.Magmatic());
		assertEquals(lava, lava.glowing());
	}
}
