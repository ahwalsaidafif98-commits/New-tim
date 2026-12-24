package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.echoing.EchoBlooms;
import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingMask;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingParams;
import io.github.mackle449.trimsgalore.client.render.slime.SlimeShading;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedColors;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Dust Tuner step 2a: {@code style_params} reach the renderers. One effective step per style (effect, then the special
 * preset, then each explicit param); no params = today's look exactly.
 */
class StyleSettingsTest {
	private static final Identifier BASE = Identifier.withDefaultNamespace("trims/entity/humanoid/coast");
	private static final TrimPalette PALETTE = TrimPalette.of(new int[] {
		0xFFF0F0F0, 0xFFD0D0D0, 0xFFB0B0B0, 0xFF909090, 0xFF707070, 0xFF505050, 0xFF303030, 0xFF101010});
	private static final StyleEffect.AnimatedTexture GATEWAY = new StyleEffect.AnimatedTexture(
		Identifier.withDefaultNamespace("block/nether_portal"), 1f, 11);

	private static StyleParams params(Object... pairs) {
		TreeMap<String, Value> out = new TreeMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			out.put((String) pairs[i], pairs[i + 1] instanceof String t ? new Value.Text(t) : new Value.Num(((Number) pairs[i + 1]).doubleValue()));
		}
		return new StyleParams(out);
	}

	private static StyleEffect apply(StyleEffect effect, Object... pairs) {
		return StyleSettings.apply(effect, Optional.of(params(pairs)));
	}

	private static List<StyleEffect> allEffects() {
		return List.of(new StyleEffect.Pulsing(40, 7f), new StyleEffect.Twinkling(), new StyleEffect.Magmatic(), GATEWAY,
			new StyleEffect.EndPortal(), new StyleEffect.Echoing(), new StyleEffect.Slime());
	}

	private static LavaAnimation anim() {
		return new LavaAnimation(2, 1, new float[][] {{0, 100}, {100, 0}, {50, 50}}, new int[] {0, 1, 2}, new int[] {3, 3, 3});
	}

	@Test
	void noParamsIsExactlyTheEffect() {
		for (StyleEffect e : allEffects()) {
			assertEquals(e, StyleSettings.apply(e, Optional.empty()), e.kind().name());
			assertEquals(e, StyleSettings.apply(e, Optional.of(new StyleParams(Map.of()))), e.kind().name());
		}
	}

	@Test
	void paramsAtTheirDefaultsChangeNothing() {
		assertEquals(new StyleEffect.Pulsing(40, 7f), apply(new StyleEffect.Pulsing(40, 7f), "period_ticks", 40));
		assertEquals(new StyleEffect.Twinkling(), apply(new StyleEffect.Twinkling(),
			"sparkles_per_tick", (double) StyleEffect.Twinkling.DEFAULT_SPARKLES_PER_TICK, "sparkle_ticks", 8, "peak", 1.0));
		assertEquals(new StyleEffect.Slime(), apply(new StyleEffect.Slime(), "period_ticks", 60, "band_px", 24.0, "direction", "down",
			"shape", "tri", "mix", (double) StyleEffect.Slime.DEFAULT_MIX, "trim_brightness", 0.0));
		assertEquals(new StyleEffect.Magmatic(), apply(new StyleEffect.Magmatic(), "source", "flow", "speed", 1.0, "lightest_shade", 0, "darkest_shade", 5));
		assertEquals(GATEWAY, apply(GATEWAY, "speed", 1.0, "light", 11, "lightest_shade", 0, "darkest_shade", 7, "smoothing", 1));
		assertEquals(new StyleEffect.EndPortal(), apply(new StyleEffect.EndPortal(), "brightness", 2.0, "nearest_shade", 0, "farthest_shade", 7));
		assertEquals(new StyleEffect.Echoing(), apply(new StyleEffect.Echoing(), "bloom_speed", 0.75, "bloom_life", 110));
	}

	@Test
	void pulsingPeriod() {
		StyleEffect.Pulsing p = (StyleEffect.Pulsing) apply(new StyleEffect.Pulsing(40, 7f), "period_ticks", 100);
		assertEquals(100, p.periodTicks());
		// Half a period in, the slide is at its deepest; at the default period that time is back at the top.
		assertEquals(7f, StyleRenderer.shift(p, 50, 0f), 1e-5);
		assertEquals(0f, StyleRenderer.shift(new StyleEffect.Pulsing(40, 7f), 40, 0f), 1e-5);
	}

	@Test
	void twinklingRatePeakAndLength() {
		StyleEffect.Twinkling t = (StyleEffect.Twinkling) apply(new StyleEffect.Twinkling(), "sparkles_per_tick", 20, "sparkle_ticks", 30, "peak", 0.5);
		assertEquals(20f, t.sparklesPerTick());
		assertEquals(30, t.sparkleTicks());
		assertEquals(0.5f, t.peak());
		TwinklingMask mask = (TwinklingMask) StyleRenderer.overlay(t).orElseThrow();
		assertEquals(new TwinklingParams(20.0, 30, 0.5), mask.params());
		TwinklingMask standard = (TwinklingMask) StyleRenderer.overlay(new StyleEffect.Twinkling()).orElseThrow();
		assertEquals(TwinklingParams.DEFAULT, standard.params());
		assertEquals(TwinklingParams.DEFAULT_PEAK, standard.params().peak());
		// No sparkle goes above the peak, and they do reach it.
		double max = 0;
		for (int x = 0; x < TwinklingMask.TILE; x++) {
			for (int y = 0; y < TwinklingMask.TILE; y++) {
				for (int step = 0; step < 60; step++) {
					max = Math.max(max, mask.source(x, y, step / 2.0));
				}
			}
		}
		assertTrue(max > 0.4 && max <= 0.5 + 1e-9, "peak 0.5, got " + max);
	}

	@Test
	void slimeUpReversesTheWave() {
		StyleEffect.Slime up = (StyleEffect.Slime) apply(new StyleEffect.Slime(), "direction", "up");
		StyleEffect.Slime down = new StyleEffect.Slime();
		assertEquals(StyleEffect.Slime.Direction.UP, up.direction());
		for (double t : new double[] {0, 0.1, 0.35, 0.8}) {
			for (double y : new double[] {0, 5, 17, 31}) {
				assertEquals(SlimeShading.phase(y, 24f, -t, StyleEffect.Slime.Direction.DOWN),
					SlimeShading.phase(y, 24f, t, StyleEffect.Slime.Direction.UP), 1e-12);
				assertEquals(SlimeShading.phase(y, 24f, t), SlimeShading.phase(y, 24f, t, StyleEffect.Slime.Direction.DOWN), 0);
			}
		}
		int downAt = SlimeShading.color(PALETTE, 3, 10, down, 0.2);
		int upAt = SlimeShading.color(PALETTE, 3, 10, up, 0.2);
		assertNotEquals(downAt, upAt);
		assertEquals(downAt, SlimeShading.color(PALETTE, 3, 10, up, -0.2), "up at t = down at -t");
		assertEquals(SlimeShading.color(PALETTE, 3, 10, down, 0), SlimeShading.color(PALETTE, 3, 10, up, 0), "no motion at t = 0");
	}

	@Test
	void slimeTakesAllSixParams() {
		StyleEffect.Slime s = (StyleEffect.Slime) apply(new StyleEffect.Slime(), "period_ticks", 120, "band_px", 40.0, "direction", "up",
			"shape", "saw", "mix", 0.5, "trim_brightness", 0.25);
		assertEquals(new StyleEffect.Slime(120, 40f, 0.5f, StyleEffect.Slime.Shape.SAW, 0.25f, StyleEffect.Slime.Direction.UP), s);
	}

	@Test
	void gatewayShadesInvertAndSmoothingSnaps() {
		LavaShading.Range range = LavaShading.Range.of(GATEWAY);
		assertEquals(LavaShading.Range.FULL, range);
		StyleEffect.AnimatedTexture inverted = (StyleEffect.AnimatedTexture) apply(GATEWAY, "lightest_shade", 7, "darkest_shade", 0);
		LavaShading.Range flipped = LavaShading.Range.of(inverted);
		assertEquals(new LavaShading.Range(7f, 0f), flipped);
		assertEquals(0.0, LavaShading.shadeIndex(1.0, range), 1e-9);
		assertEquals(7.0, LavaShading.shadeIndex(1.0, flipped), 1e-9, "the brightest swirl takes shade 7 now");
		assertEquals(0.0, LavaShading.shadeIndex(0.0, flipped), 1e-9);
		assertFalse(Arrays.equals(LavaShading.recolor(new int[] {0xFFFFFFFF}, 1, 1, PALETTE, range, anim(), 0),
			LavaShading.recolor(new int[] {0xFFFFFFFF}, 1, 1, PALETTE, flipped, anim(), 0)));

		StyleEffect.AnimatedTexture sharp = (StyleEffect.AnimatedTexture) apply(GATEWAY, "smoothing", 0, "speed", 2.0, "light", 5);
		assertFalse(sharp.smoothing());
		assertEquals(2f, sharp.speed());
		assertEquals(5, sharp.light());
		LavaAnimation a = anim();
		boolean sawFade = false;
		for (double t = 0; t < 9; t += 0.25) {
			int smooth = a.frameAt(t, 1, true);
			int snapped = a.frameAt(t, 1, false);
			assertEquals(0, snapped % LavaAnimation.STEPS, "no cross-fade: always the start of a source frame");
			assertEquals(smooth - smooth % LavaAnimation.STEPS, snapped);
			assertEquals(smooth, a.frameAt(t, 1), "smoothing is the default");
			sawFade |= smooth % LavaAnimation.STEPS != 0;
		}
		assertTrue(sawFade);
		assertEquals(5, StyleRenderer.designedLook(sharp).lightEmission(), "the light param is the block-light floor");
		assertEquals(11, StyleRenderer.designedLook(GATEWAY).lightEmission());
	}

	@Test
	void magmaticDarkestShadeSourceAndSpeed() {
		StyleEffect.Magmatic m = (StyleEffect.Magmatic) apply(new StyleEffect.Magmatic(), "darkest_shade", 7, "source", "still", "speed", 3.0);
		assertEquals(LavaShading.Range.FULL, LavaShading.Range.of(m));
		assertEquals(LavaShading.Range.MAGMATIC, LavaShading.Range.of(new StyleEffect.Magmatic()));
		assertEquals(Identifier.withDefaultNamespace("block/lava_still"), m.texture());
		assertEquals(3f, m.speed());
		StyleEffect.Magmatic light = (StyleEffect.Magmatic) apply(new StyleEffect.Magmatic(), "lightest_shade", 2);
		assertEquals(new LavaShading.Range(2f, 5f), LavaShading.Range.of(light));
	}

	@Test
	void specialMagmaticParamOverridesThePresetField() {
		StyleEffect.Magmatic preset = (StyleEffect.Magmatic) SpecialPresets.presetSettings(new StyleEffect.Magmatic());
		assertEquals(LavaShading.Range.FULL, LavaShading.Range.of(preset), "the preset spans the whole palette");
		assertEquals(new LavaShading.Range(0f, 3f), LavaShading.Range.of((StyleEffect.Magmatic) StyleSettings.apply(preset, params("darkest_shade", 3))),
			"an explicit param wins over the preset");
		assertEquals(LavaShading.Range.FULL, LavaShading.Range.of((StyleEffect.Magmatic) StyleSettings.apply(preset, params("speed", 2.0))),
			"an absent param keeps the preset's value");
	}

	@Test
	void specialSlimeAndVoidedParamsOverridePresetFields() {
		StyleEffect.Slime slime = (StyleEffect.Slime) SpecialPresets.presetSettings(new StyleEffect.Slime());
		assertEquals(StyleEffect.Slime.Shape.SAW, slime.shape());
		StyleEffect.Slime tuned = (StyleEffect.Slime) StyleSettings.apply(slime, params("shape", "sine", "direction", "up"));
		assertEquals(StyleEffect.Slime.Shape.SINE, tuned.shape(), "explicit shape overrides the saw preset");
		assertEquals(0f, tuned.mix(), "the preset's mix 0 stays");
		assertEquals(1f, tuned.trimBrightness(), "the preset's trim brightness stays");
		assertEquals(StyleEffect.Slime.Direction.UP, tuned.direction());

		StyleEffect.EndPortal voided = (StyleEffect.EndPortal) SpecialPresets.presetSettings(new StyleEffect.EndPortal(5f));
		assertEquals(1f, voided.brightness(), "special Voided is brightness 1");
		assertEquals(StyleEffect.EndPortal.Background.END_SKY, voided.background(), "on vanilla's end sky");
		assertEquals(StyleEffect.EndPortal.Background.SKY,
			((StyleEffect.EndPortal) StyleSettings.apply(voided, params("background", "sky"))).background(), "a param overrides it");
		assertEquals(StyleEffect.EndPortal.Background.SKY, new StyleEffect.EndPortal().background(), "the standard look");
		assertEquals(StyleEffect.EndPortal.Background.END_SKY,
			((StyleEffect.EndPortal) StyleSettings.apply(new StyleEffect.EndPortal(), params("background", "end_sky"))).background(),
			"any recolor may take it");
		assertEquals(6f, ((StyleEffect.EndPortal) StyleSettings.apply(voided, params("brightness", 6.0))).brightness());
	}

	@Test
	void voidedBrightnessAndLayerShades() {
		StyleEffect.EndPortal e = (StyleEffect.EndPortal) apply(new StyleEffect.EndPortal(), "brightness", 4.0, "nearest_shade", 7, "farthest_shade", 0);
		assertEquals(4f, e.brightness());
		for (int i = 0; i < VoidedColors.LAYERS; i++) {
			assertEquals(VoidedColors.shadeIndex(i), VoidedColors.shadeIndex(i, 0, 7), "defaults are today's mapping, layer " + i);
			assertEquals(7 - VoidedColors.shadeIndex(i), VoidedColors.shadeIndex(i, e.nearestShade(), e.farthestShade()), "inverted, layer " + i);
		}
		assertEquals(3, VoidedColors.shadeIndex(0, 3, 3));
		assertEquals(2, VoidedColors.shadeIndex(15, 2, 5));
		assertEquals(5, VoidedColors.shadeIndex(0, 2, 5));
		float[] vanilla = new float[VoidedColors.LAYERS * 3];
		Arrays.fill(vanilla, 1f);
		// A palette with hues: a gray one scales every layer to the same peak whatever shade it takes.
		TrimPalette colorful = SpecialPresets.RAINBOW8;
		float[] standard = VoidedColors.layerColors(colorful, vanilla, 2f);
		assertTrue(Arrays.equals(standard, VoidedColors.layerColors(colorful, vanilla, 2f, 0, 7)));
		assertFalse(Arrays.equals(standard, VoidedColors.layerColors(colorful, vanilla, 2f, 7, 0)));
		assertFalse(Arrays.equals(standard, VoidedColors.layerColors(colorful, vanilla, 4f, 0, 7)));
	}

	@Test
	void echoingBloomLifeAndSpeed() {
		StyleEffect.Echoing e = (StyleEffect.Echoing) apply(new StyleEffect.Echoing(), "bloom_life", 200, "bloom_speed", 1.5);
		assertEquals(200, e.bloomLife());
		assertEquals(1.5f, e.bloomSpeed());
		EchoBlooms.Timing timing = EchoBlooms.Timing.of(e);
		assertEquals(200.0, EchoBlooms.life(1, timing), 1e-9);
		assertEquals(110.0, EchoBlooms.life(1), 1e-9, "the static default is the standard 110");
		assertEquals(EchoBlooms.Timing.DEFAULT, EchoBlooms.Timing.of(new StyleEffect.Echoing()));
		assertEquals(0.75, EchoBlooms.Timing.DEFAULT.speed(), 1e-9);
		assertEquals(30.0, EchoBlooms.radius(20, timing), 1e-9);
		assertEquals(15.0, EchoBlooms.radius(20), 1e-9);
		// A bloom that is long gone at the default life is still alive with a longer one.
		EchoBlooms.Bloom bloom = new EchoBlooms.Bloom(0, 1, false);
		assertFalse(bloom.aliveAt(150));
		assertTrue(bloom.aliveAt(150, timing));
		// Passive echoes: a longer life keeps more of them alive at once.
		assertTrue(EchoBlooms.passive(0, 1000, timing).size() > EchoBlooms.passive(0, 1000).size());
	}

	@Test
	void cacheKeysDifferForDifferentParams() {
		var slimeA = new CustomTrimTextureCache.SlimeKey(BASE, PALETTE, new StyleEffect.Slime(), 3, CustomTrimTextureCache.Kind.TRIM);
		var slimeUp = new CustomTrimTextureCache.SlimeKey(BASE, PALETTE, (StyleEffect.Slime) apply(new StyleEffect.Slime(), "direction", "up"), 3,
			CustomTrimTextureCache.Kind.TRIM);
		assertNotEquals(slimeA, slimeUp);
		assertEquals(slimeA, new CustomTrimTextureCache.SlimeKey(BASE, PALETTE, new StyleEffect.Slime(), 3, CustomTrimTextureCache.Kind.TRIM));

		LavaAnimation a = anim();
		var lavaA = new CustomTrimTextureCache.LavaKey(BASE, PALETTE, LavaShading.Range.of(new StyleEffect.Magmatic()), a, 0);
		var lavaB = new CustomTrimTextureCache.LavaKey(BASE, PALETTE,
			LavaShading.Range.of((StyleEffect.Magmatic) apply(new StyleEffect.Magmatic(), "darkest_shade", 7)), a, 0);
		assertNotEquals(lavaA, lavaB);

		var overlayA = new CustomTrimTextureCache.OverlayKey(BASE, StyleRenderer.overlay(new StyleEffect.Twinkling()).orElseThrow(), 0);
		var overlayPeak = new CustomTrimTextureCache.OverlayKey(BASE,
			StyleRenderer.overlay(apply(new StyleEffect.Twinkling(), "peak", 0.5)).orElseThrow(), 0);
		var overlayRate = new CustomTrimTextureCache.OverlayKey(BASE,
			StyleRenderer.overlay(apply(new StyleEffect.Twinkling(), "sparkles_per_tick", 50)).orElseThrow(), 0);
		assertNotEquals(overlayA, overlayPeak);
		assertNotEquals(overlayA, overlayRate);

		var passive = new CustomTrimTextureCache.EchoPassiveKey(BASE, PALETTE, null, 0, 1, 100, EchoBlooms.Timing.DEFAULT);
		var passiveLong = new CustomTrimTextureCache.EchoPassiveKey(BASE, PALETTE, null, 0, 1, 100,
			EchoBlooms.Timing.of((StyleEffect.Echoing) apply(new StyleEffect.Echoing(), "bloom_life", 300)));
		assertNotEquals(passive, passiveLong);

		var pulseA = new CustomTrimTextureCache.Key(BASE, StyleRenderer.shiftPalette(PALETTE, 2f));
		assertNotEquals(pulseA, new CustomTrimTextureCache.Key(BASE, StyleRenderer.shiftPalette(PALETTE, 3f)));
	}

	@Test
	void outOfRangeValuesNeverThrow() {
		StyleParams wild = params("period_ticks", -5, "sparkles_per_tick", 1e9, "sparkle_ticks", 0, "peak", 7, "speed", 0, "light", 99,
			"lightest_shade", -3, "darkest_shade", 12, "brightness", 100, "nearest_shade", 9, "farthest_shade", -1, "bloom_speed", -2,
			"bloom_life", 0, "band_px", 0, "mix", 3, "trim_brightness", -1, "source", "nonsense", "shape", 4);
		for (StyleEffect e : allEffects()) {
			StyleSettings.apply(e, wild);
		}
	}
}
