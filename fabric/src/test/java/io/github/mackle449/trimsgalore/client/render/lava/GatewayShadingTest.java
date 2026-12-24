package io.github.mackle449.trimsgalore.client.render.lava;

import static org.junit.jupiter.api.Assertions.*;

import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import org.junit.jupiter.api.Test;

/** Gateway (animated_texture): portal luminance -> palette shade in OKLab over the whole palette (0 to 7), no hot spot. */
class GatewayShadingTest {
	private static final TrimPalette BLUE = TrimPalette.of(
		0xFFD8E6FF, 0xFFA8C4F2, 0xFF7BA0E0, 0xFF557FC8, 0xFF3A62AA, 0xFF284A8C, 0xFF1B336B, 0xFF10204A);
	private static final LavaShading.Range G = LavaShading.Range.FULL;

	/** 2x2 portal-ish frame pair: luminance 0..3 stretches to v = 0, 1/3, 2/3, 1. */
	private static LavaAnimation portal() {
		int[][] colors = {{0xFF200040, 0xFF400080, 0xFF6000C0, 0xFF8000FF}, {0xFF200040, 0xFF400080, 0xFF6000C0, 0xFF8000FF}};
		return new LavaAnimation(2, 2, new float[][] {{0, 1, 2, 3}, {0, 1, 2, 3}}, colors, new int[] {0, 1}, new int[] {4, 4});
	}

	@Test
	void everyTrimTexelIsPortalAndTheBaseShadesAreIgnored() {
		LavaAnimation a = portal();
		// Two bases with different RGB but the same alpha give identical output.
		int[] light = {0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF};
		int[] dark = {0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000};
		int[] out = LavaShading.recolor(light, 2, 2, BLUE, G, a, 0);
		assertArrayEquals(out, LavaShading.recolor(dark, 2, 2, BLUE, G, a, 0));
		for (int i = 0; i < 4; i++) {
			assertEquals(LavaShading.shade(BLUE, a.value(0, i % 2, i / 2), G) & 0xFFFFFF, out[i] & 0xFFFFFF);
			assertEquals(0xFF, out[i] >>> 24);
		}
	}

	@Test
	void brightestPortalIsPaletteIndexZeroAndNothingGlowsHot() {
		assertEquals(BLUE.color(0), LavaShading.shade(BLUE, 1f, G));
		assertEquals(BLUE.color(7), LavaShading.shade(BLUE, 0f, G), "the darkest swirl is the darkest shade (user, 2026-11-13)");
		double last = 2;
		for (double v = 1; v >= 0; v -= 0.05) {
			double l = LavaShading.lab(LavaShading.shade(BLUE, (float) v, G))[0];
			assertTrue(l <= last + 1e-9, "darker portal never lighter at v=" + v);
			last = l;
		}
	}

	@Test
	void transparentPixelsAndAlphaAreKept() {
		LavaAnimation a = portal();
		int[] base = {0, 0x80FFFFFF, 0, 0xFF123456};
		int[] out = LavaShading.recolor(base, 2, 2, BLUE, G, a, 1);
		assertEquals(0, out[0]);
		assertEquals(0x80, out[1] >>> 24);
		assertEquals(0xFF, out[3] >>> 24);
	}

	@Test
	void framesCrossFadeInQuarterSubStepsLikeTheWorkbenchPortalAt() {
		// portalAt (smooth on): fr = floor((ft - f0) * 4) / 4, v = src[f] * (1 - fr) + src[f + 1] * fr, 1 tick per frame.
		LavaAnimation a = new LavaAnimation(2, 2, new float[][] {{0, 1, 2, 3}, {3, 2, 1, 0}}, null, new int[] {0, 1}, new int[] {1, 1});
		for (double t : new double[] {0, 0.3, 0.5, 0.99, 1.25, 1.8}) {
			int f0 = (int) Math.floor(t);
			double fr = Math.floor((t - f0) * 4) / 4;
			float[][] src = {{0, 1 / 3f, 2 / 3f, 1}, {1, 2 / 3f, 1 / 3f, 0}};
			int f = f0 % 2;
			int g = (f + 1) % 2;
			for (int i = 0; i < 4; i++) {
				assertEquals(src[f][i] * (1 - fr) + src[g][i] * fr, a.value(a.frameAt(t, 1), i % 2, i / 2), 1e-6, "t=" + t + " texel " + i);
			}
		}
	}

	@Test
	void gatewayEffectGlowsAtBlockLightEleven() {
		StyleEffect.AnimatedTexture gateway = new StyleEffect.AnimatedTexture(Identifier.withDefaultNamespace("block/nether_portal"), 1f, 11);
		assertTrue(gateway.supportsSpecial());
		StyleRenderer.Look look = StyleRenderer.designedLook(gateway);
		assertTrue(look.animated());
		assertEquals(11, look.lightEmission());
		// Armor: block light is a floor at 11, sky light is not touched, in dark and lit areas alike.
		int dark = LightCoordsUtil.pack(0, 3);
		assertEquals(LightCoordsUtil.pack(11, 3), look.light(dark));
		int lit = LightCoordsUtil.pack(13, 14);
		assertEquals(lit, look.light(lit));
		assertEquals(LightCoordsUtil.pack(11, 15), look.light(LightCoordsUtil.pack(5, 15)));
		// Magmatic stays full-bright.
		assertEquals(LightCoordsUtil.FULL_BRIGHT, StyleRenderer.look(new StyleEffect.Magmatic()).light(dark));
	}

	@Test
	void glowRaisesGatewayFromBlockLight11To15() {
		StyleEffect.AnimatedTexture gateway = new StyleEffect.AnimatedTexture(Identifier.withDefaultNamespace("block/nether_portal"), 1f, 11);
		StyleRenderer.Look glowing = StyleRenderer.designedLook(gateway).glowing();
		assertTrue(glowing.animated()); // still animated
		assertEquals(15, glowing.lightEmission());
		int dark = LightCoordsUtil.pack(0, 3);
		assertEquals(LightCoordsUtil.FULL_BRIGHT, glowing.light(dark));
		assertEquals(15, LightCoordsUtil.block(glowing.light(dark)));
		assertEquals(LightCoordsUtil.FULL_BRIGHT, glowing.light(LightCoordsUtil.pack(11, 3)));
	}
}
