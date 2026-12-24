package io.github.mackle449.trimsgalore.client.tuner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.client.render.StyleSettings;
import io.github.mackle449.trimsgalore.trim.StyleEffect;
import io.github.mackle449.trimsgalore.trim.StyleParamSpec;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * A special dust loaded into the tuner: its preview draws the design's own colors (never palette None), so everything
 * that makes the special look must arrive as params.
 */
class TunerPresetsTest {
	private static Map<String, StyleParamSpec> voidedSpecs() throws IOException {
		try (InputStream in = TunerPresetsTest.class.getResourceAsStream("/data/trimsgalore/trimsgalore/trim_style/voided.json")) {
			return StyleParamSpec.MAP.parse(JsonOps.INSTANCE, JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject().get("params"))
				.getOrThrow();
		}
	}

	/** What the preview draws: the style's effect with the loaded params, no special preset. */
	private static StyleEffect.EndPortal preview(StyleParams shown, Map<String, StyleParamSpec> specs) {
		return (StyleEffect.EndPortal) StyleSettings.apply(new StyleEffect.EndPortal(), StyleParams.sanitize(Optional.of(shown), specs));
	}

	@Test
	void loadedSpecialVoidedPreviewsAsTheSpecialLook() throws IOException {
		Map<String, StyleParamSpec> specs = voidedSpecs();
		StyleParams shown = TunerPresets.special(new StyleEffect.EndPortal(), specs, Optional.empty());
		assertEquals(new Value.Text("end_sky"), shown.values().get("background"));
		assertEquals(SpecialPresets.presetSettings(new StyleEffect.EndPortal()), preview(shown, specs));
		assertTrue(TunerControls.of(new StyleEffect.EndPortal(), specs).stream()
			.anyMatch(c -> c instanceof TunerControls.Cycle cycle && cycle.param().equals("background") && cycle.choices().size() == 2));
	}

	@Test
	void aModifiedSpecialDustKeepsThePresetWhereItSaysNothing() throws IOException {
		Map<String, StyleParamSpec> specs = voidedSpecs();
		// Saved before the background param existed: still the end sky, with its own brightness.
		StyleEffect.EndPortal old = preview(TunerPresets.special(new StyleEffect.EndPortal(), specs,
			Optional.of(new StyleParams(Map.of("brightness", new Value.Num(4))))), specs);
		assertEquals(4f, old.brightness());
		assertEquals(StyleEffect.EndPortal.Background.END_SKY, old.background());
		// Its own choice of background wins.
		StyleEffect.EndPortal gray = preview(TunerPresets.special(new StyleEffect.EndPortal(), specs,
			Optional.of(new StyleParams(Map.of("background", new Value.Text("sky"))))), specs);
		assertEquals(StyleEffect.EndPortal.Background.SKY, gray.background());
		assertEquals(SpecialPresets.VOIDED_BRIGHTNESS, gray.brightness());
	}
}
