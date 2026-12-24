package io.github.mackle449.trimsgalore.trim;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

class SpecialDataTest {
	@Test
	void paletteNoneHasWireIdThreeAndRoundTrips() {
		assertEquals(3, PaletteSource.Type.NONE.id);
		assertEquals("none", PaletteSource.Type.NONE.getSerializedName());
		ByteBuf buf = Unpooled.buffer();
		PaletteSource.STREAM_CODEC.encode(buf, new PaletteSource.None());
		assertEquals(1, buf.readableBytes());
		assertEquals(3, buf.getByte(0));
		assertEquals(new PaletteSource.None(), PaletteSource.STREAM_CODEC.decode(buf));
		// The existing ids never move.
		assertEquals(0, PaletteSource.Type.REF.id);
		assertEquals(1, PaletteSource.Type.COLORS.id);
		assertEquals(2, PaletteSource.Type.BLEND.id);
	}

	@Test
	void paletteNoneJsonRoundTrips() {
		JsonElement json = PaletteSource.CODEC.encodeStart(JsonOps.INSTANCE, new PaletteSource.None()).getOrThrow();
		assertEquals("none", json.getAsJsonObject().get("type").getAsString());
		assertEquals(new PaletteSource.None(), PaletteSource.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"none\"}")).getOrThrow());
	}

	@Test
	void legacyUncoloredStyleFlagReadsAsSpecialAndIsWrittenAsSpecial() {
		net.minecraft.SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
		String body = "{\"additive\":\"minecraft:magma_cream\",\"effect\":{\"type\":\"trimsgalore:magmatic\"},\"description\":\"x\",\"%s\":true}";
		TrimStyle old = TrimStyle.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(String.format(body, "uncolored"))).getOrThrow();
		assertTrue(old.special());
		JsonElement json = TrimStyle.DIRECT_CODEC.encodeStart(JsonOps.INSTANCE, old).getOrThrow();
		assertTrue(json.getAsJsonObject().get("special").getAsBoolean());
		assertFalse(json.getAsJsonObject().has("uncolored"));
		assertTrue(TrimStyle.DIRECT_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(String.format(body, "special"))).getOrThrow().special());
	}

	@Test
	void onlyEffectsWithTheirOwnColorsSupportSpecial() {
		assertTrue(new StyleEffect.Magmatic().supportsSpecial());
		assertTrue(new StyleEffect.Pulsing(40, 7f).supportsSpecial()); // the rainbow
		assertTrue(new StyleEffect.Slime().supportsSpecial());
		assertTrue(new StyleEffect.Twinkling().supportsSpecial()); // the opal
	}
}
