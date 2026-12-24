package io.github.mackle449.trimsgalore.client.render.slime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import org.junit.jupiter.api.Test;

class SlimeShadingTest {
	private static final StyleEffect.Slime SLIME = new StyleEffect.Slime();
	private static final StyleEffect.Slime.Shape TRI = StyleEffect.Slime.Shape.TRI;
	private static final TrimPalette GOLD = TrimPalette.of(
		0xFFFFF4B0, 0xFFF5D76A, 0xFFE6B93A, 0xFFCF9A22, 0xFFB5801A, 0xFF8F6314, 0xFF6B490E, 0xFF45300A);

	private static double lightness(int argb) {
		return BlendPaletteResolver.linearToOklab(BlendPaletteResolver.srgbToLinear((argb >> 16) & 0xFF),
			BlendPaletteResolver.srgbToLinear((argb >> 8) & 0xFF), BlendPaletteResolver.srgbToLinear(argb & 0xFF))[0];
	}

	@Test
	void shadeIsATriangleWaveOfBodyHeightAndTime() {
		// bodyY 0, t 0: phase 0 -> the gradient is at index 0 (lightest); mixed 0.3 with the texel's own shade.
		assertEquals(0.0, SlimeShading.shadeIndex(TRI, SlimeShading.phase(0, 16f, 0), 0, 0.3f), 1e-9);
		// bodyY 8 (half a band): phase 0.5 -> index 7 x 0.7 = 4.9 (+ own 0).
		assertEquals(4.9, SlimeShading.shadeIndex(TRI, SlimeShading.phase(8, 16f, 0), 0, 0.3f), 1e-6);
		// Own shade 4 adds 1.2.
		assertEquals(6.1, SlimeShading.shadeIndex(TRI, SlimeShading.phase(8, 16f, 0), 4, 0.3f), 1e-6);
		// A quarter period later the bands have scrolled down: bodyY 0 now sits at phase 0.75 (triangle 0.5).
		assertEquals(0.75, SlimeShading.phase(0, 16f, 0.25), 1e-9);
		assertEquals(0.5, TRI.at(0.75), 1e-9);
		// mix 1 = the texel's own shade only; mix 0 = the gradient only.
		assertEquals(5.0, SlimeShading.shadeIndex(TRI, 0.5, 5, 1f), 1e-9);
		assertEquals(7.0, SlimeShading.shadeIndex(TRI, 0.5, 5, 0f), 1e-9);
	}

	@Test
	void standardSlimeIsSixtyTicksBand24Mix03() {
		assertEquals(60, SLIME.periodTicks());
		assertEquals(24f, SLIME.bandPx());
		assertEquals(0.3f, SLIME.mix());
		// Step 15 of 60 is a quarter period: bodyY 0 sits at phase 0.75 (triangle 0.5) -> index 7 x 0.5 x 0.7.
		double phase = SlimeShading.phase(0, SLIME.bandPx(), 15 / 60.0);
		assertEquals(0.75, phase, 1e-9);
		assertEquals(2.45, SlimeShading.shadeIndex(TRI, phase, 0, SLIME.mix()), 1e-6);
	}

	@Test
	void helmetAndBootsShowDifferentShadesAtTheSameTime() {
		// Head (bodyY 4) and boots (bodyY 28) at the same moment sit at different points of the wave.
		int head = SlimeShading.color(GOLD, 3, 4, SLIME, 0.1);
		int boots = SlimeShading.color(GOLD, 3, 12, SLIME, 0.1);
		assertNotEquals(head, boots);
	}

	@Test
	void wrapIsSeamFree() {
		assertEquals(0, SlimeShading.step(0, 60));
		assertEquals(0, SlimeShading.step(60, 60)); // step 60 is step 0
		assertEquals(30, SlimeShading.step(30, 60));
		assertEquals(0, SlimeShading.step(59.6, 60));
		assertEquals(59, SlimeShading.step(59.4, 60));
		assertEquals(59, SlimeShading.step(-1, 60)); // before 0 it wraps, never negative
		assertEquals(SlimeShading.color(GOLD, 2, 5, SLIME, 0.0), SlimeShading.color(GOLD, 2, 5, SLIME, 1.0));
		double below = SlimeShading.shadeIndex(TRI, SlimeShading.phase(16 - 1e-7, 16f, 0), 2, 0.3f);
		double above = SlimeShading.shadeIndex(TRI, SlimeShading.phase(16 + 1e-7, 16f, 0), 2, 0.3f);
		assertEquals(below, above, 1e-5);
	}

	@Test
	void shapesAreTriSineAndSaw() {
		// Workbench SL_SHAPE: tri 1 - |2p - 1|, sine 0.5 - 0.5 cos 2 pi p, saw 1 - p.
		for (double p : new double[] {0, 0.1, 0.25, 0.5, 0.75, 0.9}) {
			assertEquals(1 - Math.abs(2 * p - 1), StyleEffect.Slime.Shape.TRI.at(p), 1e-12);
			assertEquals(0.5 - 0.5 * Math.cos(2 * Math.PI * p), StyleEffect.Slime.Shape.SINE.at(p), 1e-12);
			assertEquals(1 - p, StyleEffect.Slime.Shape.SAW.at(p), 1e-12);
		}
		assertEquals(7 * 0.7, SlimeShading.shadeIndex(StyleEffect.Slime.Shape.SAW, 0, 0, 0.3f), 1e-6);
		assertEquals(TRI, SLIME.shape());
		assertEquals(0f, SLIME.trimBrightness());
	}

	/** Special Slime (RAINBOW8 with 8 distinct hues, saw, mix 0, trim brightness 1); re-pinned 2026-11-24 when RAINBOW8 went from k/7 to k/8 (RAINBOW8 itself is pinned to the workbench). */
	@Test
	void specialSlimeMatchesTheWorkbench() {
		StyleEffect.Slime preset = SpecialPresets.slime(SLIME);
		assertEquals(new StyleEffect.Slime(60, 24f, 0f, StyleEffect.Slime.Shape.SAW, 1f), preset);
		TrimPalette rainbow = SpecialPresets.RAINBOW8;
		assertRgb(new int[] {255, 190, 255}, SlimeShading.colorAtPhase(rainbow, 0, 0, preset));
		assertRgb(new int[] {174, 74, 139}, SlimeShading.colorAtPhase(rainbow, 4, 0, preset));
		assertRgb(new int[] {87, 0, 62}, SlimeShading.colorAtPhase(rainbow, 7, 0, preset));
		assertRgb(new int[] {155, 238, 255}, SlimeShading.colorAtPhase(rainbow, 0, 0.3, preset));
		assertRgb(new int[] {32, 119, 198}, SlimeShading.colorAtPhase(rainbow, 4, 0.3, preset));
		assertRgb(new int[] {0, 38, 111}, SlimeShading.colorAtPhase(rainbow, 7, 0.3, preset));
		assertRgb(new int[] {241, 239, 120}, SlimeShading.colorAtPhase(rainbow, 0, 0.75, preset));
		assertRgb(new int[] {126, 121, 0}, SlimeShading.colorAtPhase(rainbow, 4, 0.75, preset));
		assertRgb(new int[] {53, 44, 0}, SlimeShading.colorAtPhase(rainbow, 7, 0.75, preset));
		// Blend 0: the plain palette color, e.g. index 3.5 (saw at p = 0.5, mix 0).
		StyleEffect.Slime noBlend = new StyleEffect.Slime(60, 24f, 0f, StyleEffect.Slime.Shape.SAW, 0f);
		assertRgb(new int[] {0, 185, 171}, SlimeShading.colorAtPhase(rainbow, 2, 0.5, noBlend));
	}

	@Test
	void trimBrightnessBlendsTowardTheOwnShadeLightness() {
		StyleEffect.Slime half = new StyleEffect.Slime(60, 24f, 0.3f, TRI, 0.5f);
		double plain = lightness(SlimeShading.colorAtPhase(GOLD, 6, 0.2, SLIME));
		double blended = lightness(SlimeShading.colorAtPhase(GOLD, 6, 0.2, half));
		assertEquals(plain * 0.5 + SlimeShading.RB_L[6] * 0.5, blended, 0.01);
		assertThrows(IllegalArgumentException.class, () -> new StyleEffect.Slime(60, 24f, 0.3f, TRI, 1.5f));
	}

	private static void assertRgb(int[] expected, int argb) {
		int[] actual = {(argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF};
		for (int c = 0; c < 3; c++) {
			assertEquals(expected[c], actual[c], 1, "channel " + c + " of " + java.util.Arrays.toString(actual));
		}
	}

	@Test
	void paintKeepsAlphaAndRecolorsOnlyTrimTexels() {
		int[] base = {0xFF808080, 0x00000000, 0x80404040, 0xFFFFFFFF};
		int[] shades = {3, -1, 6, 0};
		int[] out = SlimeShading.paint(base, shades, 2, 2, GOLD, SLIME, 0);
		assertEquals(0x00000000, out[1]);
		assertEquals(0xFF, out[0] >>> 24);
		assertEquals(0x80, out[2] >>> 24);
	}

	@Test
	void trimShadesPickTheNearestBasePaletteColor() {
		int[] palette = {0xFFFFFFFF, 0xFFC0C0C0, 0xFF808080, 0xFF000000};
		int[] shades = SlimeShading.trimShades(new int[] {0xFFFFFFFF, 0xFF808080, 0xFF7F7F7F, 0x00FFFFFF}, palette);
		assertEquals(0, shades[0]);
		assertEquals(2, shades[1]);
		assertEquals(2, shades[2]);
		assertEquals(-1, shades[3]);
	}

	@Test
	void coloredPulsingIsUnchanged() {
		StyleEffect.Pulsing pulsing = new StyleEffect.Pulsing(40, 7.0f);
		// The pre-existing path: at t = 0 the palette itself, at half a period slid fully to the darkest color.
		assertEquals(GOLD, StyleRenderer.shiftPalette(GOLD, StyleRenderer.shift(pulsing, 0, 0f)));
		assertEquals(0f, StyleRenderer.shift(pulsing, 0, 0f));
		assertEquals(7f, StyleRenderer.shift(pulsing, 20, 0f), 1e-5f);
		// Quarter-step quantization is untouched: 1.1 and 1.0 give the same palette.
		assertEquals(StyleRenderer.shiftPalette(GOLD, 1.0f), StyleRenderer.shiftPalette(GOLD, 1.1f));
	}
}
