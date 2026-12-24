package io.github.mackle449.trimsgalore.trim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code style_params}: the ranges a style declares, the optional trim field, and clamping on decode. */
class StyleParamsTest {
	private static final Identifier SLIME_ID = TrimsGalore.id("slime");
	private static final List<String> STYLES = List.of("pulsing", "twinkling", "slime", "magmatic", "gateway", "voided", "echoing");

	private static RegistryAccess access;
	private static Holder<TrimStyle> slime;

	@BeforeAll
	static void bootstrap() throws IOException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		MappedRegistry<TrimStyle> registry = new MappedRegistry<>(TrimStyle.KEY, Lifecycle.stable());
		TrimStyle style = new TrimStyle(Ingredient.of(Items.SLIME_BALL), new StyleEffect.Slime(), Component.literal("Slime"), true, shippedParams("slime"));
		Registry.register(registry, SLIME_ID, style);
		registry.freeze();
		access = new RegistryAccess.ImmutableRegistryAccess(List.of(registry));
		slime = registry.get(SLIME_ID).orElseThrow();
	}

	private static JsonObject shippedStyle(String name) throws IOException {
		try (InputStream in = StyleParamsTest.class.getResourceAsStream("/data/trimsgalore/trimsgalore/trim_style/" + name + ".json")) {
			return JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject();
		}
	}

	private static Map<String, StyleParamSpec> shippedParams(String name) throws IOException {
		return StyleParamSpec.MAP.parse(JsonOps.INSTANCE, shippedStyle(name).get("params")).getOrThrow();
	}

	private static JsonElement json(String text) {
		return JsonParser.parseString(text);
	}

	private static StyleParams params(Object... pairs) {
		Map<String, StyleParams.Value> values = new TreeMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			values.put((String) pairs[i], pairs[i + 1] instanceof Number n
				? new StyleParams.Value.Num(n.doubleValue()) : new StyleParams.Value.Text((String) pairs[i + 1]));
		}
		return new StyleParams(values);
	}

	private static TrimsGaloreTrim trim(Optional<Holder<TrimStyle>> style, Optional<StyleParams> params) {
		return new TrimsGaloreTrim(new PatternSource.Design(TrimDesign.of(Cells.empty().with(10, 10, Cells.DRAWN), Cells.empty())),
			new PaletteSource.Colors(TrimPalette.of(1, 2, 3, 4, 5, 6, 7, 8)), style, false, params);
	}

	// ---- the declared ranges -----------------------------------------------------------------------------

	@Test
	void specsDecodeAndRoundTrip() {
		Map<String, StyleParamSpec> specs = StyleParamSpec.MAP.parse(JsonOps.INSTANCE, json("""
			{"mix":{"type":"float","min":0,"max":1,"default":0.3},
			 "period":{"type":"int","min":4,"max":1200,"default":60},
			 "shape":{"type":"enum","values":["tri","sine","saw"],"default":"tri"}}""")).getOrThrow();
		assertEquals(3, specs.size());
		assertEquals(StyleParamSpec.Type.INT, specs.get("period").type());
		assertEquals(List.of("tri", "sine", "saw"), specs.get("shape").values());
		JsonElement written = StyleParamSpec.MAP.encodeStart(JsonOps.INSTANCE, specs).getOrThrow();
		assertEquals(specs, StyleParamSpec.MAP.parse(JsonOps.INSTANCE, written).getOrThrow());
	}

	@Test
	void badSpecsAreRejected() {
		for (String bad : List.of(
				"{\"type\":\"float\",\"min\":1,\"max\":0,\"default\":0}",
				"{\"type\":\"float\",\"min\":0,\"max\":1,\"default\":2}",
				"{\"type\":\"int\",\"min\":0,\"max\":1.5,\"default\":1}",
				"{\"type\":\"int\",\"min\":0,\"max\":4}",
				"{\"type\":\"enum\",\"values\":[],\"default\":\"a\"}",
				"{\"type\":\"enum\",\"values\":[\"a\",\"a\"],\"default\":\"a\"}",
				"{\"type\":\"enum\",\"values\":[\"a\"],\"default\":\"b\"}",
				"{\"type\":\"bool\",\"default\":1}")) {
			assertTrue(StyleParamSpec.CODEC.parse(JsonOps.INSTANCE, json(bad)).isError(), bad);
		}
		assertTrue(StyleParamSpec.MAP.parse(JsonOps.INSTANCE, json("{\"Bad Name\":{\"type\":\"int\",\"min\":0,\"max\":1,\"default\":0}}")).isError());
	}

	@Test
	void everyShippedStyleDeclaresItsAdvancedOptions() throws IOException {
		Map<String, List<String>> expected = Map.of(
			"pulsing", List.of("period_ticks", "mode", "past_darkest", "smooth", "stops", "curve", "color_fade"),
			"twinkling", List.of("sparkles_per_tick", "sparkle_ticks", "shape", "size", "color", "color_shade", "peak", "glow"),
			"slime", List.of("period_ticks", "band_px", "direction", "shape", "mix", "trim_brightness"),
			"magmatic", List.of("source", "speed", "lightest_shade", "darkest_shade"),
			"gateway", List.of("speed", "lightest_shade", "darkest_shade", "light", "smoothing"),
			"voided", List.of("brightness", "star_speed", "nearest_shade", "farthest_shade", "star_scale", "layer_min", "layer_max", "anchor", "background"),
			"echoing", List.of("breathing_speed", "bloom_speed", "bloom_life", "bloom_color", "bloom_shade", "idle_pulse_ticks",
				"bloom_footsteps", "bloom_sounds", "bloom_attacks", "bloom_hurt"));
		for (String name : STYLES) {
			assertEquals(List.copyOf(new java.util.TreeSet<>(expected.get(name))), List.copyOf(new TreeMap<>(shippedParams(name)).keySet()), name);
			assertFalse(shippedParams(name).containsKey("speed") && name.equals("pulsing"), "speed and offset are not style params");
		}
	}

	@Test
	void shippedDefaultsMatchTheStylesOwnDefaults() throws IOException {
		Map<String, StyleParamSpec> s = shippedParams("slime");
		assertEquals(StyleEffect.Slime.DEFAULT_PERIOD_TICKS, s.get("period_ticks").defaultNumber());
		assertEquals(StyleEffect.Slime.DEFAULT_BAND_PX, s.get("band_px").defaultNumber(), 1e-6);
		assertEquals(StyleEffect.Slime.DEFAULT_MIX, s.get("mix").defaultNumber(), 1e-6);
		assertEquals("tri", s.get("shape").defaultText());
		Map<String, StyleParamSpec> t = shippedParams("twinkling");
		assertEquals(StyleEffect.Twinkling.DEFAULT_SPARKLES_PER_TICK, t.get("sparkles_per_tick").defaultNumber(), 1e-6);
		assertEquals(StyleEffect.Twinkling.DEFAULT_SPARKLE_TICKS, t.get("sparkle_ticks").defaultNumber());
		assertEquals(StyleEffect.Twinkling.MAX_SPARKLES_PER_TICK, t.get("sparkles_per_tick").max());
		assertEquals(StyleEffect.Twinkling.MAX_SPARKLE_TICKS, t.get("sparkle_ticks").max());
		assertEquals(StyleEffect.Pulsing.DEFAULT_PERIOD_TICKS, shippedParams("pulsing").get("period_ticks").defaultNumber());
		assertEquals(StyleEffect.EndPortal.DEFAULT_BRIGHTNESS, shippedParams("voided").get("brightness").defaultNumber(), 1e-6);
		assertEquals(StyleEffect.EndPortal.MAX_BRIGHTNESS, shippedParams("voided").get("brightness").max(), 1e-6);
		assertEquals(StyleEffect.EndPortal.Background.SKY.getSerializedName(), shippedParams("voided").get("background").defaultText());
		assertEquals(java.util.Arrays.stream(StyleEffect.EndPortal.Background.values()).map(b -> b.getSerializedName()).toList(),
			shippedParams("voided").get("background").values());
		assertEquals(11, shippedParams("gateway").get("light").defaultNumber());
		assertEquals(5, shippedParams("magmatic").get("darkest_shade").defaultNumber());
		// Standard looks win where the JSON and the game disagreed (user, 2026-11-20).
		Map<String, StyleParamSpec> e = shippedParams("echoing");
		assertEquals(110, e.get("bloom_life").defaultNumber());
		assertEquals(StyleEffect.Echoing.DEFAULT_BLOOM_LIFE, e.get("bloom_life").defaultNumber());
		assertEquals(0.75, e.get("bloom_speed").defaultNumber(), 1e-9);
		assertEquals(StyleEffect.Echoing.DEFAULT_BLOOM_SPEED, e.get("bloom_speed").defaultNumber(), 1e-6);
		assertEquals("halo", t.get("size").defaultText());
		assertEquals(StyleEffect.Twinkling.DEFAULT_PEAK, t.get("peak").defaultNumber(), 1e-6);
		Map<String, StyleParamSpec> g = shippedParams("gateway");
		// Gateway standard = the middle 6 shades (user, 2026-11-24); the effect JSON and the params agree.
		assertEquals(1, g.get("lightest_shade").defaultNumber());
		assertEquals(6, g.get("darkest_shade").defaultNumber());
		StyleEffect.AnimatedTexture gateway = (StyleEffect.AnimatedTexture) StyleEffect.CODEC.parse(JsonOps.INSTANCE,
			shippedStyle("gateway").get("effect")).getOrThrow();
		assertEquals(1, gateway.lightestShade());
		assertEquals(6, gateway.darkestShade());
		Map<String, StyleParamSpec> v = shippedParams("voided");
		assertEquals(StyleEffect.EndPortal.DEFAULT_NEAREST_SHADE, v.get("nearest_shade").defaultNumber());
		assertEquals(StyleEffect.EndPortal.DEFAULT_FARTHEST_SHADE, v.get("farthest_shade").defaultNumber());
		assertEquals(StyleEffect.Magmatic.DEFAULT_LIGHTEST_SHADE, shippedParams("magmatic").get("lightest_shade").defaultNumber());
		assertEquals("down", s.get("direction").defaultText());
	}

	// ---- clamping -----------------------------------------------------------------------------------------

	@Test
	void outOfRangeValuesAreClampedAndNeverRejected() throws IOException {
		Map<String, StyleParamSpec> specs = shippedParams("slime");
		StyleParams raw = params("mix", 5, "band_px", -3, "period_ticks", 99999.6, "trim_brightness", 0.25, "shape", "saw");
		StyleParams clean = StyleParams.sanitize(Optional.of(raw), specs).orElseThrow();
		assertEquals(Optional.of(1.0), clean.number("mix"));
		assertEquals(Optional.of(2.0), clean.number("band_px"));
		assertEquals(Optional.of(1200.0), clean.number("period_ticks"));
		assertEquals(Optional.of(0.25), clean.number("trim_brightness"), "in range: untouched");
		assertEquals(Optional.of("saw"), clean.text("shape"));
		assertEquals(Optional.of(clean), StyleParams.sanitize(Optional.of(clean), specs), "idempotent");
	}

	@Test
	void intsRoundNanBecomesTheDefaultAndStrangersAreDropped() throws IOException {
		Map<String, StyleParamSpec> specs = shippedParams("slime");
		StyleParams clean = StyleParams.sanitize(Optional.of(params("period_ticks", 60.4, "mix", Double.NaN,
			"shape", "zigzag", "band_px", "wide", "bogus", 3, "direction", 2)), specs).orElseThrow();
		assertEquals(Optional.of(60.0), clean.number("period_ticks"));
		assertEquals(StyleEffect.Slime.DEFAULT_MIX, clean.number("mix").orElseThrow(), 1e-6, "NaN becomes the default");
		assertEquals(Optional.empty(), clean.text("shape"), "an unlisted word is dropped (= the default)");
		assertEquals(Optional.empty(), clean.number("band_px"), "a word for a number is dropped");
		assertEquals(Optional.empty(), clean.number("bogus"));
		assertEquals(Optional.empty(), clean.number("direction"), "a number for an enum is dropped");
		assertEquals(Optional.empty(), StyleParams.sanitize(Optional.of(params("bogus", 1)), specs));
		assertEquals(Optional.empty(), StyleParams.sanitize(Optional.empty(), specs));
	}

	// ---- the trim component -------------------------------------------------------------------------------

	@Test
	void trimWithStyleParamsRoundTripsThroughJsonNbtAndTheWire() {
		TrimsGaloreTrim trim = trim(Optional.of(slime), Optional.of(params("mix", 0.6, "shape", "sine", "period_ticks", 120)));
		RegistryOps<JsonElement> jsonOps = RegistryOps.create(JsonOps.INSTANCE, access);
		JsonElement written = TrimsGaloreTrim.CODEC.encodeStart(jsonOps, trim).getOrThrow();
		assertTrue(written.getAsJsonObject().has("style_params"));
		assertEquals(trim, TrimsGaloreTrim.CODEC.parse(jsonOps, written).getOrThrow());

		RegistryOps<Tag> nbtOps = RegistryOps.create(NbtOps.INSTANCE, access);
		Tag tag = TrimsGaloreTrim.CODEC.encodeStart(nbtOps, trim).getOrThrow();
		assertEquals(trim, TrimsGaloreTrim.CODEC.parse(nbtOps, tag).getOrThrow());

		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
		TrimsGaloreTrim.STREAM_CODEC.encode(buf, trim);
		assertEquals(trim, TrimsGaloreTrim.STREAM_CODEC.decode(buf));
		assertEquals(0, buf.readableBytes());
	}

	@Test
	void aTrimWithoutStyleParamsStillDecodesUnchangedAndIsWrittenWithoutThem() {
		RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, access);
		TrimsGaloreTrim plain = trim(Optional.of(slime), Optional.empty());
		JsonObject written = TrimsGaloreTrim.CODEC.encodeStart(ops, plain).getOrThrow().getAsJsonObject();
		assertFalse(written.has("style_params"), "absent stays absent on disk");
		TrimsGaloreTrim decoded = TrimsGaloreTrim.CODEC.parse(ops, written).getOrThrow();
		assertEquals(plain, decoded);
		assertEquals(Optional.empty(), decoded.styleParams());
		assertEquals(Optional.empty(), new TrimsGaloreTrim(plain.pattern(), plain.palette(), plain.style(), false).styleParams(),
			"the four-argument constructor is the old trim");
	}

	@Test
	void decodeClampsOutOfRangeParamsAndDropsParamsWithoutAStyle() {
		RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, access);
		TrimsGaloreTrim tampered = new TrimsGaloreTrim(trim(Optional.empty(), Optional.empty()).pattern(),
			trim(Optional.empty(), Optional.empty()).palette(), Optional.of(slime), false, Optional.of(params("mix", 9, "shape", "nope", "bogus", 1)));
		JsonElement written = TrimsGaloreTrim.CODEC.encodeStart(ops, tampered).getOrThrow();
		TrimsGaloreTrim decoded = TrimsGaloreTrim.CODEC.parse(ops, written).getOrThrow();
		assertEquals(Optional.of(params("mix", 1)), decoded.styleParams());

		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
		TrimsGaloreTrim.STREAM_CODEC.encode(buf, tampered);
		assertEquals(Optional.of(params("mix", 1)), TrimsGaloreTrim.STREAM_CODEC.decode(buf).styleParams());

		TrimsGaloreTrim noStyle = new TrimsGaloreTrim(tampered.pattern(), tampered.palette(), Optional.empty(), false, Optional.of(params("mix", 0.5)));
		JsonElement noStyleJson = TrimsGaloreTrim.CODEC.encodeStart(ops, noStyle).getOrThrow();
		assertEquals(Optional.empty(), TrimsGaloreTrim.CODEC.parse(ops, noStyleJson).getOrThrow().styleParams());
	}
}
