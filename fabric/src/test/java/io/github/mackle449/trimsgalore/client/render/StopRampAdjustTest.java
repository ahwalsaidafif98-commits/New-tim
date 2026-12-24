package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleEffect.Pulsing;
import io.github.mackle449.trimsgalore.trim.StyleEffect.Pulsing.Stop;
import io.github.mackle449.trimsgalore.trim.StyleParamSpec;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Per-stop contrast / brightness ({@link RainbowPulse#rampAdj}, the workbench's {@code rampAdj}): expected ramps were
 * computed independently from {@code L' = mean + (L - mean) * 1.05^con + 0.03 * bri} in OKLab (a, b unchanged),
 * and old stops without the two fields decode to 0 / 0.
 */
class StopRampAdjustTest {
	private static final int[] RAMP = {0xF4E8A0, 0xE0C050, 0xC89828, 0xA07020, 0x805030, 0x604030, 0x403028, 0x201818};

	/** +-1 per channel: the formula's float rounding. */
	private static void assertRamp(int[] expected, int[] actual) {
		for (int i = 0; i < expected.length; i++) {
			for (int shift = 0; shift <= 16; shift += 8) {
				int e = (expected[i] >> shift) & 0xFF;
				int a = (actual[i] >> shift) & 0xFF;
				assertEquals(e, a, 1, "shade " + i + " channel " + shift);
			}
		}
	}

	@Test
	void rampAdjMatchesTheFormula() {
		assertRamp(new int[] {0xFFFFB9, 0xF3D364, 0xCF9F31, 0x996A17, 0x6F4020, 0x492B1B, 0x24160E, 0x030101}, RainbowPulse.rampAdj(RAMP, 6, -1));
		assertRamp(new int[] {0xDED38B, 0xD1B13F, 0xBF901A, 0x9F6F1E, 0x845434, 0x684737, 0x4B3B32, 0x2F2626}, RainbowPulse.rampAdj(RAMP, -4, 0));
	}

	@Test
	void zeroZeroIsTheIdentity() {
		assertSame(RAMP, RainbowPulse.rampAdj(RAMP, 0, 0));
	}

	@Test
	void oldStopsDecodeToZeroAndAdjustedStopsRoundTrip() {
		Pulsing old = (Pulsing) StyleEffect.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
			"{\"type\":\"trimsgalore:pulsing\",\"mode\":\"fade\",\"stops\":[[0.1,2],[0.5,5]]}")).getOrThrow();
		assertEquals(List.of(new Stop(0.1, 2, 0, 0), new Stop(0.5, 5, 0, 0)), old.stops());
		Pulsing adjusted = new Pulsing(40, 7f, false, true, true, List.of(new Stop(0.1, 2, 6, -1), new Stop(0.5, 5, 0, 0)), List.of(), Pulsing.Interp.STEP);
		assertEquals(adjusted, StyleEffect.CODEC.parse(JsonOps.INSTANCE, StyleEffect.CODEC.encodeStart(JsonOps.INSTANCE, adjusted).getOrThrow()).getOrThrow());
		assertEquals(new Stop(0.2, 1, 20, -20), new Stop(0.2, 1, 99, -99));
	}

	@Test
	void stopParamsKeepAndClampTheAdjustment() {
		StyleParamSpec spec = StyleParamSpec.pairs(StyleParamSpec.Type.STOPS, 16);
		StyleParams.Value.Pairs clean = spec.clampPairs(new StyleParams.Value.Pairs(List.of(
			new StyleParams.Value.Pair(0.3, 2), new StyleParams.Value.Pair(0.6, 4, 6.4, -50))));
		assertEquals(new StyleParams.Value.Pair(0.3, 2, 0, 0), clean.pairs().get(0));
		assertEquals(new StyleParams.Value.Pair(0.6, 4, 6, -20), clean.pairs().get(1));
		StyleParams.Value.Pairs curve = StyleParamSpec.pairs(StyleParamSpec.Type.CURVE, 16)
			.clampPairs(new StyleParams.Value.Pairs(List.of(new StyleParams.Value.Pair(0.3, -0.5, 4, 4))));
		assertEquals(new StyleParams.Value.Pair(0.3, -0.5, 0, 0), curve.pairs().get(0));
		Pulsing applied = (Pulsing) StyleSettings.apply(new Pulsing(40, 7f), Optional.of(new StyleParams(java.util.Map.of(
			"mode", new StyleParams.Value.Text("fade"), "stops", clean))));
		assertEquals(new Stop(0.6, 4, 6, -20), applied.stops().get(1));
		assertArrayEquals(new int[] {6, -20}, new int[] {applied.stops().get(1).con(), applied.stops().get(1).bri()});
	}
}
