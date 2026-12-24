package io.github.mackle449.trimsgalore.trim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.stream.IntStream;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class TrimDataTest {
	private static final TrimPalette PALETTE = TrimPalette.of(0xFF000001, 0xFF000002, 0xFF000003, 0xFF000004,
		0xFF000005, 0xFF000006, 0xFF000007, 0x80000008);
	private static final PaletteSource.Ref REF = new PaletteSource.Ref(Identifier.parse("minecraft:trim/gold"));

	private static List<Integer> n(int count) {
		return IntStream.range(0, count).boxed().toList();
	}

	private static JsonElement array(int count) {
		return JsonOps.INSTANCE.createList(n(count).stream().map(JsonOps.INSTANCE::createInt));
	}

	@Test
	void paletteValidation() {
		assertTrue(TrimPalette.CODEC.parse(JsonOps.INSTANCE, array(7)).isError());
		assertTrue(TrimPalette.CODEC.parse(JsonOps.INSTANCE, array(9)).isError());
		assertTrue(TrimPalette.CODEC.parse(JsonOps.INSTANCE, array(8)).isSuccess());
		assertTrue(TrimPalette.create(n(7)).isError());
		assertTrue(TrimPalette.create(n(9)).isError());
		assertTrue(TrimPalette.create(n(8)).isSuccess());
		assertThrows(IllegalArgumentException.class, () -> new TrimPalette(n(7)));
	}

	@Test
	void paletteJsonRoundTripAndHex() {
		JsonElement json = TrimPalette.CODEC.encodeStart(JsonOps.INSTANCE, PALETTE).getOrThrow();
		assertEquals(PALETTE, TrimPalette.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());

		JsonElement hex = JsonParser.parseString("[\"#112233\",\"#80112233\",1,2,3,4,5,6]");
		TrimPalette decoded = TrimPalette.CODEC.parse(JsonOps.INSTANCE, hex).getOrThrow();
		assertEquals(0xFF112233, decoded.color(0));
		assertEquals(0x80112233, decoded.color(1));
		assertTrue(TrimPalette.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("[\"#12\",1,2,3,4,5,6,7]")).isError());
	}

	@Test
	void paletteStreamRoundTrip() {
		ByteBuf buf = Unpooled.buffer();
		TrimPalette.STREAM_CODEC.encode(buf, PALETTE);
		assertEquals(PALETTE, TrimPalette.STREAM_CODEC.decode(buf));
	}

	@Test
	void paletteStreamWrongLengthIsDecoderException() {
		ByteBuf buf = Unpooled.buffer();
		ByteBufCodecs.INT.apply(ByteBufCodecs.list(TrimPalette.SIZE)).encode(buf, n(7));
		assertThrows(DecoderException.class, () -> TrimPalette.STREAM_CODEC.decode(buf));
	}

	@Test
	void hexRejectsSignsAndBadLengths() {
		for (String bad : new String[] {"#-12345", "#+12345", "#-1234567", "#12345", "#1234567", "#GGGGGG", "112233"}) {
			assertTrue(TrimPalette.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("[\"" + bad + "\",1,2,3,4,5,6,7]")).isError(), bad);
		}
	}

	@Test
	void paletteSourceJsonRoundTrip() {
		for (PaletteSource source : List.of(REF, new PaletteSource.Colors(PALETTE))) {
			JsonElement json = PaletteSource.CODEC.encodeStart(JsonOps.INSTANCE, source).getOrThrow();
			assertEquals(source, PaletteSource.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		}
		JsonElement ref = JsonParser.parseString("{\"type\":\"ref\",\"id\":\"minecraft:trim/gold\"}");
		assertEquals(REF, PaletteSource.CODEC.parse(JsonOps.INSTANCE, ref).getOrThrow());
	}

	@Test
	void paletteSourceBareIdentifierAndErrors() {
		assertEquals(REF, PaletteSource.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("\"minecraft:trim/gold\"")).getOrThrow());
		assertTrue(PaletteSource.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"nope\"}")).isError());
		assertTrue(PaletteSource.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"colors\",\"colors\":[1,2,3]}")).isError());
	}

	@Test
	void paletteSourceStreamRoundTrip() {
		for (PaletteSource source : List.of(REF, new PaletteSource.Colors(PALETTE))) {
			ByteBuf buf = Unpooled.buffer();
			PaletteSource.STREAM_CODEC.encode(buf, source);
			assertEquals(source, PaletteSource.STREAM_CODEC.decode(buf));
		}
	}
}
