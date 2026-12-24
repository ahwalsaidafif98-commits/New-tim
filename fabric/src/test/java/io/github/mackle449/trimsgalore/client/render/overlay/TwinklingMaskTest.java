package io.github.mackle449.trimsgalore.client.render.overlay;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mackle449.trimsgalore.trim.StyleEffect;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class TwinklingMaskTest {
	private static final TwinklingMask DEFAULT = new TwinklingMask();

	@Test
	void defaultsAreTheStandardStyle() {
		assertEquals(StyleEffect.Twinkling.DEFAULT_SPARKLES_PER_TICK, (float) TwinklingParams.DEFAULT.sparklesPerTick());
		assertEquals(StyleEffect.Twinkling.DEFAULT_SPARKLE_TICKS, TwinklingParams.DEFAULT.sparkleTicks());
		assertEquals(1.0, TwinklingParams.DEFAULT.peak());
		assertEquals(DEFAULT, TwinklingMask.of(StyleEffect.Twinkling.DEFAULT_SPARKLES_PER_TICK, 8));
		assertThrows(IllegalArgumentException.class, () -> TwinklingMask.of(0, 8));
		assertThrows(IllegalArgumentException.class, () -> TwinklingMask.of(10, 0));
		assertThrows(IllegalArgumentException.class, () -> new TwinklingParams(10, 8, 1.5));
	}

	/**
	 * Pinned values for checking the workbench's JS port (default params, HALO_SCALE 1.0: R = Math.fround(32 / 3), D = 8, P = 1; tile
	 * 64; t in ticks). Computed by an independent Python port of the same algorithm.
	 */
	@Test
	void pinnedAlphaValues() {
		double[][] pins = {
			// x, y, t, alpha
			{0, 0, 0.0, 0.01501062636875628},
			{5, 7, 3.5, 0.33874372030245287},
			{31, 40, 10.0, 0.3414762856397443},
			{63, 63, 123.5, 0.08410394734059005},
			{17, 2, 1000.0, 0.08840664630927977},
			{40, 20, 77.5, 0.8282043328712614},
			{28, 0, 2.5, 0.8582002467590603},
		};
		for (double[] pin : pins) {
			assertEquals(pin[3], DEFAULT.alpha((int) pin[0], (int) pin[1], pin[2]), 1e-9, Arrays.toString(pin));
		}
		assertEquals(0.8282043328712614, DEFAULT.source(40, 20, 77.5), 1e-9);
	}

	@Test
	void sameInputsGiveTheSameOutputAndFillTilesOnlyTrimPixels() {
		long step = 12_345;
		assertArrayEquals(DEFAULT.tile(step), new TwinklingMask().tile(step));
		int w = 130;
		int h = 70;
		int[] trim = new int[w * h];
		for (int i = 0; i < trim.length; i++) {
			trim[i] = i % 3 == 0 ? 0 : 255;
		}
		int[] out = new int[w * h];
		DEFAULT.fill(step, w, h, trim, out);
		int[] tile = DEFAULT.tile(step);
		boolean any = false;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int p = y * w + x;
				assertEquals(trim[p] == 0 ? 0 : tile[(y % TwinklingMask.TILE) * TwinklingMask.TILE + x % TwinklingMask.TILE], out[p]);
				any |= out[p] > 0;
			}
		}
		assertTrue(any, "something sparkles");
		// the tile's alpha is the exact algorithm at the step's time (half ticks)
		assertEquals(Math.round(DEFAULT.alpha(3, 4, step / 2.0) * 255), tile[4 * TwinklingMask.TILE + 3]);
	}

	@Test
	void litShareIsAboutSparkleTicksOverCycleTicks() {
		for (double rate : new double[] {3, 32f / 3f, 20}) {
			TwinklingMask mask = TwinklingMask.of(rate, 8);
			double expected = 8 / mask.cycleTicks();
			long lit = 0;
			long total = 0;
			for (int x = 0; x < 64; x += 3) {
				for (int y = 0; y < 64; y += 5) {
					for (double t = 0; t < 2000; t += 0.5) {
						total++;
						if (mask.source(x, y, t) > 0) {
							lit++;
						}
					}
				}
			}
			assertEquals(expected, lit / (double) total, 0.02, "rate " + rate);
		}
	}

	@Test
	void aPixelsSparklesNeverRepeatWithAPeriodUpToTenCycles() {
		List<Double> offsets = new ArrayList<>(); // where in its cycle each sparkle starts
		for (int n = -50; n < 300; n++) {
			offsets.add(TwinklingMask.hash(11, 29, n, 2));
		}
		for (int period = 1; period <= 10; period++) {
			boolean repeats = true;
			for (int i = 0; i + period < offsets.size() && repeats; i++) {
				repeats = offsets.get(i).equals(offsets.get(i + period));
			}
			assertFalse(repeats, "repeats with period " + period);
		}
	}

	@Test
	void sparklesStartAndEndDark() {
		double d = DEFAULT.params().sparkleTicks();
		for (int n = 0; n < 20; n++) {
			double start = DEFAULT.sparkleStart(9, 13, n);
			assertEquals(0, DEFAULT.source(9, 13, start), 1e-9, "start");
			assertTrue(DEFAULT.source(9, 13, start + 1) > 0, "rises");
			assertTrue(DEFAULT.source(9, 13, start + d / 2) > 0.99, "peaks at the middle");
			assertEquals(0, DEFAULT.source(9, 13, start + d), 1e-9, "end");
		}
	}

	@Test
	void alwaysLitWhenTheSparkleOutlastsTheCycle() {
		TwinklingMask dense = TwinklingMask.of(256, 8); // cycle 1 tick < 8
		assertEquals(1.0, dense.source(3, 3, 17.5));
		assertEquals(1.0, dense.alpha(3, 3, 17.5), 1e-12);
	}

	@Test
	void frameAtMovesInHalfTickSteps() {
		assertEquals(0, DEFAULT.frameAt(0));
		assertEquals(0, DEFAULT.frameAt(0.49));
		assertEquals(1, DEFAULT.frameAt(0.5));
		assertEquals(20, DEFAULT.frameAt(10.0));
		assertEquals(-1, DEFAULT.frameAt(-0.1));
		assertEquals(0, DEFAULT.frameAt(Double.NaN));
		assertTrue(DEFAULT.frameAt(1e12) > DEFAULT.frameAt(1e12 - 1)); // keeps growing, no wrap
	}
}
