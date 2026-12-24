package io.github.mackle449.trimsgalore.client.render.voided;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Voided's palette-to-layer-colors math against the workbench mockup ({@code epTints}, v31), and the shader patch.
 * Vanilla's shader and its colors are read from the Minecraft client jar on the test classpath, never copied here.
 */
class VoidedColorsTest {
	/** The mockup's vanilla gold trim palette (sRGB). */
	private static final TrimPalette GOLD = TrimPalette.of(
		0xFFFFFD90, 0xFFECD93F, 0xFFDEB12D, 0xFFB16712, 0xFFA0450A, 0xFF803503, 0xFF712D00, 0xFF572300);

	private static String vanillaSource;
	private static float[] vanilla;

	@BeforeAll
	static void readVanillaShader() throws IOException {
		try (InputStream in = VoidedColorsTest.class.getResourceAsStream("/assets/minecraft/shaders/core/rendertype_end_portal.fsh")) {
			assertTrue(in != null, "vanilla end portal shader not on the test classpath");
			vanillaSource = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		vanilla = VoidedShaderPatch.vanillaColors(vanillaSource).orElseThrow();
	}

	/** The mockup, transcribed: {@code lin = pal[round(7 - i*7/15)].map(toLin); k = max(vc) * br / max(lin)}. */
	private static double[] mockup(TrimPalette palette, int layer, double brightness) {
		int argb = palette.color((int) Math.round(7 - layer * 7.0 / 15));
		double[] lin = new double[3];
		for (int c = 0; c < 3; c++) {
			double v = ((argb >> (16 - 8 * c)) & 0xFF) / 255.0;
			lin[c] = v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
		}
		double m = Math.max(lin[0], Math.max(lin[1], lin[2]));
		double[] vc = {vanilla[layer * 3], vanilla[layer * 3 + 1], vanilla[layer * 3 + 2]};
		if (m <= 1e-6) {
			return new double[3];
		}
		double k = Math.max(vc[0], Math.max(vc[1], vc[2])) * brightness / m;
		return new double[] {lin[0] * k, lin[1] * k, lin[2] * k};
	}

	@Test
	void layerColorsMatchTheMockup() {
		for (float brightness : new float[] {1.25f, 1f, 0.5f}) {
			float[] colors = VoidedColors.layerColors(GOLD, vanilla, brightness);
			for (int i = 0; i < VoidedColors.LAYERS; i++) {
				double[] expected = mockup(GOLD, i, brightness);
				for (int c = 0; c < 3; c++) {
					assertEquals(expected[c], colors[i * 3 + c], 1e-6, "layer " + i + " channel " + c + " at brightness " + brightness);
				}
			}
		}
		// Front layer 15 takes the lightest gold shade (#FFFD90, red = 1.0 linear): red = 1.25 x vanilla's peak channel.
		float[] colors = VoidedColors.layerColors(GOLD, vanilla, 1.25f);
		float peak = Math.max(vanilla[45], Math.max(vanilla[46], vanilla[47]));
		assertEquals(1.25f * peak, colors[45], 1e-6f);
	}

	@Test
	void backLayersAreDarkFrontLayersLight() {
		int[] expected = {7, 7, 6, 6, 5, 5, 4, 4, 3, 3, 2, 2, 1, 1, 0, 0};
		for (int i = 0; i < VoidedColors.LAYERS; i++) {
			assertEquals(expected[i], VoidedColors.shadeIndex(i), "layer " + i);
		}
	}

	@Test
	void blackShadeIsBlackNotVanillas() {
		TrimPalette black = TrimPalette.of(0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000);
		assertArrayEquals(new float[48], VoidedColors.layerColors(black, vanilla, 1.25f));
		// One black shade (7, the sky's and the farthest layers') leaves the others colored.
		int[] shades = new int[8];
		for (int k = 0; k < 7; k++) {
			shades[k] = GOLD.color(k);
		}
		shades[7] = 0xFF000000;
		float[] mixed = VoidedColors.layerColors(TrimPalette.of(shades), vanilla, 1.25f);
		for (int i = 0; i < VoidedColors.LAYERS; i++) {
			float sum = mixed[i * 3] + mixed[i * 3 + 1] + mixed[i * 3 + 2];
			assertEquals(VoidedColors.shadeIndex(i) == 7, sum == 0f, "layer " + i);
		}
	}

	@Test
	void recolorSkyIsTheRec709WeightedSumOfTheTexelAsSampled() {
		// Gray stays itself, black and white too.
		for (double v : new double[] {0, 0.02, 0.5, 1}) {
			assertEquals(v, VoidedColors.skyGray(v, v, v), 1e-9, "gray " + v);
		}
		assertEquals(0.2126, VoidedColors.skyGray(1, 0, 0), 1e-12);
		assertEquals(0.7152, VoidedColors.skyGray(0, 1, 0), 1e-12);
		assertEquals(0.0722, VoidedColors.skyGray(0, 0, 1), 1e-12);
		// No sRGB-to-linear step: the end sky's mean purple (115, 88, 156) gives 98.65, as sampled.
		assertEquals(98.65, VoidedColors.skyGray(115 / 255.0, 88 / 255.0, 156 / 255.0) * 255, 0.01);
	}

	@Test
	void starScaleUpToEightAndTheBackgroundRoundTripThroughTheStrip() {
		float[] colors = VoidedColors.layerColors(GOLD, vanilla, 2f);
		for (float scale : new float[] {0.25f, 1f, 4f, 7.95f, 8f}) {
			for (StyleEffect.EndPortal.Background background : StyleEffect.EndPortal.Background.values()) {
				int[] strip = VoidedColors.encode(VoidedColors.withSettings(colors, 2f, true, scale, 3, 12, background));
				assertEquals(scale, VoidedColors.decodeScale(strip), 0.5 / VoidedColors.SCALE_SCALE + 1e-6, "scale " + scale);
				assertEquals(background, VoidedColors.decodeBackground(strip));
				assertEquals(2f, VoidedColors.decodeSpeed(strip));
				assertEquals(3, VoidedColors.decodeLayerMin(strip));
				assertEquals(12, VoidedColors.decodeLayerMax(strip));
			}
		}
		assertEquals(8f, StyleEffect.EndPortal.MAX_STAR_SCALE);
		assertTrue(StyleEffect.EndPortal.MAX_STAR_SCALE * VoidedColors.SCALE_SCALE <= 65535, "the maximum fits 16 bits");
		assertEquals(StyleEffect.EndPortal.Background.SKY, VoidedColors.decodeBackground(VoidedColors.encode(colors)), "a bare color array");
	}

	@Test
	void patchedShaderDecodesScaleAndGraysTheSkyUnlessEndSky() {
		String patched = VoidedShaderPatch.patch(vanillaSource).orElseThrow();
		assertTrue(patched.contains("return floor(t.r * 65280.0 + t.g * 255.0 + 0.5) / 4096.0;"), patched);
		assertTrue(patched.contains("trimsgalore_sky(textureProj(Sampler0, trimsgalore_scaled(texProj0))).rgb"), patched);
		assertTrue(patched.contains("if (int(texelFetch(Sampler2, ivec2(" + (VoidedColors.TEXELS + 2) + ", 0), 0).b * 255.0 + 0.5) == "
			+ StyleEffect.EndPortal.Background.END_SKY.ordinal() + ")"), patched);
		assertTrue(patched.contains("return vec4(vec3(dot(sky.rgb, vec3(0.2126, 0.7152, 0.0722))), sky.a);"), patched);
		assertFalse(patched.contains("trimsgalore_sky(textureProj(Sampler1"), "the star texture is already gray");
	}

	@Test
	void encodedColorsDecodeWithin16BitPrecision() {
		float[] colors = VoidedColors.layerColors(GOLD, vanilla, 2f);
		float[] decoded = VoidedColors.decode(VoidedColors.encode(colors));
		for (int i = 0; i < colors.length; i++) {
			assertEquals(Math.min(colors[i], VoidedColors.RANGE), decoded[i], VoidedColors.RANGE / 65535.0 / 2 + 1e-7, "channel " + i);
		}
		float[] vanillaDecoded = VoidedColors.decode(VoidedColors.encode(vanilla));
		for (int i = 0; i < vanilla.length; i++) {
			assertEquals(vanilla[i], vanillaDecoded[i], VoidedColors.RANGE / 65535.0 / 2 + 1e-7);
		}
	}

	@Test
	void patchReplacesTheColorsConstantWithTheSampler() {
		assertEquals(48, vanilla.length);
		assertTrue(vanilla[0] > 0 && vanilla[0] < 1);
		String patched = VoidedShaderPatch.patch(vanillaSource).orElseThrow();
		assertFalse(patched.contains("COLORS"), patched);
		assertTrue(patched.contains("uniform sampler2D " + VoidedShaderPatch.COLORS_SAMPLER + ";"));
		assertTrue(patched.contains("trimsgalore_layerColor(int(0))") && patched.contains("trimsgalore_layerColor(int(i))"), patched);
		// The rest is vanilla's: the parallax layer function and the main loop survive.
		assertTrue(patched.contains("end_portal_layer") && patched.contains("PORTAL_LAYERS"));
		// A source without the constant isn't patched (the trim then draws unstyled).
		assertTrue(VoidedShaderPatch.patch("void main() {}").isEmpty());
		assertTrue(VoidedShaderPatch.vanillaColors("void main() {}").isEmpty());
		assertEquals(Arrays.toString(vanilla), Arrays.toString(VoidedShaderPatch.vanillaColors(vanillaSource).orElseThrow()));
	}

	@Test
	void timeTexelCarriesThePauseOffsetAsAWrappedDayFraction() {
		assertEquals(0.0, VoidedColors.decodeTimeOffset(VoidedColors.timeTexel(0)));
		// 1 tick = 1/24000 of vanilla's GameTime; 24 bits resolve it to about 0.0014 ticks.
		double step = 1.0 / VoidedColors.TIME_STEPS;
		assertEquals(1 / 24000.0, VoidedColors.decodeTimeOffset(VoidedColors.timeTexel(1)), step);
		assertEquals(0.5, VoidedColors.decodeTimeOffset(VoidedColors.timeTexel(12000)), step);
		// Whole days wrap away (the shader takes fract(GameTime + offset)), as does a value just under a day.
		assertEquals(250 / 24000.0, VoidedColors.decodeTimeOffset(VoidedColors.timeTexel(3 * 24000 + 250)), step);
		assertEquals(0.0, VoidedColors.decodeTimeOffset(VoidedColors.timeTexel(24000 - 1e-6)), step);
		// Opaque, and the strip from encode starts at offset 0 (so the color key ignores time).
		int[] strip = VoidedColors.encode(new float[VoidedColors.LAYERS * 3]);
		assertEquals(VoidedColors.TIME_TEXEL + 1, strip.length);
		assertEquals(VoidedColors.timeTexel(0), strip[VoidedColors.TIME_TEXEL]);
		assertEquals(0xFF, VoidedColors.timeTexel(777.25) >>> 24);
	}
}
