package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.lava.LavaAnimation;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedColors;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedShaderPatch;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Special presets against the workbench (v96: {@code RAINBOW8}, {@code uncPulse}, {@code texPal}, {@code uncPreset}).
 * Vanilla palettes, textures and the end portal shader are read from the Minecraft client jar on the test classpath,
 * never copied here; the pinned numbers are the workbench's outputs.
 */
class SpecialPresetsTest {
	private static final int[][] RAINBOW8 = {
		{237, 118, 103}, {213, 141, 0}, {150, 170, 41}, {0, 187, 132}, {0, 182, 208}, {85, 161, 249}, {171, 135, 238}, {221, 117, 182}};

	@Test
	void rainbow8MatchesTheWorkbench() {
		assertPalette(RAINBOW8, SpecialPresets.RAINBOW8, 1);
	}

	@Test
	void rainbow8HuesAreDistinct() {
		assertTrue(SpecialPresets.RAINBOW8.color(0) != SpecialPresets.RAINBOW8.color(7), "shade 0 and 7 differ");
		assertEquals(8, java.util.stream.IntStream.range(0, 8).map(SpecialPresets.RAINBOW8::color).distinct().count());
	}

	@Test
	void specialPulsingIsTheUsersPreset() throws IOException {
		assertPalette(new int[][] {{255, 79, 64}, {240, 126, 0}, {150, 170, 0}, {0, 196, 54}, {0, 191, 229}, {33, 132, 255},
			{162, 80, 255}, {250, 80, 193}}, SpecialPresets.SPECIAL_PULSING, 0);
		StyleEffect.Pulsing e = SpecialPresets.specialPulsing(new StyleEffect.Pulsing(40, 7f));
		assertEquals(320, e.periodTicks());
		assertTrue(e.fade() && !e.loop() && e.smooth());
		assertEquals(StyleEffect.Pulsing.Interp.SMOOTH, e.colorFade());
		assertEquals(8, e.stops().size());
		assertEquals(16, e.curve().size());
		for (int k = 0; k < 8; k++) {
			assertEquals(new StyleEffect.Pulsing.Stop((k + 0.5) / 8, k, 6, 0), e.stops().get(k));
			assertEquals(new StyleEffect.Pulsing.Point(k / 8.0, -1), e.curve().get(2 * k));
			assertEquals(new StyleEffect.Pulsing.Point((k + 0.5) / 8, 0), e.curve().get(2 * k + 1));
		}
		assertEquals(e, SpecialPresets.settings(new StyleEffect.Pulsing(40, 7f)));
		// special Pulsing at a few ticks = the workbench's advPal (fixtures: tools/pulse-fixtures.mjs, case special_pulsing)
		PulseTimelineTest.checkFixture(new RainbowPulse(SpecialPresets.MATERIALS, vanillaMaterials()), "special_pulsing",
			SpecialPresets.SPECIAL_PULSING, e);
	}

	@Test
	void generatedRampsNeverUseLapisAsTemplate() throws IOException {
		RainbowPulse pulse = new RainbowPulse(SpecialPresets.MATERIALS, vanillaMaterials());
		TrimPalette lapis = vanillaMaterials().get(SpecialPresets.MATERIALS.indexOf("lapis"));
		for (int k = 0; k < 8; k++) { // lapis' own colors and a hue sweep
			assertTrue(!"lapis".equals(pulse.templateFor(lapis.color(k))), "lapis shade " + k);
		}
		for (int h = 0; h < 360; h += 5) {
			double a = Math.toRadians(h);
			for (double l : new double[] {0.4, 0.6, 0.8}) {
				assertTrue(!"lapis".equals(pulse.templateFor(SpecialPresets.fromOklab(l, 0.12 * Math.cos(a), 0.12 * Math.sin(a)))), "hue " + h);
			}
		}
	}

	@Test
	void texturePaletteBinsByValueAndFillsEmptyBandsFromNeighbours() {
		// Bands: v 1 -> 0, v 0.5 -> round(3.5) = 4, v 0 -> 7; two texels in band 0 average in OKLab.
		int white = 0xFFFFFFFF;
		int black = 0xFF000000;
		int red = 0xFFFF0000;
		int[][] frames = {{white, black}, {red, white}};
		float[][] values = {{1f, 0f}, {0.5f, 1f}};
		TrimPalette p = SpecialPresets.texturePalette(frames, values);
		assertEquals(white, p.color(0));
		assertEquals(red, p.color(4));
		assertEquals(black, p.color(7));
		// Empty bands copy the nearest filled band below (lower index), else above.
		for (int k : new int[] {1, 2, 3}) {
			assertEquals(white, p.color(k), "band " + k);
		}
		assertEquals(red, p.color(5));
		assertEquals(red, p.color(6));
		// Only a dark band filled: the lighter bands take it from above.
		TrimPalette dark = SpecialPresets.texturePalette(new int[][] {{black}}, new float[][] {{0f}});
		for (int k = 0; k < 8; k++) {
			assertEquals(black, dark.color(k));
		}
		// The OKLab mean of a band, not the sRGB mean.
		TrimPalette mixed = SpecialPresets.texturePalette(new int[][] {{white, black}}, new float[][] {{0.5f, 0.5f}});
		double[] q = SpecialPresets.oklab(mixed.color(4));
		assertEquals(0.5, q[0], 0.01);
	}

	@Test
	void vanillaTexturePalettesMatchTheWorkbench() throws IOException {
		assertPalette(new int[][] {{240, 202, 91}, {234, 181, 76}, {229, 162, 63}, {223, 142, 49}, {218, 122, 36}, {211, 102, 23},
			{205, 82, 14}, {200, 69, 9}}, animation("block/lava_flow", 3).texturePalette(), 3);
		assertPalette(new int[][] {{172, 87, 231}, {162, 74, 228}, {152, 60, 224}, {139, 45, 219}, {124, 31, 214}, {107, 18, 206},
			{85, 6, 193}, {63, 0, 174}}, animation("block/nether_portal", 1).texturePalette(), 3);
	}

	@Test
	void voidedPresetPaletteAndLayerColorsMatchTheWorkbench() throws IOException {
		float[] vanilla;
		try (InputStream in = SpecialPresetsTest.class.getResourceAsStream("/assets/minecraft/shaders/core/rendertype_end_portal.fsh")) {
			assertTrue(in != null, "vanilla end portal shader not on the test classpath");
			vanilla = VoidedShaderPatch.vanillaColors(new String(in.readAllBytes(), StandardCharsets.UTF_8)).orElseThrow();
		}
		TrimPalette preset = SpecialPresets.voidedPalette(vanilla);
		assertPalette(new int[][] {{192, 255, 228}, {245, 213, 255}, {243, 247, 255}, {195, 214, 255}, {189, 214, 255}, {196, 255, 234},
			{142, 255, 253}, {123, 242, 255}}, preset, 1);
		StyleEffect.EndPortal settings = (StyleEffect.EndPortal) SpecialPresets.settings(new StyleEffect.EndPortal(0.5f));
		assertEquals(SpecialPresets.VOIDED_BRIGHTNESS, settings.brightness());
		assertEquals(StyleEffect.EndPortal.Background.END_SKY, settings.background(), "special Voided keeps vanilla's sky");
		assertEquals(2f, StyleEffect.EndPortal.DEFAULT_BRIGHTNESS);
		// Workbench pin taken at brightness 2 (the standard default); the special preset itself is 1 (user 2026-11-22).
		float[] layers = VoidedColors.layerColors(preset, vanilla, StyleEffect.EndPortal.DEFAULT_BRIGHTNESS);
		double[][] expected = {{0.0439, 0.1968, 0.2216}, {0.038, 0.1703, 0.1918}, {0.055, 0.2034, 0.1998}, {0.0621, 0.2297, 0.2256}};
		for (int i = 0; i < expected.length; i++) {
			for (int c = 0; c < 3; c++) {
				assertEquals(expected[i][c], layers[i * 3 + c], 0.002, "layer " + i + " channel " + c);
			}
		}
		// The special look (brightness 1) is still vanilla's colors: each shade's first layer matches vanilla's (the preset
		// is 8-bit sRGB), and every layer keeps vanilla's peak channel (none is black).
		float[] drawn = VoidedColors.layerColors(preset, vanilla, SpecialPresets.VOIDED_BRIGHTNESS);
		for (int i = 0; i < VoidedColors.LAYERS; i++) {
			float peak = Math.max(drawn[i * 3], Math.max(drawn[i * 3 + 1], drawn[i * 3 + 2]));
			assertEquals(Math.max(vanilla[i * 3], Math.max(vanilla[i * 3 + 1], vanilla[i * 3 + 2])), peak, 1e-6, "peak of layer " + i);
			if (i == 0 || VoidedColors.shadeIndex(i - 1) != VoidedColors.shadeIndex(i)) {
				for (int c = 0; c < 3; c++) {
					assertEquals(vanilla[i * 3 + c], drawn[i * 3 + c], 0.004, "layer " + i + " channel " + c);
				}
			}
		}
		// Brightness 8 on the brightest vanilla layer still encodes without clipping.
		float[] max = VoidedColors.layerColors(preset, vanilla, StyleEffect.EndPortal.MAX_BRIGHTNESS);
		float[] decoded = VoidedColors.decode(VoidedColors.encode(max));
		for (int i = 0; i < max.length; i++) {
			assertTrue(max[i] < VoidedColors.RANGE, "channel " + i + " under the range");
			assertEquals(max[i], decoded[i], VoidedColors.RANGE / 65535.0, "channel " + i);
		}
	}

	@Test
	void presetSettingsPerStyle() {
		StyleEffect.Slime slime = (StyleEffect.Slime) SpecialPresets.settings(new StyleEffect.Slime(80, 16f, 0.5f));
		assertEquals(new StyleEffect.Slime(80, 16f, 0f, StyleEffect.Slime.Shape.SAW, 1f), slime);
		StyleEffect.Magmatic magmatic = new StyleEffect.Magmatic();
		StyleEffect.AnimatedTexture gateway = new StyleEffect.AnimatedTexture(Identifier.withDefaultNamespace("block/nether_portal"), 1f, 11);
		assertEquals(magmatic, SpecialPresets.settings(magmatic));
		assertEquals(LavaShading.Range.FULL, LavaShading.Range.of((StyleEffect.Magmatic) SpecialPresets.presetSettings(magmatic)),
			"special Magmatic spans 0 to 7");
		assertEquals(LavaShading.Range.MAGMATIC, LavaShading.Range.of(magmatic));
		assertEquals(LavaShading.Range.FULL, LavaShading.Range.of((StyleEffect.AnimatedTexture) SpecialPresets.presetSettings(gateway)),
			"special Gateway keeps 0..7");
		StyleEffect.AnimatedTexture standard = new StyleEffect.AnimatedTexture(Identifier.withDefaultNamespace("block/nether_portal"), 1f, 11, 1, 6, true);
		StyleEffect.AnimatedTexture special = (StyleEffect.AnimatedTexture) SpecialPresets.presetSettings(standard);
		assertEquals(0, special.lightestShade());
		assertEquals(7, special.darkestShade());
		assertEquals(new LavaShading.Range(1, 6), LavaShading.Range.of(standard));
	}

	// ---- helpers ----

	private static int[][] flat(int r, int g, int b) {
		int[][] out = new int[8][];
		Arrays.fill(out, new int[] {r, g, b});
		return out;
	}

	private static void assertPalette(int[][] expected, TrimPalette actual, int tolerance) {
		for (int k = 0; k < 8; k++) {
			int argb = actual.color(k);
			int[] rgb = {(argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF};
			for (int c = 0; c < 3; c++) {
				assertEquals(expected[k][c], rgb[c], tolerance, "shade " + k + " channel " + c + ": " + Arrays.toString(rgb));
			}
		}
	}

	private static BufferedImage image(String path) throws IOException {
		try (InputStream in = SpecialPresetsTest.class.getResourceAsStream(path)) {
			assertTrue(in != null, path + " not on the test classpath");
			return ImageIO.read(in);
		}
	}

	/** The vanilla material palettes in the workbench's order (the game's own copies). */
	static List<TrimPalette> vanillaMaterials() throws IOException {
		List<TrimPalette> out = new ArrayList<>();
		for (String m : SpecialPresets.MATERIALS) {
			Identifier id = SpecialPresets.materialPalette(m);
			BufferedImage image = image("/assets/" + id.getNamespace() + "/textures/palettes/" + id.getPath() + ".png");
			int[] colors = new int[8];
			for (int i = 0; i < 8; i++) {
				colors[i] = image.getRGB(i, 0) | 0xFF000000;
			}
			out.add(TrimPalette.of(colors));
		}
		return out;
	}

	/** A vanilla animated texture as the game's loader reads it (square frames, Rec.709 luma, frames in order). */
	private static LavaAnimation animation(String texture, int frametime) throws IOException {
		BufferedImage image = image("/assets/minecraft/textures/" + texture + ".png");
		int w = image.getWidth();
		int count = image.getHeight() / w;
		float[][] luma = new float[count][w * w];
		int[][] colors = new int[count][w * w];
		for (int f = 0; f < count; f++) {
			for (int y = 0; y < w; y++) {
				for (int x = 0; x < w; x++) {
					int argb = image.getRGB(x, f * w + y);
					colors[f][y * w + x] = argb | 0xFF000000;
					luma[f][y * w + x] = 0.2126f * ((argb >> 16) & 0xFF) + 0.7152f * ((argb >> 8) & 0xFF) + 0.0722f * (argb & 0xFF);
				}
			}
		}
		int[] order = new int[count];
		int[] durations = new int[count];
		for (int i = 0; i < count; i++) {
			order[i] = i;
			durations[i] = frametime;
		}
		return new LavaAnimation(w, w, luma, colors, order, durations);
	}
}
