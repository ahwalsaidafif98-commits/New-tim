package io.github.mackle449.trimsgalore.trim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import org.junit.jupiter.api.Test;

class DustCompositionTest {
	private static ResourceKey<TrimMaterial> key(String path) {
		return ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.fromNamespaceAndPath("test", path));
	}

	private static final ResourceKey<TrimMaterial> GOLD = key("gold");
	private static final ResourceKey<TrimMaterial> DIAMOND = key("diamond");
	private static final ResourceKey<TrimMaterial> IRON = key("iron");

	private static int sum(DustComposition c) {
		return c.weights().values().stream().mapToInt(Integer::intValue).sum();
	}

	/** {@code count} single-material dusts with keys m00, m01, ... (zero-padded so key order is numeric). */
	private static List<DustComposition> singles(int count) {
		return IntStream.range(0, count).mapToObj(i -> DustComposition.of(key(String.format("m%02d", i)))).toList();
	}

	private static String json(String material, int weight) {
		return "{\"material\":\"" + material + "\",\"weight\":" + weight + "}";
	}

	private static boolean rejects(String jsonArray) {
		return DustComposition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(jsonArray)).isError();
	}

	@Test
	void blendOneToEightEqualPartsIsExact() {
		for (int n = 1; n <= 8; n++) {
			DustComposition blended = DustComposition.blend(singles(n));
			assertEquals(n, blended.weights().size());
			for (int w : blended.weights().values()) {
				assertEquals(840 / n, w, "n=" + n);
			}
		}
	}

	@Test
	void dustPlusRawMaterialIsFiftyFifty() {
		DustComposition blended = DustComposition.blend(List.of(DustComposition.of(GOLD), DustComposition.of(DIAMOND)));
		assertEquals(420, blended.weight(GOLD));
		assertEquals(420, blended.weight(DIAMOND));
	}

	@Test
	void sameMaterialTwiceStaysSingleEntry() {
		assertEquals(DustComposition.of(GOLD), DustComposition.blend(List.of(DustComposition.of(GOLD), DustComposition.of(GOLD))));
	}

	@Test
	void nestedReblendsAlwaysSumTo840() {
		DustComposition current = DustComposition.blend(List.of(DustComposition.of(GOLD), DustComposition.of(DIAMOND), DustComposition.of(IRON)));
		for (int round = 0; round < 40; round++) {
			List<DustComposition> inputs = new ArrayList<>();
			inputs.add(current);
			for (int i = 0; i < round % 8; i++) {
				inputs.add(DustComposition.of(key("n" + (round * 3 + i))));
			}
			current = DustComposition.blend(inputs);
			assertEquals(840, sum(current), "round " + round);
			assertTrue(current.weights().size() <= 16);
			assertTrue(current.weights().values().stream().allMatch(w -> w > 0));
		}
	}

	@Test
	void unevenSplitsRoundByLargestRemainderDeterministically() {
		// Raw shares over 2520: a=500, b=340, c=840, d=840 -> 166.67, 113.33, 280, 280. Floors sum to 839;
		// the leftover unit goes to the largest remainder (a).
		DustComposition ab = DustComposition.create(Map.of(key("a"), 500, key("b"), 340)).getOrThrow();
		List<DustComposition> inputs = List.of(ab, DustComposition.of(key("c")), DustComposition.of(key("d")));
		DustComposition blended = DustComposition.blend(inputs);
		assertEquals(167, blended.weight(key("a")));
		assertEquals(113, blended.weight(key("b")));
		assertEquals(280, blended.weight(key("c")));
		assertEquals(280, blended.weight(key("d")));
		assertEquals(blended, DustComposition.blend(inputs));

		// Nine equal parts: 93.33 each, floors sum to 837; ties on remainder go to the first three keys.
		DustComposition nine = DustComposition.blend(singles(9));
		assertEquals(840, sum(nine));
		assertEquals(94, nine.weight(key("m00")));
		assertEquals(94, nine.weight(key("m01")));
		assertEquals(94, nine.weight(key("m02")));
		for (int i = 3; i < 9; i++) {
			assertEquals(93, nine.weight(key(String.format("m%02d", i))));
		}
	}

	@Test
	void capAtSixteenDropsSmallestAndRenormalizes() {
		for (int count : new int[] {17, 20, 33}) {
			DustComposition blended = DustComposition.blend(singles(count));
			assertEquals(16, blended.weights().size(), "count=" + count);
			assertEquals(840, sum(blended));
		}
		// zz has double weight, so it must survive the cap even though its key sorts last.
		List<DustComposition> many = new ArrayList<>(singles(16));
		many.add(DustComposition.of(key("zz")));
		many.add(DustComposition.of(key("zz")));
		DustComposition capped = DustComposition.blend(many);
		assertEquals(16, capped.weights().size());
		assertEquals(840, sum(capped));
		assertTrue(capped.weights().containsKey(key("zz")));
		assertTrue(capped.weight(key("zz")) > capped.weight(key("m00")));
	}

	@Test
	void blendOfNothingThrows() {
		assertThrows(IllegalArgumentException.class, () -> DustComposition.blend(List.of()));
	}

	@Test
	void equalCompositionsAreEqualAndHashEqual() {
		DustComposition a = DustComposition.blend(List.of(DustComposition.of(GOLD), DustComposition.of(DIAMOND)));
		DustComposition b = DustComposition.blend(List.of(DustComposition.of(DIAMOND), DustComposition.of(GOLD)));
		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());
		assertNotEquals(a, DustComposition.of(GOLD));
	}

	@Test
	void jsonRoundTrip() {
		DustComposition c = DustComposition.blend(List.of(DustComposition.of(GOLD), DustComposition.of(DIAMOND)));
		JsonElement json = DustComposition.CODEC.encodeStart(JsonOps.INSTANCE, c).getOrThrow();
		assertEquals(c, DustComposition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
	}

	@Test
	void codecRejectsInvalid() {
		assertTrue(DustComposition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("[" + json("a:b", 840) + "]")).isSuccess());
		assertTrue(rejects("[]"), "empty");
		assertTrue(rejects("[" + json("a:b", 839) + "]"), "sum 839");
		assertTrue(rejects("[" + json("a:b", 841) + "]"), "sum 841");
		assertTrue(rejects("[" + json("a:b", 840) + "," + json("a:c", 0) + "]"), "zero weight");
		assertTrue(rejects("[" + json("a:b", 900) + "," + json("a:c", -60) + "]"), "negative weight");
		assertTrue(rejects("[" + json("a:b", 420) + "," + json("a:b", 420) + "]"), "duplicate");
		String seventeen = String.join(",", IntStream.range(0, 17).mapToObj(i -> json("a:m" + i, i < 16 ? 49 : 56)).toList());
		assertEquals(840, 16 * 49 + 56);
		assertTrue(rejects("[" + seventeen + "]"), "17 entries");
	}

	@Test
	void streamRoundTripAndRejection() {
		DustComposition c = DustComposition.blend(List.of(DustComposition.of(GOLD), DustComposition.of(DIAMOND), DustComposition.of(IRON)));
		ByteBuf buf = Unpooled.buffer();
		DustComposition.STREAM_CODEC.encode(buf, c);
		assertEquals(c, DustComposition.STREAM_CODEC.decode(buf));

		ByteBuf empty = Unpooled.buffer();
		empty.writeByte(0);
		assertThrows(DecoderException.class, () -> DustComposition.STREAM_CODEC.decode(empty));

		ByteBuf badSum = Unpooled.buffer();
		badSum.writeByte(1);
		Identifier.STREAM_CODEC.encode(badSum, Identifier.parse("a:b"));
		ByteBufCodecs.VAR_INT.encode(badSum, 5);
		assertThrows(DecoderException.class, () -> DustComposition.STREAM_CODEC.decode(badSum));
	}

	@Test
	void paletteSourceBlendWireIdIsTwo() {
		DustComposition c = DustComposition.blend(List.of(DustComposition.of(GOLD), DustComposition.of(DIAMOND)));
		PaletteSource blend = new PaletteSource.Blend(c);
		assertEquals(2, blend.type().id);
		ByteBuf buf = Unpooled.buffer();
		PaletteSource.STREAM_CODEC.encode(buf, blend);
		assertEquals(2, buf.getByte(0));
		assertEquals(blend, PaletteSource.STREAM_CODEC.decode(buf));

		JsonElement json = PaletteSource.CODEC.encodeStart(JsonOps.INSTANCE, blend).getOrThrow();
		assertEquals(blend, PaletteSource.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
	}

	@Test
	void paletteSourceRefAndColorsStillDecode() {
		PaletteSource ref = new PaletteSource.Ref(Identifier.parse("minecraft:trim/gold"));
		PaletteSource colors = new PaletteSource.Colors(TrimPalette.of(1, 2, 3, 4, 5, 6, 7, 8));
		assertEquals(0, ref.type().id);
		assertEquals(1, colors.type().id);
		for (PaletteSource s : List.of(ref, colors)) {
			ByteBuf buf = Unpooled.buffer();
			PaletteSource.STREAM_CODEC.encode(buf, s);
			assertEquals(s, PaletteSource.STREAM_CODEC.decode(buf));
		}
	}
}
