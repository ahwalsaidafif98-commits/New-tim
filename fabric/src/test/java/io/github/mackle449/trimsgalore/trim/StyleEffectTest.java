package io.github.mackle449.trimsgalore.trim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class StyleEffectTest {
	private static com.mojang.serialization.DataResult<StyleEffect> parse(String json) {
		return StyleEffect.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
	}

	private static StyleEffect ok(String json) {
		return parse(json).getOrThrow();
	}

	@Test
	void defaultsApplyWhenFieldsAreOmitted() {
		assertEquals(new StyleEffect.Pulsing(40, 7f), ok("{\"type\":\"trimsgalore:pulsing\"}"));
		assertEquals(new StyleEffect.Twinkling(32f / 3f, 8), ok("{\"type\":\"trimsgalore:twinkling\"}"));
		assertEquals(new StyleEffect.Twinkling(), ok("{\"type\":\"trimsgalore:twinkling\"}"));
		assertEquals(new StyleEffect.Magmatic(StyleEffect.Magmatic.Source.FLOW, 1f), ok("{\"type\":\"trimsgalore:magmatic\"}"));
	}

	@Test
	void animatedTextureTakesSourceSpeedAndLight() {
		Identifier portal = Identifier.withDefaultNamespace("block/nether_portal");
		assertEquals(new StyleEffect.AnimatedTexture(portal, 1f, 15),
			ok("{\"type\":\"trimsgalore:animated_texture\",\"source\":\"minecraft:block/nether_portal\"}"));
		assertEquals(new StyleEffect.AnimatedTexture(portal, 2f, 11),
			ok("{\"type\":\"trimsgalore:animated_texture\",\"source\":\"minecraft:block/nether_portal\",\"speed\":2,\"light\":11}"));
		assertThrows(IllegalArgumentException.class, () -> new StyleEffect.AnimatedTexture(portal, 1f, 16));
	}

	@Test
	void endPortalTakesBrightnessDefaulting2UpTo8() {
		assertEquals(new StyleEffect.EndPortal(2f), ok("{\"type\":\"trimsgalore:end_portal\"}"));
		assertEquals(new StyleEffect.EndPortal(0.5f), ok("{\"type\":\"trimsgalore:end_portal\",\"brightness\":0.5}"));
		assertEquals(new StyleEffect.EndPortal(8f), ok("{\"type\":\"trimsgalore:end_portal\",\"brightness\":8}"));
		assertTrue(parse("{\"type\":\"trimsgalore:end_portal\",\"brightness\":8.5}").error().isPresent());
		assertEquals(StyleEffect.EndPortal.Background.SKY, ((StyleEffect.EndPortal) ok("{\"type\":\"trimsgalore:end_portal\"}")).background());
		assertEquals(new StyleEffect.EndPortal(2f, 0, 7, StyleEffect.EndPortal.Background.END_SKY),
			ok("{\"type\":\"trimsgalore:end_portal\",\"background\":\"end_sky\"}"));
		assertTrue(parse("{\"type\":\"trimsgalore:end_portal\",\"background\":\"shade\"}").error().isPresent());
		assertTrue(new StyleEffect.EndPortal().supportsSpecial());
	}

	@Test
	void slimeTakesOptionalShapeAndTrimBrightness() {
		assertEquals(new StyleEffect.Slime(), ok("{\"type\":\"trimsgalore:slime\"}"));
		assertEquals(new StyleEffect.Slime(60, 24f, 0.3f, StyleEffect.Slime.Shape.TRI, 0f), ok("{\"type\":\"trimsgalore:slime\"}"));
		assertEquals(new StyleEffect.Slime(60, 24f, 0f, StyleEffect.Slime.Shape.SAW, 1f),
			ok("{\"type\":\"trimsgalore:slime\",\"mix\":0,\"shape\":\"saw\",\"trim_brightness\":1}"));
		assertEquals(StyleEffect.Slime.Shape.SINE, ((StyleEffect.Slime) ok("{\"type\":\"trimsgalore:slime\",\"shape\":\"sine\"}")).shape());
		assertTrue(parse("{\"type\":\"trimsgalore:slime\",\"shape\":\"drip\"}").error().isPresent());
		assertTrue(parse("{\"type\":\"trimsgalore:slime\",\"trim_brightness\":1.5}").error().isPresent());
	}

	@Test
	void explicitValuesOverrideDefaults() {
		assertEquals(new StyleEffect.Pulsing(100, 3.5f), ok("{\"type\":\"trimsgalore:pulsing\",\"period_ticks\":100,\"depth\":3.5}"));
		assertEquals(new StyleEffect.Twinkling(5f, 3),
			ok("{\"type\":\"trimsgalore:twinkling\",\"sparkles_per_tick\":5,\"sparkle_ticks\":3}"));
		assertEquals(new StyleEffect.Twinkling(5f, 8), ok("{\"type\":\"trimsgalore:twinkling\",\"sparkles_per_tick\":5}"));
		assertEquals(new StyleEffect.Magmatic(StyleEffect.Magmatic.Source.STILL, 2.5f),
			ok("{\"type\":\"trimsgalore:magmatic\",\"source\":\"still\",\"speed\":2.5}"));
		assertEquals(new StyleEffect.Magmatic(StyleEffect.Magmatic.Source.STILL, 1f), ok("{\"type\":\"trimsgalore:magmatic\",\"source\":\"still\"}"));
		assertEquals(new StyleEffect.Magmatic(StyleEffect.Magmatic.Source.FLOW, 0.5f), ok("{\"type\":\"trimsgalore:magmatic\",\"speed\":0.5}"));
		// Only some fields given: the rest default.
		assertEquals(new StyleEffect.Pulsing(40, 2f), ok("{\"type\":\"trimsgalore:pulsing\",\"depth\":2}"));
	}

	@Test
	void dispatchRejectsMissingOrUnknownType() {
		assertTrue(parse("{}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:sparkly\"}").isError());
		assertTrue(parse("{\"type\":\"minecraft:pulsing\"}").isError());
		assertTrue(parse("{\"type\":5}").isError());
	}

	@Test
	void pulsingRangesAreValidated() {
		assertTrue(parse("{\"type\":\"trimsgalore:pulsing\",\"period_ticks\":0}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:pulsing\",\"period_ticks\":-5}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:pulsing\",\"depth\":0}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:pulsing\",\"depth\":7.01}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:pulsing\",\"depth\":0.01}").isSuccess());
		assertTrue(parse("{\"type\":\"trimsgalore:pulsing\",\"depth\":7}").isSuccess());
		// The old glow-pulse fields are gone: ignored like any unknown field.
		assertEquals(new StyleEffect.Pulsing(40, 7f), ok("{\"type\":\"trimsgalore:pulsing\",\"peak_glow\":0.5,\"gui_min_brightness\":0}"));
		assertTrue(parse("{\"type\":\"trimsgalore:pulsing\",\"min_brightness\":0.5}").isSuccess()); // unknown field ignored
	}

	@Test
	void twinklingParamsAreValidated() {
		assertEquals(new StyleEffect.Twinkling(), ok("{\"type\":\"trimsgalore:twinkling\"}"));
		assertTrue(parse("{\"type\":\"trimsgalore:twinkling\",\"sparkles_per_tick\":0}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:twinkling\",\"sparkles_per_tick\":-0.1}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:twinkling\",\"sparkles_per_tick\":257}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:twinkling\",\"sparkles_per_tick\":256}").isSuccess());
		assertTrue(parse("{\"type\":\"trimsgalore:twinkling\",\"sparkle_ticks\":0}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:twinkling\",\"sparkle_ticks\":201}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:twinkling\",\"sparkle_ticks\":\"x\"}").isError());
		// The old loop field is gone: ignored like any unknown field.
		assertEquals(new StyleEffect.Twinkling(), ok("{\"type\":\"trimsgalore:twinkling\",\"animation\":\"mypack:overlay/stars\"}"));
	}

	@Test
	void magmaticFieldsAreValidated() {
		assertTrue(parse("{\"type\":\"trimsgalore:magmatic\",\"speed\":0}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:magmatic\",\"speed\":-1}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:magmatic\",\"speed\":17}").isError());
		assertTrue(parse("{\"type\":\"trimsgalore:magmatic\",\"speed\":16}").isSuccess());
		assertTrue(parse("{\"type\":\"trimsgalore:magmatic\",\"source\":\"lava\"}").isError());
		// The old band parameters are gone: unknown fields are ignored like any other.
		assertEquals(new StyleEffect.Magmatic(), ok("{\"type\":\"trimsgalore:magmatic\",\"period_ticks\":80,\"width\":0.25}"));
	}

	@Test
	void constructorsRejectBadValuesToo() {
		assertThrows(IllegalArgumentException.class, () -> new StyleEffect.Pulsing(0, 3f));
		assertThrows(IllegalArgumentException.class, () -> new StyleEffect.Pulsing(10, Float.NaN));
		assertThrows(IllegalArgumentException.class, () -> new StyleEffect.Pulsing(10, 0f));
		assertThrows(IllegalArgumentException.class, () -> new StyleEffect.Pulsing(10, 7.01f));
		assertThrows(IllegalArgumentException.class, () -> new StyleEffect.Twinkling(0f, 8));
		assertThrows(IllegalArgumentException.class, () -> new StyleEffect.Magmatic(StyleEffect.Magmatic.Source.FLOW, 0f));
	}

	@Test
	void glowingIsNoLongerAnEffectType() {
		assertTrue(parse("{\"type\":\"trimsgalore:glowing\"}").error().isPresent());
	}

	@Test
	void roundTripKeepsTypeAndValues() {
		for (StyleEffect effect : new StyleEffect[] {
			new StyleEffect.Pulsing(12, 2.5f),
			new StyleEffect.Twinkling(5f, 3), new StyleEffect.Magmatic(StyleEffect.Magmatic.Source.STILL, 0.75f)}) {
			JsonElement json = StyleEffect.CODEC.encodeStart(JsonOps.INSTANCE, effect).getOrThrow();
			assertEquals("trimsgalore:" + effect.kind().id().getPath(), json.getAsJsonObject().get("type").getAsString());
			assertEquals(effect, StyleEffect.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		}
	}
}
