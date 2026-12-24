package io.github.mackle449.trimsgalore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SoundsDataTest {
	private static JsonObject read(String path) throws Exception {
		try (var in = new InputStreamReader(SoundsDataTest.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(in).getAsJsonObject();
		}
	}

	@Test
	void soundsJsonNamesTheThreeEventsWithSubtitles() throws Exception {
		JsonObject sounds = read("/assets/trimsgalore/sounds.json");
		JsonObject lang = read("/assets/trimsgalore/lang/en_us.json");
		assertEquals(Set.of("block.dust_tuner.craft", "block.dust_tuner.craft_chime", "block.trimming_station.write"), sounds.keySet());
		sounds.asMap().values().forEach(e -> assertTrue(lang.has(e.getAsJsonObject().get("subtitle").getAsString())));
	}
}
