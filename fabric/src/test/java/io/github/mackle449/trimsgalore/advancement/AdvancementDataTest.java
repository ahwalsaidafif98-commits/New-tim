package io.github.mackle449.trimsgalore.advancement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The Trims Galore advancement tab as data: every file parses, parents exist, one root, every title/description has a lang key. */
class AdvancementDataTest {
	private static final Path RESOURCES = Path.of("../common/src/main/resources");

	private static JsonObject read(Path file) throws IOException {
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(reader).getAsJsonObject();
		}
	}

	@Test
	void everyAdvancementHasItsParentAndLangKeys() throws IOException {
		List<Path> files;
		try (Stream<Path> stream = Files.list(RESOURCES.resolve("data/trimsgalore/advancement"))) {
			files = stream.filter(f -> f.toString().endsWith(".json")).toList();
		}
		assertTrue(files.size() >= 30, "the whole tab is there: " + files.size());
		JsonObject lang = read(RESOURCES.resolve("assets/trimsgalore/lang/en_us.json"));
		Set<String> ids = new HashSet<>();
		files.forEach(f -> ids.add(f.getFileName().toString().replace(".json", "")));
		int roots = 0;
		for (Path file : files) {
			String id = file.getFileName().toString().replace(".json", "");
			JsonObject adv = read(file);
			if (adv.has("parent")) {
				String parent = adv.get("parent").getAsString();
				assertTrue(parent.startsWith("trimsgalore:") && ids.contains(parent.substring("trimsgalore:".length())), id + ": missing parent " + parent);
			} else {
				roots++;
				assertEquals("minecraft:block/deepslate", adv.getAsJsonObject("display").get("background").getAsString());
			}
			JsonObject display = adv.getAsJsonObject("display");
			for (String field : new String[] {"title", "description"}) {
				String key = display.getAsJsonObject(field).get("translate").getAsString();
				assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(), id + ": no lang key " + key);
			}
			assertTrue(adv.getAsJsonObject("criteria").size() > 0, id + ": no criteria");
		}
		assertEquals(1, roots, "one root");
	}

	private static JsonObject icon(String id) throws IOException {
		return read(RESOURCES.resolve("data/trimsgalore/advancement/" + id + ".json")).getAsJsonObject("display").getAsJsonObject("icon");
	}

	/** Expected {material, style}: null material = special dust (no composition component); null style = no style component. */
	private static void checkDust(String adv, String material, String style) throws IOException {
		JsonObject icon = icon(adv);
		assertEquals("trimsgalore:trimming_dust", icon.get("id").getAsString(), adv);
		JsonObject comps = icon.has("components") ? icon.getAsJsonObject("components") : new JsonObject();
		if (material == null) {
			assertTrue(!comps.has("trimsgalore:dust"), adv + ": special dust has no composition");
		} else {
			var composition = io.github.mackle449.trimsgalore.trim.DustComposition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, comps.get("trimsgalore:dust")).getOrThrow();
			assertEquals(io.github.mackle449.trimsgalore.trim.DustComposition.of(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.TRIM_MATERIAL, net.minecraft.resources.Identifier.parse("minecraft:" + material))), composition, adv);
		}
		if (style == null) {
			assertTrue(!comps.has("trimsgalore:style"), adv + ": no style");
		} else {
			assertEquals("trimsgalore:" + style, comps.get("trimsgalore:style").getAsString(), adv);
		}
	}

	@Test
	void iconsShowTheStyledDusts() throws IOException {
		checkDust("dust", "gold", null);
		checkDust("slime", "emerald", "slime");
		checkDust("nether", "gold", "pulsing");
		checkDust("echo", "amethyst", "echoing");
		checkDust("retune", "lapis", "twinkling");
		checkDust("portal", null, "gateway");
		JsonObject runway = icon("every"); // Runway Ready: a netherite chestplate in a special Pulsing trim
		assertEquals("minecraft:netherite_chestplate", runway.get("id").getAsString());
		assertEquals("trimsgalore:pulsing", runway.getAsJsonObject("components").getAsJsonObject("trimsgalore:trim").get("style").getAsString());
		for (String style : List.of("slime", "pulsing", "twinkling", "magmatic", "echoing", "gateway", "voided")) {
			checkDust("set_" + style, null, style);
		}
		JsonObject trim = icon("trim");
		assertEquals("minecraft:iron_chestplate", trim.get("id").getAsString());
		JsonObject t = trim.getAsJsonObject("components").getAsJsonObject("trimsgalore:trim");
		assertEquals("minecraft:coast", t.get("pattern").getAsString());
		assertEquals("blend", t.getAsJsonObject("palette").get("type").getAsString());
		assertEquals("minecraft:gold", t.getAsJsonObject("palette").getAsJsonArray("composition").get(0).getAsJsonObject().get("material").getAsString());
	}

	@Test
	void rootToastsAndUnlocksTheJournalAndMortarRecipes() throws IOException {
		JsonObject root = read(RESOURCES.resolve("data/trimsgalore/advancement/root.json"));
		assertTrue(root.getAsJsonObject("display").get("show_toast").getAsBoolean(), "root toasts so players find the journal");
		var recipes = root.getAsJsonObject("rewards").getAsJsonArray("recipes");
		Set<String> ids = new HashSet<>();
		recipes.forEach(e -> ids.add(e.getAsString()));
		assertEquals(Set.of("trimsgalore:trimming_journal", "trimsgalore:mortar_and_pestle"), ids);
		for (String id : ids) {
			assertTrue(Files.exists(RESOURCES.resolve("data/trimsgalore/recipe/" + id.substring("trimsgalore:".length()) + ".json")), id);
		}
		JsonObject lang = read(RESOURCES.resolve("assets/trimsgalore/lang/en_us.json"));
		assertEquals("Pick up an armor trim template", lang.get("advancements.trimsgalore.root.description").getAsString()); // user, 2026-11-25
		assertEquals("Oozed", lang.get("advancements.trimsgalore.slime.title").getAsString());
		assertTrue(lang.get("advancements.trimsgalore.slime.description").getAsString().contains("Oozing"));
	}

	@Test
	void shardsPayOnePerGrindPlusOneForDesigns() throws IOException {
		JsonObject shards = read(RESOURCES.resolve("data/trimsgalore/trimsgalore/shards.json"));
		assertEquals(1, shards.get("base").getAsInt());
		assertEquals(1, shards.get("design").getAsInt());
		assertEquals(1, shards.get("template").getAsInt());
		assertTrue(!shards.has("style") && !shards.has("glow"), "no style/glow bonus");
	}

	@Test
	void stylishGemIsTwoDiamondsAndTwoShardsAndMortarStoneTakesFourBlocks() throws IOException {
		JsonObject gem = read(RESOURCES.resolve("data/trimsgalore/recipe/stylish_gem.json"));
		assertEquals(List.of(" D ", "S S", " D "), gem.getAsJsonArray("pattern").asList().stream().map(e -> e.getAsString()).toList());
		assertEquals("minecraft:diamond", gem.getAsJsonObject("key").get("D").getAsString());
		assertEquals("trimsgalore:trim_shards", gem.getAsJsonObject("key").get("S").getAsString());
		Set<String> stone = new HashSet<>();
		read(RESOURCES.resolve("data/trimsgalore/tags/item/mortar_stone.json")).getAsJsonArray("values").forEach(e -> stone.add(e.getAsString()));
		assertEquals(Set.of("minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:cobblestone", "minecraft:blackstone"), stone);
	}
}
