package io.github.mackle449.trimsgalore.client.render.echoing;

import static org.junit.jupiter.api.Assertions.*;

import io.github.mackle449.trimsgalore.trim.TrimPalette;
import org.junit.jupiter.api.Test;

/** Echoing base: the texture's 8 colors ranked by luminance become palette shades; special = its own colors. */
class EchoingAnimationTest {
	/** 8 sculk-ish colors, darkest first (so ranking must reorder them). */
	private static final int[] COLORS = {0x051D25, 0x0A2A33, 0x0D3640, 0x11414C, 0x164D59, 0x2A8C8F, 0x5CD6CF, 0xC8FFF6};
	private static final TrimPalette RED = TrimPalette.of(
		0xFFFFA0A0, 0xFFFF7070, 0xFFF04848, 0xFFD83030, 0xFFC02020, 0xFFA01414, 0xFF800C0C, 0xFF600808);

	/** Two 4x2 frames: frame 0 holds the colors in order, frame 1 reversed; 20 ticks each. */
	private static EchoingAnimation sculk() {
		int[] f0 = new int[8];
		int[] f1 = new int[8];
		for (int i = 0; i < 8; i++) {
			f0[i] = 0xFF000000 | COLORS[i];
			f1[i] = 0xFF000000 | COLORS[7 - i];
		}
		return EchoingAnimation.of(4, 2, new int[][] {f0, f1}, new int[] {0, 1}, new int[] {20, 20});
	}

	@Test
	void eightColorsRankLightestFirst() {
		EchoingAnimation a = sculk();
		assertEquals(8, a.colorCount());
		int[] ranked = a.rankedColors();
		for (int i = 0; i < 8; i++) {
			assertEquals(COLORS[7 - i], ranked[i], "rank " + i);
		}
		// Texel i of frame 0 is COLORS[i] = rank 7 - i: index 7 - i exactly.
		for (int i = 0; i < 8; i++) {
			assertEquals(7 - i, a.index(0, i % 4, i / 4), 1e-5, "texel " + i);
		}
	}

	@Test
	void framesBlendByInterpolatingTheIndex() {
		EchoingAnimation a = sculk();
		assertEquals(2 * EchoingAnimation.STEPS, a.frameCount());
		// Twice vanilla: a 20-tick source frame lasts 10 ticks. Tick 0 = frame 0, tick 5 = halfway, tick 10 = frame 1 start.
		assertEquals(0, a.frameAt(0.0));
		assertEquals(EchoingAnimation.STEPS, a.frameAt(10.0));
		assertEquals(0, a.frameAt(20.0), "loop of 2 frames = 20 ticks");
		// One cross-fade step per tick at most.
		assertEquals(1, a.frameAt(1.0));
		// Halfway into frame 0 (tick 5): texel 0 goes from index 7 toward 0 (frame 1 holds the lightest there).
		int half = a.frameAt(5.0);
		assertEquals(EchoingAnimation.STEPS / 2, half);
		assertEquals(3.5, a.index(half, 0, 0), 1e-5);
		// Tiling 1:1.
		assertEquals(a.index(0, 1, 1), a.index(0, 5, 3), 1e-9);
	}

	@Test
	void specialPaletteIsTheTexturesOwnColorsSoIntegerIndicesAreExactPixels() {
		EchoingAnimation a = sculk();
		TrimPalette own = a.palette();
		for (int i = 0; i < 8; i++) {
			assertEquals(0xFF000000 | COLORS[7 - i], own.color(i));
		}
		int[] alpha = {255, 255, 255, 255, 255, 255, 255, 0};
		int[] out = EchoingShading.paintBase(alpha, 4, 2, EchoingShading.shades(own), a, 0);
		for (int i = 0; i < 7; i++) {
			assertEquals(0xFF000000 | COLORS[i], out[i], "special texel " + i + " is the source pixel");
		}
		assertEquals(0, out[7], "non-trim texels stay transparent");
	}

	@Test
	void coloredTrimTakesThePaletteShadeOfTheRankAndIgnoresTheTrimsOwnShades() {
		EchoingAnimation a = sculk();
		int[] alpha = {255, 255, 255, 255, 255, 255, 255, 255};
		int[] out = EchoingShading.paintBase(alpha, 4, 2, EchoingShading.shades(RED), a, 0);
		for (int i = 0; i < 8; i++) {
			assertEquals(RED.color(7 - i), out[i]);
		}
	}

	@Test
	void otherColorCountsSpreadTheRanksOverTheWholePalette() {
		int[][] two = {{0xFF000000, 0xFFFFFFFF}};
		EchoingAnimation a = EchoingAnimation.of(2, 1, two, new int[] {0}, new int[] {1});
		assertEquals(2, a.colorCount());
		assertEquals(7, a.index(0, 0, 0), 1e-5);
		assertEquals(0, a.index(0, 1, 0), 1e-5);
		assertEquals(0xFFFFFFFF, a.palette().color(0));
		assertEquals(0xFF000000, a.palette().color(7));
	}
}
