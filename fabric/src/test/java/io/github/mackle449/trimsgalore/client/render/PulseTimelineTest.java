package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleEffect.Pulsing;
import io.github.mackle449.trimsgalore.trim.StyleEffect.Pulsing.Interp;
import io.github.mackle449.trimsgalore.trim.StyleEffect.Pulsing.Point;
import io.github.mackle449.trimsgalore.trim.StyleEffect.Pulsing.Stop;
import io.github.mackle449.trimsgalore.trim.StyleParamSpec;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * The Pulsing color-stop timeline (Dust Tuner step 3): the effect's codec (old JSON still decodes, the new fields
 * round-trip), the per-trim pairs params, and {@link RainbowPulse#timeline} against the workbench's {@code advPal}
 * (v189, {@code src/test/resources/pulse/workbench_timeline.json} from {@code tools/pulse-fixtures.mjs}).
 */
class PulseTimelineTest {
	private static StyleEffect decode(String json) {
		return StyleEffect.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
	}

	@Test
	void oldPulsingJsonDecodesAndTheTimelineRoundTrips() {
		assertEquals(new Pulsing(100, 3.5f), decode("{\"type\":\"trimsgalore:pulsing\",\"period_ticks\":100,\"depth\":3.5}"));
		assertEquals(new Pulsing(40, 7f), decode("{\"type\":\"trimsgalore:pulsing\"}"));
		Pulsing fade = (Pulsing) decode("{\"type\":\"trimsgalore:pulsing\",\"mode\":\"fade\",\"color_fade\":\"linear\","
			+ "\"stops\":[[0.45,3],[0.1,0]],\"curve\":[[0,0],[0.5,-1]],\"past_darkest\":\"loop\",\"smooth\":false}");
		assertTrue(fade.fade() && fade.loop() && !fade.smooth() && fade.fadesColors());
		assertEquals(List.of(new Stop(0.1, 0), new Stop(0.45, 3)), fade.stops(), "stops sorted by u");
		assertEquals(List.of(new Point(0, 0), new Point(0.5, -1)), fade.curve());
		assertEquals(Interp.LINEAR, fade.colorFade());
		JsonElement encoded = StyleEffect.CODEC.encodeStart(JsonOps.INSTANCE, fade).getOrThrow();
		assertEquals(fade, StyleEffect.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
		// out-of-range values clamp, as params do
		Pulsing wild = (Pulsing) decode("{\"type\":\"trimsgalore:pulsing\",\"mode\":\"fade\",\"stops\":[[1.5,9]],\"curve\":[[-1,2]]}");
		assertEquals(List.of(new Stop(Pulsing.MAX_U, 7)), wild.stops());
		assertEquals(List.of(new Point(0, 0)), wild.curve());
	}

	@Test
	void stopsAndCurveAreTrimParamsThatSanitizeAndApply() {
		// camelCase names are read leniently; out-of-range stops clamp
		Map<String, StyleParamSpec> specs = Map.of(
			"mode", StyleParamSpec.choice(List.of("slide", "fade"), "slide"),
			"stops", StyleParamSpec.pairs(StyleParamSpec.Type.STOPS, 16),
			"curve", StyleParamSpec.pairs(StyleParamSpec.Type.CURVE, 16),
			"color_fade", StyleParamSpec.choice(List.of("step", "linear", "smooth"), "step"));
		StyleParams good = StyleParams.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
			"{\"mode\":\"fade\",\"stops\":[[0.8,2],[0.2,11]],\"colorFade\":\"smooth\",\"curve\":[[0.3,-0.4]]}")).getOrThrow();
		StyleParams clean = StyleParams.sanitize(Optional.of(good), specs).orElseThrow();
		assertEquals(List.of(new StyleParams.Value.Pair(0.2, 7), new StyleParams.Value.Pair(0.8, 2)), clean.pairs("stops").orElseThrow());
		Pulsing applied = (Pulsing) StyleSettings.apply(new Pulsing(40, 7f), Optional.of(clean));
		assertEquals(List.of(new Stop(0.2, 7), new Stop(0.8, 2)), applied.stops());
		assertEquals(List.of(new Point(0.3, -0.4)), applied.curve());
		assertEquals(Interp.SMOOTH, applied.colorFade());
		assertTrue(applied.fadesColors());
	}

	@Test
	void timelineMatchesTheWorkbench() throws IOException {
		RainbowPulse pulse = new RainbowPulse(SpecialPresets.MATERIALS, SpecialPresetsTest.vanillaMaterials());
		JsonObject fixtures;
		try (InputStream in = PulseTimelineTest.class.getResourceAsStream("/pulse/workbench_timeline.json")) {
			fixtures = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		check(pulse, fixtures, "gold_three_stops_linear", palette("gold"),
			new Pulsing(40, 7f, false, true, true, List.of(new Stop(0.1, 0), new Stop(0.45, 3), new Stop(0.8, 6)), List.of(), Interp.LINEAR));
		check(pulse, fixtures, "amethyst_one_stop_loop", palette("amethyst"),
			new Pulsing(60, 7f, true, false, true, List.of(new Stop(0.2, 2)),
				List.of(new Point(0, 0), new Point(0.3, -0.4), new Point(0.7, -1)), Interp.SMOOTH));
		check(pulse, fixtures, "custom_gray_and_blue_step",
			TrimPalette.of(0xFF808080, 0xFF2850C8, 0xFFC8283C, 0xFF141414, 0xFFF0F0F0, 0xFF5AA03C, 0xFF0A0A3C, 0xFFFAC81E),
			new Pulsing(100, 7f, false, true, true, List.of(new Stop(0.05, 0), new Stop(0.4, 1), new Stop(0.6, 3), new Stop(0.9, 4)),
				List.of(), Interp.STEP));
		check(pulse, fixtures, "slide_own_curve", palette("redstone"),
			new Pulsing(80, 7f, false, true, false, List.of(), List.of(new Point(0.1, -0.2), new Point(0.6, -0.9)), Interp.STEP));
	}

	static void checkFixture(RainbowPulse pulse, String name, TrimPalette palette, Pulsing effect) throws IOException {
		try (InputStream in = PulseTimelineTest.class.getResourceAsStream("/pulse/workbench_timeline.json")) {
			check(pulse, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject(), name, palette, effect);
		}
	}

	private static void check(RainbowPulse pulse, JsonObject fixtures, String name, TrimPalette palette, Pulsing effect) {
		for (JsonElement sample : fixtures.getAsJsonArray(name)) {
			double t = sample.getAsJsonObject().get("t").getAsDouble();
			JsonArray expected = sample.getAsJsonObject().getAsJsonArray("palette");
			TrimPalette actual = pulse.timeline(palette, t, effect);
			for (int k = 0; k < 8; k++) {
				int argb = actual.color(k);
				int[] rgb = {(argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF};
				for (int c = 0; c < 3; c++) {
					assertEquals(expected.get(k).getAsJsonArray().get(c).getAsInt(), rgb[c], 1,
						name + " t=" + t + " shade " + k + " channel " + c);
				}
			}
		}
	}

	private static TrimPalette palette(String material) throws IOException {
		try (InputStream in = PulseTimelineTest.class.getResourceAsStream("/assets/minecraft/textures/palettes/trim/" + material + ".png")) {
			BufferedImage image = ImageIO.read(in);
			int[] colors = new int[8];
			for (int i = 0; i < 8; i++) {
				colors[i] = image.getRGB(i, 0) | 0xFF000000;
			}
			return TrimPalette.of(colors);
		}
	}
}
