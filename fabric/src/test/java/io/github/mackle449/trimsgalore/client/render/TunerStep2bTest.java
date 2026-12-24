package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.echoing.EchoBlooms;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingAnimation;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingShading;
import io.github.mackle449.trimsgalore.client.render.overlay.OverlayMask;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingMask;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingParams;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedColors;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedShaderPatch;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Dust Tuner step 2b: the render features the params name that 2a did not have. Each new option changes the pinned output
 * (or the effective setting), every default leaves it exactly as it was, and each changes the cache key.
 */
class TunerStep2bTest {
	private static final Identifier BASE = Identifier.withDefaultNamespace("trims/entity/humanoid/coast");
	private static final TrimPalette PAL = TrimPalette.of(new int[] {
		0xFFF0E0D0, 0xFFD0C0B0, 0xFFB0A090, 0xFF908070, 0xFF706050, 0xFF504030, 0xFF302010, 0xFF100000});

	private static StyleEffect apply(StyleEffect effect, Object... pairs) {
		TreeMap<String, Value> out = new TreeMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			out.put((String) pairs[i], pairs[i + 1] instanceof String t ? new Value.Text(t) : new Value.Num(((Number) pairs[i + 1]).doubleValue()));
		}
		return StyleSettings.apply(effect, Optional.of(new StyleParams(out)));
	}

	private static TwinklingMask mask(StyleEffect effect) {
		return (TwinklingMask) StyleRenderer.overlay(effect).orElseThrow();
	}

	private static StyleEffect.Echoing echo(Object... pairs) {
		return (StyleEffect.Echoing) apply(new StyleEffect.Echoing(), pairs);
	}

	// ---- pulsing ---------------------------------------------------------------------------------------------

	@Test
	void pulsingLoopWrapsThroughAllEightShades() {
		// Hold piles up on the darkest: at slide 6, shade 3 is already shade 7 (clamped 3 + 6 = 9). Loop wraps: 3 + 6 = 9 mod 8 = shade 1.
		assertEquals(PAL.color(7), StyleRenderer.shiftPalette(PAL, 6f).color(3));
		assertEquals(PAL.color(1), StyleRenderer.shiftPalette(PAL, 6f, true).color(3));
		// Wraps the last shade back to the first, blending in OKLab between them: shade 7 at slide 0.5 is between 7 and 0.
		int between = StyleRenderer.shiftPalette(PAL, 0.5f, true).color(7);
		assertNotEquals(PAL.color(7), between);
		assertNotEquals(PAL.color(0), between);
		// A full trip round (slide 8) is the palette itself; nothing at 0 either.
		assertSame(PAL, StyleRenderer.shiftPalette(PAL, 8f, true));
		assertSame(PAL, StyleRenderer.shiftPalette(PAL, 0f, true));
		// Through the param: the slide at half a period is 8 (not 7), and the palette it draws differs from hold's.
		StyleEffect.Pulsing loop = (StyleEffect.Pulsing) apply(new StyleEffect.Pulsing(40, 7f), "past_darkest", "loop");
		assertTrue(loop.loop());
		assertEquals(8f, StyleRenderer.shift(loop, 20, 0f), 1e-5);
		assertEquals(7f, StyleRenderer.shift(new StyleEffect.Pulsing(40, 7f), 20, 0f), 1e-5);
		assertNotEquals(StyleRenderer.shiftPalette(PAL, StyleRenderer.shift(loop, 15, 0f), true),
			StyleRenderer.shiftPalette(PAL, StyleRenderer.shift(new StyleEffect.Pulsing(40, 7f), 15, 0f)));
	}

	private static void assertSame(Object expected, Object actual) {
		assertTrue(expected == actual, "expected the same instance");
	}

	@Test
	void pulsingSmoothZeroIsALinearCurve() {
		StyleEffect.Pulsing smooth = new StyleEffect.Pulsing(40, 7f);
		StyleEffect.Pulsing linear = (StyleEffect.Pulsing) apply(smooth, "smooth", 0);
		assertFalse(linear.smooth());
		// Same points (top at 0, bottom at half a period), a straight line between them.
		assertEquals(0f, StyleRenderer.shift(linear, 0, 0f), 1e-6);
		assertEquals(7f, StyleRenderer.shift(linear, 20, 0f), 1e-6);
		assertEquals(0f, StyleRenderer.shift(linear, 40, 0f), 1e-6);
		assertEquals(7 * 0.25f, StyleRenderer.shift(linear, 5, 0f), 1e-6);
		assertEquals(7 * 0.5f, StyleRenderer.shift(linear, 10, 0f), 1e-6);
		assertNotEquals(StyleRenderer.shift(smooth, 5, 0f), StyleRenderer.shift(linear, 5, 0f), 0.5);
		assertEquals(7 * (0.5f - 0.5f * (float) Math.cos(Math.PI / 4)), StyleRenderer.shift(smooth, 5, 0f), 1e-5);
	}

	@Test
	void pulsingDefaultsAndFadeChangeNothing() {
		StyleEffect.Pulsing standard = new StyleEffect.Pulsing(40, 7f);
		assertEquals(standard, apply(standard, "past_darkest", "hold", "smooth", 1, "mode", "slide"));
		// fade without color stops draws as the slide (step 3: the stops come from the timeline)
		StyleEffect.Pulsing fade = (StyleEffect.Pulsing) apply(standard, "mode", "fade");
		assertTrue(fade.fade() && !fade.fadesColors() && !fade.usesTimeline());
		for (long tick = 0; tick < 40; tick += 3) {
			assertEquals(standard.depth() * (0.5 - 0.5 * Math.cos(2 * Math.PI * tick / 40.0)), StyleRenderer.shift(standard, tick, 0f), 1e-5);
		}
	}

	// ---- twinkling -------------------------------------------------------------------------------------------

	private static List<double[]> lit(TwinklingMask m, int steps) {
		java.util.ArrayList<double[]> out = new java.util.ArrayList<>();
		for (int x = 0; x < TwinklingMask.TILE; x++) {
			for (int y = 0; y < TwinklingMask.TILE; y++) {
				for (int step = 0; step < steps; step++) {
					double v = m.source(x, y, step / 2.0);
					if (v > 0) {
						out.add(new double[] {x, y, step / 2.0, v});
					}
				}
			}
		}
		return out;
	}

	@Test
	void twinklingBlinkHoldsThePeakForTheSparklesLength() {
		StyleEffect.Twinkling smoothEffect = new StyleEffect.Twinkling();
		TwinklingMask smooth = mask(smoothEffect);
		TwinklingMask blink = mask(apply(smoothEffect, "shape", "blink", "peak", 0.8));
		assertTrue(blink.params().blink());
		List<double[]> lit = lit(blink, 20);
		assertFalse(lit.isEmpty());
		for (double[] s : lit) {
			assertEquals(0.8, s[3], 1e-6, "constant peak while lit");
		}
		// A smooth sparkle eases through values under its peak.
		Set<Double> smoothValues = new HashSet<>();
		for (double[] s : lit(smooth, 20)) {
			smoothValues.add(Math.round(s[3] * 1000) / 1000.0);
		}
		assertTrue(smoothValues.size() > 5);
		// Blink shows exactly where smooth is lit (same schedule), only flat; so it is brighter overall.
		assertTrue(lit.size() >= lit(smooth, 20).size());
		assertNotEquals(Arrays.toString(smooth.tile(10)), Arrays.toString(blink.tile(10)));
	}

	@Test
	void twinklingSizesHaveTheirOwnFootprints() {
		StyleEffect.Twinkling standard = new StyleEffect.Twinkling(4f, 8);
		int[][] tiles = new int[4][];
		int i = 0;
		for (String size : new String[] {"pixel", "halo", "cross", "bloom"}) {
			TwinklingMask m = mask(apply(standard, "size", size));
			tiles[i++] = m.tile(12);
		}
		assertEquals(1, TwinklingParams.Kernel.PIXEL.size());
		assertEquals(9, TwinklingParams.Kernel.HALO.size());
		assertEquals(9, TwinklingParams.Kernel.CROSS.size());
		assertEquals(21, TwinklingParams.Kernel.BLOOM.size());
		for (int a = 0; a < 4; a++) {
			for (int b = a + 1; b < 4; b++) {
				assertFalse(Arrays.equals(tiles[a], tiles[b]), "kernels " + a + " and " + b + " differ");
			}
		}
		// A pixel is just the source; the others spread it (more lit pixels).
		TwinklingMask pixel = mask(apply(standard, "size", "pixel"));
		for (int x = 0; x < 8; x++) {
			assertEquals(pixel.source(x, 9, 3.0), pixel.alpha(x, 9, 3.0), 1e-12, "a pixel kernel is the source itself");
		}
		assertTrue(count(tiles[1]) > count(tiles[0]) && count(tiles[2]) > count(tiles[0]) && count(tiles[3]) > count(tiles[0]));
		// The cross reaches two pixels straight out where the halo does not.
		boolean reach = false;
		for (int p = 0; p < tiles[2].length; p++) {
			reach |= tiles[2][p] > 0 && tiles[1][p] == 0;
		}
		assertTrue(reach);
		// The bloom's centre weight is 1 and it fades smoothly with distance; the halo is the standard look.
		assertEquals(1.0, TwinklingParams.Kernel.BLOOM.weight(10), 1e-12);
		assertEquals(Math.exp(-1 / 1.6), TwinklingParams.Kernel.BLOOM.weight(11), 1e-12);
	}

	private static int count(int[] tile) {
		int n = 0;
		for (int v : tile) {
			n += v > 0 ? 1 : 0;
		}
		return n;
	}

	@Test
	void twinklingDefaultsAreTheStandardMaskExactly() {
		StyleEffect.Twinkling standard = new StyleEffect.Twinkling();
		TwinklingMask expected = new TwinklingMask();
		for (StyleEffect same : List.of(apply(standard, "shape", "smooth", "size", "halo", "color", "lightest", "color_shade", 0, "glow", 1),
			standard)) {
			assertEquals(standard, same);
			TwinklingMask m = mask(same);
			assertEquals(expected, m);
			for (long step : new long[] {0, 7, 40, 333}) {
				assertArrayEquals(expected.tile(step), m.tile(step));
			}
		}
		assertTrue(expected.fullBright());
	}

	@Test
	void twinklingColorsLightestPaletteWhiteRandomUnder() {
		StyleEffect.Twinkling standard = new StyleEffect.Twinkling();
		int lightest = StyleRenderer.overlayTint(standard, PAL);
		assertEquals(StyleRenderer.liftSparkle(PAL.color(0)), lightest);
		StyleEffect palette = apply(standard, "color", "palette", "color_shade", 5);
		assertEquals(StyleRenderer.liftSparkle(PAL.color(5)), StyleRenderer.overlayTint(palette, PAL));
		assertNotEquals(lightest, StyleRenderer.overlayTint(palette, PAL));
		// The lift still applies to a picked shade, and white stays pure white.
		assertNotEquals(PAL.color(5), StyleRenderer.overlayTint(palette, PAL));
		assertEquals(0xFFFFFFFF, StyleRenderer.overlayTint(apply(standard, "color", "white"), PAL));
		// Random and under frames carry their own colors, so they draw untinted.
		assertEquals(0xFFFFFFFF, StyleRenderer.overlayTint(apply(standard, "color", "random"), PAL));
		assertEquals(0xFFFFFFFF, StyleRenderer.overlayTint(apply(standard, "color", "under"), PAL));

		TrimPalette lifted = StyleRenderer.liftedPalette(PAL);
		for (int k = 0; k < 8; k++) {
			assertEquals(StyleRenderer.liftSparkle(PAL.color(k)), lifted.color(k));
		}
		// Random: one lifted shade per sparkle, hashed from its centre pixel and cycle; several shades appear.
		TwinklingMask random = new TwinklingMask(StyleRenderer.twinklingParams(new StyleEffect.Twinkling(8f, 6)), lifted);
		assertTrue(random.colored());
		Set<Integer> seen = new HashSet<>();
		int[] tile = random.tile(20);
		int[] colors = random.colorTile(20);
		Set<Integer> allowed = new HashSet<>();
		for (int k = 0; k < 8; k++) {
			allowed.add(lifted.color(k) & 0xFFFFFF);
		}
		for (int p = 0; p < tile.length; p++) {
			if (tile[p] > 0) {
				assertTrue(allowed.contains(colors[p]), "pixel " + p);
				seen.add(colors[p]);
			}
		}
		assertTrue(seen.size() > 3, "random picks different shades: " + seen.size());
		// Under: every texel takes the (lifted) shade of its own palette index, and nothing else.
		TwinklingMask under = TwinklingMask.under(StyleRenderer.twinklingParams(new StyleEffect.Twinkling()), lifted);
		assertTrue(under.needsShadeIndices() && under.colored());
		int[] idx = new int[16 * 16];
		for (int p = 0; p < idx.length; p++) {
			idx[p] = p % 8;
		}
		int[] rgb = new int[idx.length];
		under.fillColors(0, 16, 16, idx, rgb);
		for (int p = 0; p < idx.length; p++) {
			assertEquals(lifted.color(p % 8) & 0xFFFFFF, rgb[p], "texel " + p);
		}
		// All modes differ from the standard mask as a cache key, and from each other.
		Set<OverlayMask> keys = new HashSet<>(List.of(new TwinklingMask(), random, under, TwinklingMask.under(
			StyleRenderer.twinklingParams(new StyleEffect.Twinkling()), PAL)));
		assertEquals(4, keys.size());
	}

	@Test
	void twinklingGlowOffTakesWorldLight() {
		StyleEffect.Twinkling standard = new StyleEffect.Twinkling();
		assertTrue(standard.glow(), "the default is today's full-bright sparkle");
		TwinklingMask off = mask(apply(standard, "glow", 0));
		assertFalse(off.fullBright());
		assertTrue(mask(standard).fullBright());
		assertNotEquals(mask(standard), off);
		// Only the light changes, not the sparkles.
		assertArrayEquals(mask(standard).tile(9), off.tile(9));
	}

	// ---- voided ----------------------------------------------------------------------------------------------

	private static final float[] VANILLA = new float[48];

	static {
		for (int i = 0; i < 48; i++) {
			VANILLA[i] = 0.05f + 0.01f * i;
		}
	}

	@Test
	void voidedStarSpeedAnchorAndLayersAreEffectiveSettings() {
		StyleEffect.EndPortal standard = new StyleEffect.EndPortal();
		assertEquals(1f, standard.starSpeed());
		assertEquals(1f, standard.starScale());
		assertEquals(1, standard.layerMin());
		assertEquals(15, standard.layerMax());
		assertEquals(StyleEffect.EndPortal.Anchor.SCREEN, standard.anchor());
		StyleEffect.EndPortal tuned = (StyleEffect.EndPortal) apply(standard, "star_speed", 3.0, "star_scale", 2.0, "layer_min", 4, "layer_max", 9, "anchor", "armor");
		assertEquals(3f, tuned.starSpeed());
		assertEquals(2f, tuned.starScale());
		assertEquals(4, tuned.layerMin());
		assertEquals(9, tuned.layerMax());
		assertEquals(StyleEffect.EndPortal.Anchor.ARMOR, tuned.anchor());
		assertEquals(standard, apply(standard, "star_speed", 1.0, "star_scale", 1.0, "layer_min", 1, "layer_max", 15, "anchor", "screen"));
		// Out-of-range values clamp; min above max is allowed (only the sky shows).
		StyleEffect.EndPortal clamped = (StyleEffect.EndPortal) apply(standard, "star_scale", 9.0, "layer_min", 99, "layer_max", 0);
		assertEquals(8f, clamped.starScale());
		assertEquals(15, clamped.layerMin());
		assertEquals(1, clamped.layerMax());
		// An old stored "layers" param is ignored (the range stays at its defaults).
		assertEquals(standard, apply(standard, "layers", 5.0));
		assertNotEquals(standard, tuned);
	}

	@Test
	void voidedStarScaleAndLayerRangeRoundTripThroughTheStrip() {
		float[] colors = VoidedColors.layerColors(PAL, VANILLA, 2f);
		int[] strip = VoidedColors.encode(VoidedColors.withSettings(colors, 3f, true, 2f, 4, 9));
		assertEquals(2f, VoidedColors.decodeScale(strip), 1e-6);
		assertEquals(4, VoidedColors.decodeLayerMin(strip));
		assertEquals(9, VoidedColors.decodeLayerMax(strip));
		assertEquals(3f, VoidedColors.decodeSpeed(strip), 1e-3, "speed and anchor are unaffected");
		assertTrue(VoidedColors.decodeArmor(strip));
		int[] extremes = VoidedColors.encode(VoidedColors.withSettings(colors, 1f, false, 0.25f, 15, 1));
		assertEquals(0.25f, VoidedColors.decodeScale(extremes), 1e-6);
		assertEquals(15, VoidedColors.decodeLayerMin(extremes));
		assertEquals(1, VoidedColors.decodeLayerMax(extremes), "min above max survives (the shader then draws only the sky)");
		assertEquals(8f, VoidedColors.decodeScale(VoidedColors.encode(VoidedColors.withSettings(colors, 1f, false, 8f, 1, 15))), 1e-6);
		assertFalse(Arrays.equals(strip, extremes));
	}

	@Test
	void voidedDefaultSettingsEncodeLikeTheStandardLookAndToday() {
		StyleEffect.EndPortal standard = new StyleEffect.EndPortal();
		float[] colors = VoidedColors.layerColors(PAL, VANILLA, 2f);
		int[] defaults = VoidedColors.encode(VoidedColors.withSettings(colors, standard.starSpeed(),
			standard.anchor() == StyleEffect.EndPortal.Anchor.ARMOR, standard.starScale(), standard.layerMin(), standard.layerMax()));
		assertArrayEquals(VoidedColors.encode(colors), defaults, "the standard settings are the no-settings strip");
		assertArrayEquals(VoidedColors.encode(VoidedColors.withSettings(colors, 1f, false)), defaults);
		// Texels 0-33 are exactly what they were before scale and range existed: colors, (speed hi, 0, 0), (speed lo, 0, 0).
		assertEquals(0xFF200000, defaults[VoidedColors.TEXELS]);
		assertEquals(0xFF000000, defaults[VoidedColors.TEXELS + 1]);
		assertEquals(1f, VoidedColors.decodeScale(defaults));
		assertEquals(1, VoidedColors.decodeLayerMin(defaults));
		assertEquals(15, VoidedColors.decodeLayerMax(defaults));
		// The layer colors no longer hide layers: the range does it in the shader.
		assertArrayEquals(colors, VoidedColors.decode(defaults), VoidedColors.RANGE / 65535f);
	}

	@Test
	void voidedStripCarriesStarSpeedAndAnchorAndKeysDiffer() {
		float[] colors = VoidedColors.layerColors(PAL, VANILLA, 2f);
		int[] plain = VoidedColors.encode(colors);
		assertEquals(VoidedColors.STRIP_TEXELS, plain.length);
		assertEquals(1f, VoidedColors.decodeSpeed(plain), "the default speed decodes exactly");
		assertEquals(1f, VoidedColors.decodeSpeed(VoidedColors.encode(VoidedColors.withSettings(colors, 1f, true))));
		assertFalse(VoidedColors.decodeArmor(plain));
		assertArrayEquals(plain, VoidedColors.encode(VoidedColors.withSettings(colors, 1f, false)), "the defaults add nothing");
		int[] fast = VoidedColors.encode(VoidedColors.withSettings(colors, 3f, true));
		assertEquals(3f, VoidedColors.decodeSpeed(fast), 1e-3);
		assertTrue(VoidedColors.decodeArmor(fast));
		assertFalse(Arrays.equals(plain, fast), "the strip (the cache key of the color texture) changes");
		assertFalse(Arrays.equals(plain, VoidedColors.encode(VoidedColors.withSettings(colors, 3f, false))));
		assertFalse(Arrays.equals(VoidedColors.encode(VoidedColors.withSettings(colors, 3f, false)), fast));
		assertEquals(8f, VoidedColors.decodeSpeed(VoidedColors.encode(VoidedColors.withSettings(colors, 8f, false))), 1e-3);
		// The colors themselves decode as before.
		float[] decoded = VoidedColors.decode(fast);
		for (int i = 0; i < colors.length; i++) {
			assertEquals(Math.min(colors[i], VoidedColors.RANGE), decoded[i], VoidedColors.RANGE / 65535.0 / 2 + 1e-7);
		}
	}

	@Test
	void voidedShadersReadTheStripForSpeedAndAnchor() throws IOException {
		String fragment = read("/assets/minecraft/shaders/core/rendertype_end_portal.fsh");
		String patched = VoidedShaderPatch.patch(fragment).orElseThrow();
		assertTrue(patched.contains("(trimsgalore_gameTime() * trimsgalore_starSpeed())"), "star speed scales the shader's game time");
		assertFalse(patched.contains("GameTime *"), patched);
		assertTrue(patched.contains("return fract(GameTime + "), "the pause offset is added to vanilla's game time");
		assertTrue(patched.contains("float trimsgalore_starSpeed()"));
		assertTrue(patched.contains("textureProj(Sampler0, trimsgalore_scaled(texProj0))"), "the sky is scaled too");
		assertTrue(patched.contains("trimsgalore_scaled(texProj0) * end_portal_layer(float(i + 1))"), "so is every star layer");
		assertTrue(patched.contains("if (i + 1 < trimsgalore_layerRange().x || i + 1 > trimsgalore_layerRange().y)"), "the range skips layers");
		String vertex = VoidedShaderPatch.patchVertex(read("/assets/minecraft/shaders/core/rendertype_end_portal.vsh")).orElseThrow();
		assertTrue(vertex.contains("in vec2 UV0;") && vertex.contains("texProj0 = vec4(UV0, 0.0, 1.0);"), vertex);
		assertTrue(vertex.contains("projection_from_position(gl_Position)"), "the screen position stays the default");
		assertTrue(VoidedShaderPatch.patchVertex("void main() {}").isEmpty());
	}

	private static String read(String resource) throws IOException {
		try (InputStream in = TunerStep2bTest.class.getResourceAsStream(resource)) {
			assertTrue(in != null, resource);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	// ---- echoing ---------------------------------------------------------------------------------------------

	private static final int[] SCULK = {0x051D25, 0x0A2A33, 0x0D3640, 0x11414C, 0x164D59, 0x2A8C8F, 0x5CD6CF, 0xC8FFF6};

	private static EchoingAnimation sculk() {
		int[] f0 = new int[8];
		int[] f1 = new int[8];
		for (int i = 0; i < 8; i++) {
			f0[i] = 0xFF000000 | SCULK[i];
			f1[i] = 0xFF000000 | SCULK[7 - i];
		}
		return EchoingAnimation.of(4, 2, new int[][] {f0, f1}, new int[] {0, 1}, new int[] {20, 20});
	}

	@Test
	void echoingBreathingSpeedMultipliesTheFrameRate() {
		EchoingAnimation a = sculk();
		StyleEffect.Echoing standard = new StyleEffect.Echoing();
		assertEquals(2f, standard.breathingSpeed(), "the default is today's twice vanilla");
		for (double t : new double[] {0, 1, 4.5, 10, 17.3, 55}) {
			assertEquals(a.frameAt(t), a.frameAt(t, standard.breathingSpeed()), "default = today at " + t);
		}
		StyleEffect.Echoing slow = echo("breathing_speed", 0.5);
		StyleEffect.Echoing fast = echo("breathing_speed", 4);
		assertEquals(0.5f, slow.breathingSpeed());
		assertEquals(4f, fast.breathingSpeed());
		assertNotEquals(a.frameAt(7, standard.breathingSpeed()), a.frameAt(7, fast.breathingSpeed()));
		assertNotEquals(a.frameAt(7, standard.breathingSpeed()), a.frameAt(7, slow.breathingSpeed()));
		assertEquals(standard, apply(standard, "breathing_speed", 2.0));
		// Twice the speed reaches the same frame in half the time.
		assertEquals(a.frameAt(10, 4), a.frameAt(20, 2));
		// The frame is in the EchoKey, so a different speed is a different cache key at the same time.
		var base = new CustomTrimTextureCache.EchoKey(BASE, PAL, a, a.frameAt(7, 2), false);
		assertNotEquals(base, new CustomTrimTextureCache.EchoKey(BASE, PAL, a, a.frameAt(7, 4), false));
	}

	@Test
	void echoingBloomShadeReplacesTheLightestTint() {
		EchoingShading.Shades shades = EchoingShading.shades(PAL);
		StyleEffect.Echoing standard = new StyleEffect.Echoing();
		assertEquals(-1, standard.bloomShade());
		assertEquals(standard, apply(standard, "bloom_color", "lightest"));
		assertEquals(standard, apply(standard, "bloom_color", "lightest", "bloom_shade", 4), "lightest ignores bloom_shade");
		StyleEffect.Echoing shade4 = echo("bloom_color", "palette", "bloom_shade", 4);
		assertEquals(4, shade4.bloomShade());
		assertEquals(5, echo("bloom_color", "palette", "bloom_shade", 5).bloomShade());
		// Today's strong bloom is the near-white tint; the palette option is that shade, at any strength.
		assertEquals(shades.hot(), EchoingShading.bloomColor(shades, 3, 0.9));
		assertEquals(shades.hot(), EchoingShading.bloomColor(shades, 3, 0.9, -1));
		assertEquals(PAL.color(4) | 0xFF000000, EchoingShading.bloomColor(shades, 3, 0.9, 4));
		assertEquals(PAL.color(4) | 0xFF000000, EchoingShading.bloomColor(shades, 3, 0.2, 4));
		assertNotEquals(EchoingShading.overlay(shades, 3, 0.9), EchoingShading.overlay(shades, 3, 0.9, 4));
		assertEquals(EchoingShading.overlay(shades, 3, 0.9), EchoingShading.overlay(shades, 3, 0.9, -1), "default = today");
		// The shade is in the timing, which every bloom cache key carries.
		var passiveA = new CustomTrimTextureCache.EchoPassiveKey(BASE, PAL, null, 0, 1, 100, EchoBlooms.Timing.of(standard));
		var passiveB = new CustomTrimTextureCache.EchoPassiveKey(BASE, PAL, null, 0, 1, 100, EchoBlooms.Timing.of(shade4));
		assertNotEquals(passiveA, passiveB);
		assertEquals(passiveA, new CustomTrimTextureCache.EchoPassiveKey(BASE, PAL, null, 0, 1, 100, EchoBlooms.Timing.DEFAULT));
		// Painted: the overlay of a blooming texel differs between the two options.
		int[] alpha = new int[] {255};
		EchoingAnimation a = sculk();
		int[] lightest = EchoingShading.paintOverlay(alpha, 1, 1, shades, a, 0, (x, y) -> 1.0);
		int[] picked = EchoingShading.paintOverlay(alpha, 1, 1, shades, a, 0, (x, y) -> 1.0, 4);
		assertFalse(Arrays.equals(lightest, picked));
		assertArrayEquals(lightest, EchoingShading.paintOverlay(alpha, 1, 1, shades, a, 0, (x, y) -> 1.0, -1));
	}

	@Test
	void echoingIdlePulseDefaultsToTodaysEightyTicksAndZeroIsOff() {
		StyleEffect.Echoing standard = new StyleEffect.Echoing();
		assertEquals(80, standard.idlePulseTicks(), "today's passive echo period");
		EchoBlooms.Timing today = EchoBlooms.Timing.DEFAULT;
		assertEquals(EchoBlooms.Timing.of(standard), today);
		for (int group = 0; group < 4; group++) {
			for (double t : new double[] {5, 77, 140, 260.5}) {
				assertEquals(EchoBlooms.passive(group, t), EchoBlooms.passive(group, t, EchoBlooms.Timing.of(standard)), "group " + group + " at " + t);
			}
			assertEquals(EchoBlooms.passivePhase(group), group * 80 / 4);
		}
		assertFalse(EchoBlooms.passive(1, 300).isEmpty());
		StyleEffect.Echoing off = echo("idle_pulse_ticks", 0);
		for (double t : new double[] {5, 77, 140, 260.5, 1000}) {
			assertTrue(EchoBlooms.passive(2, t, EchoBlooms.Timing.of(off)).isEmpty(), "off at " + t);
		}
		// A longer interval echoes less often (fewer alive at once); a shorter one more often.
		List<EchoBlooms.Bloom> rare = EchoBlooms.passive(0, 1000, EchoBlooms.Timing.of(echo("idle_pulse_ticks", 400)));
		List<EchoBlooms.Bloom> often = EchoBlooms.passive(0, 1000, EchoBlooms.Timing.of(echo("idle_pulse_ticks", 20)));
		assertTrue(often.size() > rare.size());
		// The timing is in the passive key.
		assertNotEquals(new CustomTrimTextureCache.EchoPassiveKey(BASE, PAL, null, 0, 1, 100, EchoBlooms.Timing.of(standard)),
			new CustomTrimTextureCache.EchoPassiveKey(BASE, PAL, null, 0, 1, 100, EchoBlooms.Timing.of(off)));
	}

	@Test
	void echoingDisabledTriggerBloomsOnlyThePiecesWhoseFlagIsOn() {
		StyleEffect.Echoing all = new StyleEffect.Echoing();
		assertEquals(StyleEffect.Echoing.ALL_TRIGGERS, all.triggers());
		assertEquals(all, apply(all, "bloom_footsteps", 1, "bloom_sounds", 1, "bloom_attacks", 1, "bloom_hurt", 1));
		EchoBlooms.Timing everything = EchoBlooms.Timing.of(all);
		EchoBlooms.Timing noAttacks = EchoBlooms.Timing.of(echo("bloom_attacks", 0));
		EchoBlooms.Timing noSounds = EchoBlooms.Timing.of(echo("bloom_sounds", 0));
		EchoBlooms.Timing noSteps = EchoBlooms.Timing.of(echo("bloom_footsteps", 0));
		EchoBlooms.Timing noHurt = EchoBlooms.Timing.of(echo("bloom_hurt", 0));
		EchoBlooms.Timing onlyHurt = EchoBlooms.Timing.of(echo("bloom_footsteps", 0, "bloom_sounds", 0, "bloom_attacks", 0));

		EchoBlooms blooms = new EchoBlooms();
		double t = 1000;
		blooms.attack(1, t);
		// An attack blooms the pieces with attacks on; those with it off never become "triggered" and draw no bloom of it.
		assertTrue(blooms.triggered(1, t + 1, everything));
		assertFalse(blooms.triggered(1, t + 1, noAttacks));
		assertTrue(blooms.triggered(1, t + 1, noSounds) && blooms.triggered(1, t + 1, noHurt));
		assertTrue(blooms.blooms(1, t + 1, noAttacks).stream().noneMatch(b -> b.trigger() == EchoBlooms.Trigger.ATTACKS));
		assertTrue(blooms.blooms(1, t + 1, everything).stream().anyMatch(b -> b.trigger() == EchoBlooms.Trigger.ATTACKS));
		assertTrue(blooms.blooms(1, t + 1, noSounds).stream().anyMatch(b -> b.trigger() == EchoBlooms.Trigger.ATTACKS));
		// The same wearer's pieces differ: one blooms, the other doesn't.
		assertNotEquals(blooms.blooms(1, t + 1, everything), blooms.blooms(1, t + 1, noAttacks));
		assertFalse(blooms.triggered(1, t + 1, onlyHurt));

		blooms.hit(2, t, 24, 25);
		assertTrue(blooms.triggered(2, t + 1, everything) && blooms.triggered(2, t + 1, onlyHurt));
		assertFalse(blooms.triggered(2, t + 1, noHurt));
		assertEquals(EchoBlooms.Trigger.HURT, blooms.stored(2).get(0).trigger());

		blooms.sound(3, t, 0.8, false);
		assertTrue(blooms.triggered(3, t + 1, noSteps) && !blooms.triggered(3, t + 1, noSounds));
		blooms.sound(4, t, 0.5, true);
		assertEquals(EchoBlooms.Trigger.FOOTSTEPS, blooms.stored(4).get(0).trigger());
		assertTrue(blooms.triggered(4, t + 1, noSounds) && !blooms.triggered(4, t + 1, noSteps));
		// A heard step (not the wearer's own) is still a footstep for the flag.
		blooms.sound(5, t, 0.3, false, true);
		assertEquals(EchoBlooms.Trigger.FOOTSTEPS, blooms.stored(5).get(0).trigger());
		assertFalse(blooms.triggered(5, t + 1, noSteps));
		// The flags are in the timing, so pieces never share a bloom texture or passive frame.
		assertNotEquals(everything, noAttacks);
		assertNotEquals(new CustomTrimTextureCache.EchoPassiveKey(BASE, PAL, null, 0, 1, 100, everything),
			new CustomTrimTextureCache.EchoPassiveKey(BASE, PAL, null, 0, 1, 100, noAttacks));
		// The wearer state is kept for the longest timing (all triggers on), whatever any piece asks.
		blooms.prune(t + 1, id -> true, EchoBlooms.Timing.LONGEST);
		assertEquals(5, blooms.size());
	}

	@Test
	void echoingDefaultsLeaveTheTimingAndBloomsAsToday() {
		StyleEffect.Echoing standard = new StyleEffect.Echoing();
		assertEquals(standard, apply(standard, "breathing_speed", 2.0, "bloom_speed", 0.75, "bloom_life", 110, "bloom_color", "lightest",
			"idle_pulse_ticks", 80, "bloom_footsteps", 1, "bloom_sounds", 1, "bloom_attacks", 1, "bloom_hurt", 1));
		EchoBlooms.Timing timing = EchoBlooms.Timing.of(standard);
		assertEquals(EchoBlooms.Timing.DEFAULT, timing);
		EchoBlooms blooms = new EchoBlooms();
		blooms.attack(9, 500);
		blooms.hit(9, 501, 10, 10);
		blooms.sound(9, 520, 0.7, false);
		assertEquals(blooms.blooms(9, 530), blooms.blooms(9, 530, timing));
		assertEquals(blooms.triggered(9, 530), blooms.triggered(9, 530, timing));
	}

	// ---- the shipped styles ----------------------------------------------------------------------------------

	@Test
	void shippedStylesDecodeTheirDeclaredParamsAndTheNewWordsAreListed() throws IOException {
		net.minecraft.SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
		for (String name : List.of("pulsing", "twinkling", "voided", "echoing", "slime", "magmatic", "gateway")) {
			com.google.gson.JsonObject json = com.google.gson.JsonParser.parseString(read("/data/trimsgalore/trimsgalore/trim_style/" + name + ".json"))
				.getAsJsonObject();
			var style = io.github.mackle449.trimsgalore.trim.TrimStyle.DIRECT_CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
			assertEquals(json.getAsJsonObject("params").size(), style.params().size(), name + ": the declared params are decoded");
			// Every declared default is the style effect's own value: a trim with all params at their defaults is the standard look.
			TreeMap<String, Value> defaults = new TreeMap<>();
			style.params().forEach((key, spec) -> defaults.put(key, spec.type() == io.github.mackle449.trimsgalore.trim.StyleParamSpec.Type.ENUM
				? new Value.Text(spec.defaultText()) : spec.type().pairs() ? new Value.Pairs(List.of()) : new Value.Num(spec.defaultNumber())));
			assertEquals(style.effect(), StyleSettings.apply(style.effect(), Optional.of(new StyleParams(defaults))), name + ": defaults = the effect");
			assertEquals(defaults.size(), StyleParams.sanitize(Optional.of(new StyleParams(defaults)), style.params()).orElseThrow().values().size(), name);
		}
		var twinkling = io.github.mackle449.trimsgalore.trim.TrimStyle.DIRECT_CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
			com.google.gson.JsonParser.parseString(read("/data/trimsgalore/trimsgalore/trim_style/twinkling.json"))).getOrThrow();
		assertTrue(twinkling.params().get("color").values().containsAll(List.of("lightest", "palette", "random", "under", "white")));
		assertEquals(1, twinkling.params().get("glow").defaultNumber(), "glow's default is today's full-bright sparkle");
		var echoing = io.github.mackle449.trimsgalore.trim.TrimStyle.DIRECT_CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
			com.google.gson.JsonParser.parseString(read("/data/trimsgalore/trimsgalore/trim_style/echoing.json"))).getOrThrow();
		assertEquals(80, echoing.params().get("idle_pulse_ticks").defaultNumber(), "today's passive echo period");
		// Every default the JSON declares is the effect's own value, so a trim with all defaults is the standard look.
		assertEquals(new StyleEffect.Echoing().breathingSpeed(), (float) echoing.params().get("breathing_speed").defaultNumber());
		assertEquals(new StyleEffect.Echoing().idlePulseTicks(), (int) echoing.params().get("idle_pulse_ticks").defaultNumber());
		assertEquals(new StyleEffect.Twinkling().glow() ? 1 : 0, (int) twinkling.params().get("glow").defaultNumber());
	}
}
