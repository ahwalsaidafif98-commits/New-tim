package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.recipe.DustTrimRecipe;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

public class SmithingGameTests {
	private static DustComposition goldDiamond() {
		return DustComposition.create(Map.of(TrimMaterials.GOLD, 630, TrimMaterials.DIAMOND, 210)).getOrThrow();
	}

	private static ItemStack dust(DustComposition composition) {
		ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		stack.set(TrimsGaloreComponents.DUST.get(), composition);
		return stack;
	}

	private static Holder<TrimPattern> pattern(RegistryAccess access, ResourceKey<TrimPattern> key) {
		return access.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(key);
	}

	private static Holder<TrimMaterial> material(RegistryAccess access, ResourceKey<TrimMaterial> key) {
		return access.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(key);
	}

	private static ItemStack template() {
		return new ItemStack(Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE);
	}

	private static SmithingMenu menu(GameTestHelper helper, ServerPlayer player, ItemStack template, ItemStack base, ItemStack addition) {
		SmithingMenu menu = new SmithingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		menu.getSlot(SmithingMenu.TEMPLATE_SLOT).set(template);
		menu.getSlot(SmithingMenu.BASE_SLOT).set(base);
		menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(addition);
		menu.slotsChanged(menu.getSlot(SmithingMenu.BASE_SLOT).container);
		return menu;
	}

	private static ItemStack dustTrimmed(GameTestHelper helper, DustComposition composition) {
		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		armor.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(
			pattern(helper.getLevel().registryAccess(), TrimPatterns.BOLT), new PaletteSource.Blend(composition), Optional.empty()));
		return armor;
	}

	@GameTest
	public void smithingDustGivesBlendTrim(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		SmithingMenu menu = menu(helper, player, template(), new ItemStack(Items.DIAMOND_CHESTPLATE), dust(goldDiamond()));
		ItemStack result = menu.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(!result.isEmpty(), "no smithing result for dust");
		TrimsGaloreTrim trim = result.get(TrimsGaloreComponents.TRIM.get());
		helper.assertTrue(trim != null, "result has no trimsgalore:trim");
		helper.assertTrue(trim.palette().equals(new PaletteSource.Blend(goldDiamond())), "palette was " + trim.palette());
		helper.assertTrue(trim.pattern() instanceof PatternSource.Vanilla v && v.pattern().is(TrimPatterns.BOLT), "pattern was " + trim.pattern());
		helper.assertTrue(trim.style().isEmpty(), "style was " + trim.style());
		helper.assertTrue(!result.has(DataComponents.TRIM), "result still has minecraft:trim");
		helper.succeed();
	}

	@GameTest
	public void smithingDustRemovesStaleVanillaTrim(GameTestHelper helper) {
		RegistryAccess access = helper.getLevel().registryAccess();
		ItemStack armor = new ItemStack(Items.IRON_CHESTPLATE);
		armor.set(DataComponents.TRIM, new ArmorTrim(material(access, TrimMaterials.GOLD), pattern(access, TrimPatterns.BOLT)));
		ItemStack result = DustTrimRecipe.applyDust(armor, dust(goldDiamond()), pattern(access, TrimPatterns.BOLT));
		helper.assertTrue(result.has(TrimsGaloreComponents.TRIM.get()) && !result.has(DataComponents.TRIM), "stale vanilla trim kept");
		helper.succeed();
	}

	@GameTest
	public void takingResultConsumesOneDustAndOneTemplate(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		SmithingMenu menu = menu(helper, player, template().copyWithCount(3), new ItemStack(Items.IRON_CHESTPLATE),
			dust(goldDiamond()).copyWithCount(5));
		menu.clicked(SmithingMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
		ItemStack crafted = menu.getCarried();
		helper.assertTrue(crafted.has(TrimsGaloreComponents.TRIM.get()), "crafted " + crafted);
		int dust = menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).getItem().getCount();
		int templates = menu.getSlot(SmithingMenu.TEMPLATE_SLOT).getItem().getCount();
		helper.assertTrue(dust == 4, "dust left: " + dust);
		helper.assertTrue(templates == 2, "templates left: " + templates);
		helper.assertTrue(menu.getSlot(SmithingMenu.BASE_SLOT).getItem().isEmpty(), "base not consumed");
		helper.succeed();
	}

	@GameTest
	public void dustWithoutComponentIsRejected(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		SmithingMenu menu = menu(helper, player, template(), new ItemStack(Items.IRON_CHESTPLATE),
			new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get()));
		helper.assertTrue(menu.getSlot(SmithingMenu.RESULT_SLOT).getItem().isEmpty(), "result for dust with no composition");
		helper.succeed();
	}

	@GameTest
	public void identicalDustTrimIsRejected(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		SmithingMenu menu = menu(helper, player, template(), dustTrimmed(helper, goldDiamond()), dust(goldDiamond()));
		helper.assertTrue(menu.getSlot(SmithingMenu.RESULT_SLOT).getItem().isEmpty(), "identical trim produced a result");
		SmithingMenu different = menu(helper, player, template(), dustTrimmed(helper, goldDiamond()),
			dust(DustComposition.of(TrimMaterials.GOLD)));
		helper.assertTrue(!different.getSlot(SmithingMenu.RESULT_SLOT).getItem().isEmpty(), "different composition rejected");
		helper.succeed();
	}

	@GameTest
	public void vanillaTrimDropsDustTrim(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		SmithingMenu menu = menu(helper, player, template(), dustTrimmed(helper, goldDiamond()), new ItemStack(Items.GOLD_INGOT));
		ItemStack result = menu.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(!result.isEmpty(), "no vanilla result");
		ArmorTrim trim = result.get(DataComponents.TRIM);
		helper.assertTrue(trim != null && trim.material().is(TrimMaterials.GOLD), "vanilla trim: " + trim);
		helper.assertTrue(!result.has(TrimsGaloreComponents.TRIM.get()), "dust trim lingered");
		helper.succeed();
	}

	@GameTest
	public void everyPatternHasDustRecipe(GameTestHelper helper) {
		Set<ResourceKey<TrimPattern>> covered = new HashSet<>();
		for (RecipeHolder<?> holder : helper.getLevel().recipeAccess().getRecipes()) {
			if (holder.value() instanceof DustTrimRecipe recipe) {
				recipe.pattern().unwrapKey().ifPresent(covered::add);
			}
		}
		helper.getLevel().registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).listElementIds().forEach(key ->
			helper.assertTrue(covered.contains(key), "no smithing_dust_trim recipe for " + key.identifier()));
		helper.succeed();
	}

	@GameTest
	public void dustTrimTooltipListsPatternAndMaterials(GameTestHelper helper) {
		ItemStack armor = dustTrimmed(helper, goldDiamond());
		List<Component> lines = armor.getTooltipLines(Item.TooltipContext.of(helper.getLevel()), null, TooltipFlag.NORMAL);
		String text = String.join("\n", lines.stream().map(Component::getString).toList());
		helper.assertTrue(text.contains("Upgrade:"), "no header in:\n" + text);
		helper.assertTrue(text.contains("Bolt"), "no pattern name in:\n" + text);
		helper.assertTrue(text.contains("75% ") && text.contains("Gold"), "no gold line in:\n" + text);
		helper.assertTrue(text.contains("25% ") && text.contains("Diamond"), "no diamond line in:\n" + text);
		helper.succeed();
	}
}
