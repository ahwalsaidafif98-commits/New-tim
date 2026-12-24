package io.github.mackle449.trimsgalore.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/** The LambDynamicLights light source (data only): its item predicate, parsed as that mod parses it. */
public class DynamicLightGameTests {
	private static final String SOURCE = "/assets/trimsgalore/dynamiclights/item/trim_glow.json";

	private static JsonObject source() {
		try (Reader reader = new InputStreamReader(DynamicLightGameTests.class.getResourceAsStream(SOURCE), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(reader).getAsJsonObject();
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	@GameTest
	public void glowLightMatchesOnlyGlowingTrims(GameTestHelper helper) {
		var registries = helper.getLevel().registryAccess();
		ItemPredicate match = ItemPredicate.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), source().get("match")).getOrThrow();
		var pattern = registries.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.COAST);
		var material = registries.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD);
		PaletteSource palette = new PaletteSource.Ref(material.value().paletteId());

		ItemStack glowing = new ItemStack(Items.IRON_CHESTPLATE);
		glowing.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(new PatternSource.Vanilla(pattern), palette, Optional.empty(), true));
		ItemStack dull = new ItemStack(Items.IRON_CHESTPLATE);
		dull.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern, palette, Optional.empty()));
		ItemStack vanilla = new ItemStack(Items.IRON_CHESTPLATE);
		vanilla.set(DataComponents.TRIM, new ArmorTrim(material, pattern));

		helper.assertTrue(match.test(glowing), Component.literal("a glowing trim should give light"));
		helper.assertTrue(!match.test(dull), Component.literal("a trim with glow off should not give light"));
		helper.assertTrue(!match.test(new ItemStack(Items.IRON_CHESTPLATE)), Component.literal("untrimmed armor should not give light"));
		helper.assertTrue(!match.test(vanilla), Component.literal("a vanilla trim should not give light"));
		helper.assertTrue(source().get("luminance").getAsInt() == 7, Component.literal("the light level should be 7"));
		helper.succeed();
	}
}
