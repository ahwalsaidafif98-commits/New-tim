package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.grindstone.ShardRules;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.Objects;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/** Grindstone trim removal and trim shards: vanilla and custom trims, enchantments, untrimmed items, merging. */
public class GrindstoneGameTests {
	private static ItemStack vanillaTrimmed(GameTestHelper helper, ItemStack stack) {
		var access = helper.getLevel().registryAccess();
		Holder<TrimMaterial> gold = access.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD);
		Holder<TrimPattern> sentry = access.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY);
		stack.set(DataComponents.TRIM, new ArmorTrim(gold, sentry));
		return stack;
	}

	private static ItemStack customTrimmed(GameTestHelper helper, ItemStack stack, boolean design, boolean styled, boolean glow) {
		var access = helper.getLevel().registryAccess();
		PatternSource pattern = design
			? new PatternSource.Design(TrimDesign.of(Cells.empty().with(22, 24, Cells.DRAWN), Cells.empty()))
			: new PatternSource.Vanilla(access.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.BOLT));
		Optional<Holder<TrimStyle>> style = styled
			? Optional.of(access.lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id("slime"))))
			: Optional.empty();
		PaletteSource palette = new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD));
		stack.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(pattern, palette, style, glow));
		return stack;
	}

	private static GrindstoneMenu menu(GameTestHelper helper, ServerPlayer player, ItemStack first, ItemStack second) {
		GrindstoneMenu menu = new GrindstoneMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		menu.getSlot(GrindstoneMenu.INPUT_SLOT).set(first);
		menu.getSlot(GrindstoneMenu.ADDITIONAL_SLOT).set(second);
		return menu;
	}

	private static ItemStack enchanted(GameTestHelper helper, ItemStack stack) {
		var enchantments = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		Holder<Enchantment> protection = enchantments.getOrThrow(Enchantments.PROTECTION);
		Holder<Enchantment> binding = enchantments.getOrThrow(Enchantments.BINDING_CURSE);
		stack.enchant(protection, 2);
		stack.enchant(binding, 1);
		return stack;
	}

	private static int shards(ServerPlayer player) {
		return player.getInventory().countItem(TrimsGaloreItems.TRIM_SHARDS.get());
	}

	private static boolean trimless(ItemStack stack) {
		return !stack.has(DataComponents.TRIM) && !stack.has(TrimsGaloreComponents.TRIM.get());
	}

	@GameTest
	public void vanillaTrimmedPieceComesOutPlainWithOneShards(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		GrindstoneMenu menu = menu(helper, player, vanillaTrimmed(helper, new ItemStack(Items.IRON_CHESTPLATE)), ItemStack.EMPTY);
		ItemStack result = menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem();
		helper.assertTrue(result.is(Items.IRON_CHESTPLATE) && trimless(result), "result was " + result);
		helper.assertTrue(shards(player) == 0, "shards before taking");
		menu.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(menu.getCarried().is(Items.IRON_CHESTPLATE) && trimless(menu.getCarried()), "took " + menu.getCarried());
		helper.assertTrue(shards(player) == 1, "shards " + shards(player));
		helper.assertTrue(menu.getSlot(GrindstoneMenu.INPUT_SLOT).getItem().isEmpty(), "input was kept");
		helper.succeed();
	}

	@GameTest
	public void styledGlowingDesignPieceGivesTwoShards(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		ItemStack piece = customTrimmed(helper, new ItemStack(Items.DIAMOND_CHESTPLATE), true, true, true);
		GrindstoneMenu menu = menu(helper, player, ItemStack.EMPTY, piece); // either input slot works
		helper.assertTrue(trimless(menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem()), "trim kept: " + menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem());
		menu.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.QUICK_MOVE, player);
		helper.assertTrue(shards(player) == 2, "shards " + shards(player));
		helper.assertTrue(player.getInventory().countItem(Items.DIAMOND_CHESTPLATE) == 1, "piece not moved to the inventory");
		helper.succeed();
	}

	@GameTest
	public void onlyADesignAddsAShardStyleAndGlowDoNot(GameTestHelper helper) {
		boolean[][] flags = {{false, false, false}, {false, true, false}, {false, false, true}, {true, false, false}, {true, true, false}};
		int[] expected = {1, 1, 1, 2, 2};
		for (int i = 0; i < flags.length; i++) {
			ServerPlayer player = Knows.player(helper, 0);
			ItemStack piece = customTrimmed(helper, new ItemStack(Items.GOLDEN_HELMET), flags[i][0], flags[i][1], flags[i][2]);
			menu(helper, player, piece, ItemStack.EMPTY).clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
			helper.assertTrue(shards(player) == expected[i], "case " + i + " gave " + shards(player));
		}
		helper.succeed();
	}

	@GameTest
	public void enchantedTrimmedPieceTakesTwoGrinds(GameTestHelper helper) {
		var enchantments = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		for (boolean custom : new boolean[] {false, true}) {
			ServerPlayer player = Knows.player(helper, 0);
			ItemStack piece = new ItemStack(Items.DIAMOND_CHESTPLATE);
			piece.enchant(enchantments.getOrThrow(Enchantments.PROTECTION), 2);
			piece = custom ? customTrimmed(helper, piece, false, false, false) : vanillaTrimmed(helper, piece);

			GrindstoneMenu first = menu(helper, player, piece.copy(), ItemStack.EMPTY);
			first.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
			ItemStack once = first.getCarried().copy();
			helper.assertTrue(once.is(Items.DIAMOND_CHESTPLATE) && once.getEnchantments().isEmpty(),
				"custom=" + custom + " first grind gave " + once);
			helper.assertTrue(Objects.equals(once.get(DataComponents.TRIM), piece.get(DataComponents.TRIM))
				&& Objects.equals(once.get(TrimsGaloreComponents.TRIM.get()), piece.get(TrimsGaloreComponents.TRIM.get())),
				"custom=" + custom + " first grind changed the trim: " + once);
			helper.assertTrue(shards(player) == 0, "custom=" + custom + " first grind shards " + shards(player));

			GrindstoneMenu second = menu(helper, player, once, ItemStack.EMPTY);
			second.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
			ItemStack twice = second.getCarried();
			helper.assertTrue(twice.is(Items.DIAMOND_CHESTPLATE) && trimless(twice), "custom=" + custom + " second grind gave " + twice);
			helper.assertTrue(shards(player) == 1, "custom=" + custom + " second grind shards " + shards(player));
		}
		helper.succeed();
	}

	@GameTest
	public void cursedAndEnchantedTrimmedPieceKeepsCurseAndTrimOnFirstGrind(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		ItemStack untrimmed = enchanted(helper, new ItemStack(Items.DIAMOND_CHESTPLATE));
		ItemStack vanilla = menu(helper, player, untrimmed.copy(), ItemStack.EMPTY).getSlot(GrindstoneMenu.RESULT_SLOT).getItem().copy();
		GrindstoneMenu menu = menu(helper, player, vanillaTrimmed(helper, untrimmed.copy()), ItemStack.EMPTY);
		ItemStack result = menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem();
		helper.assertTrue(ItemStack.isSameItemSameComponents(result, vanillaTrimmed(helper, vanilla.copy())),
			"result differs from vanilla's disenchant plus the trim: " + result);
		ItemEnchantments kept = result.get(DataComponents.ENCHANTMENTS);
		helper.assertTrue(kept != null && kept.size() == 1, "enchantments " + kept);
		menu.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(shards(player) == 0, "shards " + shards(player));
		helper.succeed();
	}

	@GameTest
	public void curseOnlyTrimmedPieceLosesTrimInOneGrind(GameTestHelper helper) {
		var enchantments = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		ServerPlayer player = Knows.player(helper, 0);
		ItemStack piece = vanillaTrimmed(helper, new ItemStack(Items.DIAMOND_CHESTPLATE));
		piece.enchant(enchantments.getOrThrow(Enchantments.BINDING_CURSE), 1);
		GrindstoneMenu menu = menu(helper, player, piece, ItemStack.EMPTY);
		menu.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
		ItemStack result = menu.getCarried();
		helper.assertTrue(result.is(Items.DIAMOND_CHESTPLATE) && trimless(result), "result was " + result);
		helper.assertTrue(result.getEnchantments().size() == 1, "curse lost: " + result.getEnchantments());
		helper.assertTrue(shards(player) == 1, "shards " + shards(player));
		helper.succeed();
	}

	@GameTest
	public void untrimmedItemsBehaveAsVanilla(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		GrindstoneMenu plain = menu(helper, player, new ItemStack(Items.IRON_CHESTPLATE), ItemStack.EMPTY);
		helper.assertTrue(plain.getSlot(GrindstoneMenu.RESULT_SLOT).getItem().isEmpty(), "plain armor has a result");

		GrindstoneMenu disenchant = menu(helper, player, enchanted(helper, new ItemStack(Items.IRON_CHESTPLATE)), ItemStack.EMPTY);
		ItemStack result = disenchant.getSlot(GrindstoneMenu.RESULT_SLOT).getItem();
		helper.assertTrue(result.is(Items.IRON_CHESTPLATE) && result.get(DataComponents.ENCHANTMENTS).size() == 1, "disenchant gave " + result);
		disenchant.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(shards(player) == 0, "shards for an untrimmed item: " + shards(player));
		helper.succeed();
	}

	@GameTest
	public void mergingTwoPiecesIsVanillaAndGivesNoShards(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		ItemStack a = vanillaTrimmed(helper, new ItemStack(Items.IRON_CHESTPLATE));
		a.setDamageValue(100);
		ItemStack b = new ItemStack(Items.IRON_CHESTPLATE);
		b.setDamageValue(100);
		GrindstoneMenu menu = menu(helper, player, a, b);
		ItemStack result = menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem();
		helper.assertTrue(result.is(Items.IRON_CHESTPLATE) && result.has(DataComponents.TRIM), "merge changed: " + result);
		menu.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(shards(player) == 0, "shards for a merge: " + shards(player));
		helper.succeed();
	}

	// ---- lone trim templates ----

	/** A menu filled the way vanilla's click does: only items the slot's mayPlace accepts end up in it. */
	private static GrindstoneMenu placed(GameTestHelper helper, ServerPlayer player, ItemStack first, ItemStack second) {
		GrindstoneMenu menu = new GrindstoneMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		ItemStack[] items = {first, second};
		for (int i = 0; i < 2; i++) {
			if (!items[i].isEmpty()) {
				helper.assertTrue(menu.getSlot(i).mayPlace(items[i]), "slot " + i + " refused " + items[i]);
				menu.getSlot(i).set(items[i]);
			}
		}
		return menu;
	}

	private static ItemStack template(int count) {
		return new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE, count);
	}

	private static ItemStack written(int count) {
		ItemStack stack = new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get(), count);
		stack.set(TrimsGaloreComponents.DESIGN.get(), TrimDesign.of(Cells.empty().with(22, 24, Cells.DRAWN), Cells.empty()));
		return stack;
	}

	private static ItemStack resultOf(GrindstoneMenu menu) {
		return menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem();
	}

	private static void assertShards(GameTestHelper helper, ItemStack result, int count) {
		helper.assertTrue(result.is(TrimsGaloreItems.TRIM_SHARDS.get()) && result.getCount() == count, "expected " + count + " shards, got " + result);
	}

	@GameTest
	public void loneTemplateGrindsToOneShardAndIsUsedUp(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		player.setGameMode(GameType.SURVIVAL);
		player.getAdvancements().reload(helper.getLevel().getServer().getAdvancements());
		AdvancementHolder essence = helper.getLevel().getServer().getAdvancements().get(TrimsGalore.id("essence"));
		helper.assertTrue(essence != null && !player.getAdvancements().getOrStartProgress(essence).isDone(), "essence already done");
		GrindstoneMenu menu = placed(helper, player, template(1), ItemStack.EMPTY);
		assertShards(helper, resultOf(menu), 1);
		menu.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
		assertShards(helper, menu.getCarried(), 1);
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && menu.getSlot(1).getItem().isEmpty(), "inputs kept");
		helper.assertTrue(player.getAdvancements().getOrStartProgress(essence).isDone(), "essence not granted");
		helper.succeed();
	}

	@GameTest
	public void blankGivesOneAndWrittenWithDesignGivesTwo(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		assertShards(helper, resultOf(placed(helper, player, new ItemStack(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()), ItemStack.EMPTY)), 1);
		assertShards(helper, resultOf(placed(helper, player, ItemStack.EMPTY, written(1))), 2);
		assertShards(helper, resultOf(placed(helper, player, new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()), ItemStack.EMPTY)), 1);
		helper.succeed();
	}

	@GameTest
	public void stackedTemplatesScaleAndRulesAreRespected(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		assertShards(helper, resultOf(placed(helper, player, template(5), ItemStack.EMPTY)), 5);
		ShardRules defaults = ShardRules.current();
		try {
			ShardRules.setCurrentForTest(new ShardRules(1, 1, 20));
			helper.assertTrue(resultOf(placed(helper, player, template(4), ItemStack.EMPTY)).isEmpty(), "80 shards must not grind");
		} finally {
			ShardRules.setCurrentForTest(defaults);
		}
		helper.succeed();
	}

	@GameTest
	public void thirtyThreeWrittenTemplatesGrindToNothing(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		helper.assertTrue(resultOf(placed(helper, player, written(33), ItemStack.EMPTY)).isEmpty(), "66 shards must not grind");
		assertShards(helper, resultOf(placed(helper, player, written(32), ItemStack.EMPTY)), 64);
		helper.succeed();
	}

	@GameTest
	public void twoTemplatesOrATemplateAndAnItemGiveNothing(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		helper.assertTrue(resultOf(placed(helper, player, template(1), template(1))).isEmpty(), "same templates");
		helper.assertTrue(resultOf(placed(helper, player, template(1), new ItemStack(Items.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE))).isEmpty(), "different templates");
		helper.assertTrue(resultOf(menu(helper, player, template(1), new ItemStack(Items.DIAMOND_SWORD))).isEmpty(), "template + sword");
		helper.succeed();
	}

	@GameTest
	public void inputSlotsTakeTemplatesButNotNetheriteUpgrade(GameTestHelper helper) {
		GrindstoneMenu menu = new GrindstoneMenu(1, Knows.player(helper, 0).getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		for (int i = 0; i < 2; i++) {
			helper.assertTrue(!menu.getSlot(i).mayPlace(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE)), "slot " + i + " took the upgrade");
			helper.assertTrue(menu.getSlot(i).mayPlace(template(1)), "slot " + i + " refused a template");
		}
		helper.succeed();
	}

	@GameTest
	public void shiftClickingTemplateShardsMovesThemAndTakesNoXp(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		int xp = player.totalExperience;
		GrindstoneMenu menu = placed(helper, player, template(3), ItemStack.EMPTY);
		menu.quickMoveStack(player, GrindstoneMenu.RESULT_SLOT);
		helper.assertTrue(shards(player) == 3, "shards " + shards(player));
		helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && menu.getSlot(1).getItem().isEmpty(), "inputs kept");
		helper.assertTrue(player.totalExperience == xp, "xp changed " + xp + " -> " + player.totalExperience);
		helper.succeed();
	}
}
