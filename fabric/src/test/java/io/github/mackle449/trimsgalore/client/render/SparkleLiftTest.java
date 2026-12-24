package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingMask;
import io.github.mackle449.trimsgalore.client.render.overlay.TwinklingParams;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The Twinkling sparkle lift (halfway to white in OKLab L) and the special opal preset. */
class SparkleLiftTest {
	private static final int[][] OPAL = {{255, 227, 220}, {240, 219, 185}, {194, 213, 179}, {155, 201, 193},
		{144, 180, 201}, {155, 154, 189}, {164, 132, 154}, {156, 117, 111}};

	private static void assertRgb(int[] expected, int argb) {
		int[] got = {(argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF};
		for (int i = 0; i < 3; i++) {
			assertTrue(Math.abs(expected[i] - got[i]) <= 1, "channel " + i + ": expected " + expected[i] + " got " + got[i]);
		}
	}

	@Test
	void liftTurnsNetheriteLightestIntoTheWorkbenchValue() {
		assertRgb(new int[] {170, 166, 170}, StyleRenderer.liftSparkle(0xFF5A575A));
	}

	@Test
	void liftLeavesWhiteUnchanged() {
		assertRgb(new int[] {255, 255, 255}, StyleRenderer.liftSparkle(0xFFFFFFFF));
	}

	@Test
	void opalPaletteMatchesTheWorkbench() {
		for (int k = 0; k < 8; k++) {
			assertRgb(OPAL[k], SpecialPresets.OPAL.color(k));
		}
	}

	/** The set the removed special-only branch sparkled in: every opal shade lifted. */
	private static TrimPalette oldOpalSparkles() {
		int[] out = new int[TrimPalette.SIZE];
		for (int k = 0; k < out.length; k++) {
			out[k] = StyleRenderer.liftSparkle(SpecialPresets.OPAL.color(k));
		}
		return TrimPalette.of(out);
	}

	@BeforeAll
	static void bootstrap() { // the style's additive ingredient needs the item registry
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** A special-capable Twinkling style. */
	private static Holder<TrimStyle> twinkling() {
		return Holder.direct(new TrimStyle(Ingredient.of(Items.GLOWSTONE_DUST), new StyleEffect.Twinkling(), Component.literal("Twinkling"), true));
	}

	private static TwinklingMask overlay(PaletteSource source, Optional<StyleParams> params) {
		return (TwinklingMask) StyleRenderer.overlay(source, Optional.of(twinkling()), params, Optional.of(SpecialPresets.OPAL)).orElseThrow();
	}

	@Test
	void specialPresetSetsOnlyTheSparkleColorToRandom() {
		StyleEffect.Twinkling standard = new StyleEffect.Twinkling();
		StyleEffect.Twinkling preset = (StyleEffect.Twinkling) SpecialPresets.presetSettings(standard);
		assertEquals(StyleEffect.Twinkling.Color.RANDOM, preset.color());
		assertEquals(standard, StyleSettings.apply(preset, new StyleParams(Map.of("color", new StyleParams.Value.Text("lightest")))));
	}

	@Test
	void specialMaskIsTheOldOpalSparkleSet() {
		TwinklingMask mask = overlay(new PaletteSource.None(), Optional.empty());
		assertEquals(new TwinklingMask(TwinklingParams.DEFAULT, oldOpalSparkles()), mask);
		// an unrelated explicit param keeps the preset's color
		StyleParams peak = new StyleParams(Map.of("peak", new StyleParams.Value.Num(0.5)));
		assertEquals(oldOpalSparkles(), overlay(new PaletteSource.None(), Optional.of(peak)).shades());
	}

	@Test
	void specialTrimWithAnExplicitColorGetsNoOverride() {
		for (String color : new String[] {"lightest", "white", "palette"}) {
			StyleParams params = new StyleParams(Map.of("color", new StyleParams.Value.Text(color)));
			TwinklingMask mask = overlay(new PaletteSource.None(), Optional.of(params));
			assertFalse(mask.colored(), color);
			assertEquals(overlay(new PaletteSource.Colors(SpecialPresets.OPAL), Optional.of(params)), mask, color);
		}
		// a trim with its own palette takes no preset: the standard single tint
		assertFalse(overlay(new PaletteSource.Colors(SpecialPresets.OPAL), Optional.empty()).colored());
	}

	@Test
	void randomShadeIsDeterministicAndSpreadsOverAllShades() {
		assertEquals(TwinklingMask.shade(5, 9, 3), TwinklingMask.shade(5, 9, 3));
		Set<Integer> seen = new HashSet<>();
		int[] counts = new int[8];
		for (int x = 0; x < TwinklingMask.TILE; x++) {
			for (int y = 0; y < TwinklingMask.TILE; y++) {
				int shade = TwinklingMask.shade(x, y, 2);
				assertTrue(shade >= 0 && shade < 8);
				seen.add(shade);
				counts[shade]++;
			}
		}
		assertEquals(8, seen.size());
		for (int count : counts) {
			assertTrue(count > 4096 / 8 / 2, "uneven spread " + java.util.Arrays.toString(counts));
		}
	}

	@Test
	void coloredMaskFramesCarryOnlyOpalShades() {
		TwinklingMask mask = overlay(new PaletteSource.None(), Optional.empty());
		assertTrue(mask.colored());
		long step = 40;
		int[] alpha = mask.tile(step);
		int[] rgb = mask.colorTile(step);
		Set<Integer> allowed = new HashSet<>();
		for (int k = 0; k < 8; k++) {
			allowed.add(oldOpalSparkles().color(k) & 0xFFFFFF);
		}
		int lit = 0;
		Set<Integer> used = new HashSet<>();
		for (int i = 0; i < alpha.length; i++) {
			if (alpha[i] > 0) {
				lit++;
				assertTrue(allowed.contains(rgb[i]));
				used.add(rgb[i]);
			}
		}
		assertTrue(lit > 0 && used.size() > 1);
		assertNotNull(mask.colorTile(step));
		assertEquals(false, new TwinklingMask().colored());
	}
}
