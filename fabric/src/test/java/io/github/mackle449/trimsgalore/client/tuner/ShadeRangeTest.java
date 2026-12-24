package io.github.mackle449.trimsgalore.client.tuner;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.client.render.StyleSettings;
import io.github.mackle449.trimsgalore.client.render.lava.LavaShading;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParamSpec;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** One "shade range" picker for Magmatic, Gateway and Voided (user, 2026-11-26): any 0..7 pair, in either order. */
class ShadeRangeTest {
	private static Map<String, StyleParamSpec> shipped(String style) throws IOException {
		try (InputStream in = ShadeRangeTest.class.getResourceAsStream("/data/trimsgalore/trimsgalore/trim_style/" + style + ".json")) {
			return StyleParamSpec.MAP.parse(JsonOps.INSTANCE, JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject().get("params"))
				.getOrThrow();
		}
	}

	@Test
	void eachStyleHasOneShadeRangePicker() throws IOException {
		Map<String, StyleEffect> styles = Map.of(
			"magmatic", new StyleEffect.Magmatic(),
			"gateway", new StyleEffect.AnimatedTexture(Identifier.withDefaultNamespace("block/nether_portal"), 1f, 11),
			"voided", new StyleEffect.EndPortal());
		for (Map.Entry<String, StyleEffect> style : styles.entrySet()) {
			List<TunerControls.Ctl> rows = TunerControls.of(style.getValue(), shipped(style.getKey()));
			List<TunerControls.ShadePair> pairs = rows.stream().filter(TunerControls.ShadePair.class::isInstance)
				.map(TunerControls.ShadePair.class::cast).toList();
			assertEquals(1, pairs.size(), style.getKey());
			assertEquals("shade_range", pairs.getFirst().label(), style.getKey());
			// no second control edits either shade
			for (String param : pairs.getFirst().params()) {
				assertEquals(1, rows.stream().filter(r -> r.params().contains(param)).count(), style.getKey() + " " + param);
			}
		}
	}

	@Test
	void invertedMagmaticPairSurvivesCodecAndPresets() throws IOException {
		Map<String, StyleParamSpec> specs = shipped("magmatic");
		for (int[] pair : new int[][] {{7, 1}, {7, 0}, {6, 7}, {1, 0}}) {
			StyleEffect.Magmatic inverted = new StyleEffect.Magmatic(StyleEffect.Magmatic.Source.FLOW, 1f, pair[0], pair[1]);
			JsonElement json = StyleEffect.Magmatic.CODEC.codec().encodeStart(JsonOps.INSTANCE, inverted).getOrThrow();
			assertEquals(inverted, StyleEffect.Magmatic.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow());

			Map<String, Value> params = TunerPresets.params(inverted, specs);
			assertEquals(new Value.Num(pair[0]), params.get("lightest_shade"));
			assertEquals(new Value.Num(pair[1]), params.get("darkest_shade"));
			StyleEffect.Magmatic applied = (StyleEffect.Magmatic) StyleSettings.apply(new StyleEffect.Magmatic(),
				StyleParams.sanitize(Optional.of(new StyleParams(params)), specs));
			assertEquals(inverted, applied);
			assertEquals(new LavaShading.Range(pair[0], pair[1]), LavaShading.Range.of(applied));
		}
	}
}
