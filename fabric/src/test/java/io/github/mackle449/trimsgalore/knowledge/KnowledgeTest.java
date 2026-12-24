package io.github.mackle449.trimsgalore.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.recipe.DustTrimRecipe;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Knowledge data: the attachment codecs, the level table and the template -> pattern mapping. */
class KnowledgeTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void attachmentCodecRoundTrips() {
		Identifier coast = Identifier.withDefaultNamespace("coast");
		KnowledgeData data = KnowledgeData.EMPTY.with(coast).with(TrimsGalore.id("custom")).with(coast);
		assertEquals(2, data.level());
		var json = KnowledgeData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
		assertEquals(data, KnowledgeData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
		KnowledgeData.STREAM_CODEC.encode(buf, data);
		assertEquals(data, KnowledgeData.STREAM_CODEC.decode(buf));
		assertEquals(0, KnowledgeData.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("[]")).getOrThrow().level());
	}

	@Test
	void legacyUncoloredLevelReadsAsSpecialAndIsWrittenAsSpecial() {
		KnowledgeLevels old = KnowledgeLevels.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"uncolored\":4}")).getOrThrow();
		assertEquals(4, old.specialLevel());
		var json = KnowledgeLevels.CODEC.encodeStart(JsonOps.INSTANCE, old).getOrThrow().getAsJsonObject();
		assertEquals(4, json.get("special").getAsInt());
		assertFalse(json.has("uncolored"));
		// The new name wins when both are present.
		assertEquals(5, KnowledgeLevels.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"special\":5,\"uncolored\":4}")).getOrThrow().specialLevel());
	}

	@Test
	void missingLevelEntriesAreZeroAndPacksOverlay() {
		KnowledgeLevels base = KnowledgeLevels.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
			"{\"styles\":6,\"glow\":2,\"features\":{\"trimsgalore:trimming_station\":11}}")).getOrThrow();
		assertEquals(6, base.styleLevel());
		assertEquals(0, KnowledgeLevels.EMPTY.styleLevel());
		assertEquals(2, base.glowLevel());
		assertEquals(0, base.specialLevel());
		assertEquals(11, base.feature(TrimsGalore.id("trimming_station")));
		assertEquals(0, KnowledgeLevels.EMPTY.feature(TrimsGalore.id("trimming_station")));
		KnowledgeLevels pack = KnowledgeLevels.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"styles\":1}")).getOrThrow();
		KnowledgeLevels merged = base.overlay(pack);
		assertEquals(1, merged.styleLevel());
		assertEquals(2, merged.glowLevel());
		assertEquals(11, merged.feature(TrimsGalore.id("trimming_station")));
	}

	@Test
	void anOldFileWithRecipeLevelsStillLoads() {
		KnowledgeLevels old = KnowledgeLevels.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
			"{\"recipes\":{\"trimsgalore:blank_trim_template\":9},\"styles\":6}")).getOrThrow();
		assertEquals(6, old.styleLevel());
		assertFalse(KnowledgeLevels.CODEC.encodeStart(JsonOps.INSTANCE, old).getOrThrow().getAsJsonObject().has("recipes"));
	}

	private static Holder<TrimPattern> pattern(ResourceKey<TrimPattern> key) {
		return Holder.Reference.createStandAlone(new HolderOwner<TrimPattern>() { }, key);
	}

	private static RecipeHolder<Recipe<?>> holder(String path, Recipe<?> recipe) {
		return new RecipeHolder<>(ResourceKey.create(Registries.RECIPE, TrimsGalore.id(path)), recipe);
	}

	@Test
	void templateMapsToItsPatternFromVanillaAndDustRecipes() {
		Recipe.CommonInfo info = new Recipe.CommonInfo(true);
		Ingredient base = Ingredient.of(Items.IRON_CHESTPLATE);
		Ingredient addition = Ingredient.of(Items.GOLD_INGOT);
		List<RecipeHolder<?>> recipes = List.of(
			holder("vanilla_coast", new SmithingTrimRecipe(info, Ingredient.of(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE), base, addition, pattern(TrimPatterns.COAST))),
			holder("dust_dune", new DustTrimRecipe(info, Ingredient.of(Items.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE), base, addition, pattern(TrimPatterns.DUNE))),
			holder("dust_coast", new DustTrimRecipe(info, Ingredient.of(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE), base, addition, pattern(TrimPatterns.COAST))));
		Map<Item, Identifier> map = TemplatePatterns.build(recipes);
		assertEquals(Identifier.withDefaultNamespace("coast"), map.get(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE));
		assertEquals(Identifier.withDefaultNamespace("dune"), map.get(Items.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE));
		assertEquals(2, map.size());
		assertEquals(2, TemplatePatterns.total(map));
		assertFalse(map.containsKey(Items.IRON_CHESTPLATE));
	}
}
