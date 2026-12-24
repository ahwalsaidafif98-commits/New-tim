package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.config.TrimsGaloreConfig;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeGate;
import io.github.mackle449.trimsgalore.mortar.MortarBlockEntity;
import io.github.mackle449.trimsgalore.mortar.MortarRules;
import io.github.mackle449.trimsgalore.mortar.Mortars;
import io.github.mackle449.trimsgalore.station.TrimmingStationMenu;
import io.github.mackle449.trimsgalore.station.TrimmingStations;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import io.github.mackle449.trimsgalore.tuner.DustTunerMenu;
import io.github.mackle449.trimsgalore.tuner.DustTuners;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.level.block.Blocks;

/** The knowledge slice: recording templates, the block gates, the ungated recipes and the config switch. */
public class KnowledgeGameTests {
	private static final List<Item> TEMPLATES = List.of(
		Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE, Items.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE, Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE,
		Items.WILD_ARMOR_TRIM_SMITHING_TEMPLATE, Items.WARD_ARMOR_TRIM_SMITHING_TEMPLATE, Items.EYE_ARMOR_TRIM_SMITHING_TEMPLATE,
		Items.VEX_ARMOR_TRIM_SMITHING_TEMPLATE, Items.TIDE_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SNOUT_ARMOR_TRIM_SMITHING_TEMPLATE,
		Items.RIB_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SPIRE_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE,
		Items.RAISER_ARMOR_TRIM_SMITHING_TEMPLATE, Items.HOST_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SHAPER_ARMOR_TRIM_SMITHING_TEMPLATE,
		Items.WAYFINDER_ARMOR_TRIM_SMITHING_TEMPLATE, Items.FLOW_ARMOR_TRIM_SMITHING_TEMPLATE, Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE);

	private static CraftingMenu menu(GameTestHelper helper, ServerPlayer player) {
		return new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
	}

	private static ItemStack resultOf(CraftingMenu menu, ItemStack... grid) {
		for (int i = 0; i < grid.length; i++) {
			var slot = menu.getInputGridSlots().get(i);
			slot.container.setItem(slot.getContainerSlot(), grid[i]);
		}
		menu.slotsChanged(menu.getInputGridSlots().get(0).container);
		return menu.getSlot(CraftingMenu.RESULT_SLOT).getItem();
	}

	/** Crafts from a 3x3 grid of items (row-major; null = empty) and returns the result slot's item. */
	private static ItemStack craft(GameTestHelper helper, ServerPlayer player, Item... grid) {
		ItemStack[] stacks = new ItemStack[grid.length];
		for (int i = 0; i < grid.length; i++) {
			stacks[i] = grid[i] == null ? ItemStack.EMPTY : new ItemStack(grid[i]);
		}
		return resultOf(menu(helper, player), stacks);
	}

	private static ItemStack goldDust() {
		ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		dust.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(TrimMaterials.GOLD));
		return dust;
	}

	private static Holder<TrimStyle> style(GameTestHelper helper, String path) {
		return helper.getLevel().registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(path)));
	}

	@GameTest
	public void pickingUpATemplateRecordsItOnce(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		helper.assertTrue(Knowledge.level(player) == 0, "starts at 0");
		player.getInventory().add(new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE));
		helper.assertTrue(Knowledge.scan(player) == 1 && Knowledge.level(player) == 1, "first scan: " + Knowledge.level(player));
		helper.assertTrue(Knowledge.scan(player) == 0 && Knowledge.level(player) == 1, "second scan double counted");
		player.getInventory().add(new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE));
		player.getInventory().add(new ItemStack(Items.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE));
		Knowledge.scan(player);
		helper.assertTrue(Knowledge.level(player) == 2, "second pattern: " + Knowledge.level(player));
		helper.assertTrue(player.getInventory().countItem(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE) == 2, "template was consumed");
		helper.succeed();
	}

	@GameTest
	public void creativePlayersHaveFullKnowledge(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		helper.assertTrue(!Knowledge.has(player, 1), "survival at 0 is gated");
		player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
		helper.assertTrue(Knowledge.level(player) == 0 && Knowledge.has(player, 18), "creative passes every gate, stored level unchanged");
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, TrimmingStations.BLOCK.get());
		helper.useBlock(pos, player);
		helper.assertTrue(player.containerMenu instanceof TrimmingStationMenu, "creative opens the station at knowledge 0");
		helper.succeed();
	}

	@GameTest
	public void stationRefusesBelowLevelNine(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, TrimmingStations.BLOCK.get());
		ServerPlayer low = Knows.player(helper, 8);
		helper.useBlock(pos, low);
		helper.assertTrue(!(low.containerMenu instanceof TrimmingStationMenu), "opened at 8");
		ServerPlayer enough = Knows.player(helper, 9);
		helper.useBlock(pos, enough);
		helper.assertTrue(enough.containerMenu instanceof TrimmingStationMenu, "did not open at 9");
		helper.succeed();
	}

	@GameTest
	public void blankTemplateCraftsFromAnyTemplate(GameTestHelper helper) {
		Item o = Items.CRYING_OBSIDIAN;
		for (Item template : TEMPLATES) {
			ItemStack out = craft(helper, Knows.player(helper, 0), null, o, null, o, template, o, null, o, null);
			helper.assertTrue(out.is(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()) && out.getCount() == 1, template + " gave " + out);
		}
		helper.assertTrue(craft(helper, Knows.player(helper, 100), o, o, o, o, TEMPLATES.getFirst(), o, o, o, o).isEmpty(), "filled corners still matched");
		helper.succeed();
	}

	@GameTest
	public void theStationCraftsAtLevelZero(GameTestHelper helper) {
		Item s = TrimsGaloreItems.TRIM_SHARDS.get();
		Item t = TEMPLATES.getFirst();
		ItemStack out = craft(helper, Knows.player(helper, 0), s, t, s, t, Items.SMITHING_TABLE, t, s, t, s);
		helper.assertTrue(out.is(TrimmingStations.BLOCK.get().asItem()), "gave " + out);
		helper.succeed();
	}

	@GameTest
	public void writtenTemplatesCopyAtLevelZero(GameTestHelper helper) {
		ItemStack d = new ItemStack(Items.DIAMOND);
		ItemStack out = resultOf(menu(helper, Knows.player(helper, 0)), d.copy(), written(), d.copy(), d.copy(),
			new ItemStack(Items.CRYING_OBSIDIAN), d.copy(), d.copy(), d.copy(), d.copy());
		helper.assertTrue(out.is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()) && out.getCount() == 2, "gave " + out);
		helper.succeed();
	}

	@GameTest
	public void mortarCraftsFromDeepslateCobblestoneAndBlackstone(GameTestHelper helper) {
		for (Item stone : List.of(Items.DEEPSLATE, Items.COBBLED_DEEPSLATE, Items.COBBLESTONE, Items.BLACKSTONE)) {
			ItemStack out = craft(helper, Knows.player(helper, 0), null, Items.FLINT, null, stone, Items.BOWL, stone, stone, stone, stone);
			helper.assertTrue(out.is(TrimsGaloreItems.MORTAR_AND_PESTLE.get()), stone + " gave " + out);
		}
		ItemStack mixed = craft(helper, Knows.player(helper, 0), null, Items.FLINT, null, Items.STONE, Items.BOWL, Items.STONE,
			Items.STONE, Items.STONE, Items.STONE);
		helper.assertTrue(mixed.isEmpty(), "plain stone crafts a mortar");
		helper.succeed();
	}

	private static ItemStack written() {
		ItemStack written = new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get());
		written.set(TrimsGaloreComponents.DESIGN.get(), new TrimDesign(Optional.of("Test"),
			Cells.empty().with(22, 24, Cells.DRAWN), Cells.empty()));
		return written;
	}

	private static ItemStack styledDust(GameTestHelper helper, String style) {
		ItemStack dust = goldDust();
		dust.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style(helper, style)));
		return dust;
	}

	private static ItemStack smith(GameTestHelper helper, ServerPlayer player, ItemStack template, ItemStack dust) {
		SmithingMenu menu = new SmithingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		menu.getSlot(SmithingMenu.TEMPLATE_SLOT).set(template);
		menu.getSlot(SmithingMenu.BASE_SLOT).set(new ItemStack(Items.IRON_CHESTPLATE));
		menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(dust);
		menu.slotsChanged(menu.getSlot(SmithingMenu.BASE_SLOT).container);
		return menu.getSlot(SmithingMenu.RESULT_SLOT).getItem();
	}

	@GameTest
	public void smithingIsNeverGated(GameTestHelper helper) {
		for (ItemStack template : List.of(new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE), written())) {
			TrimsGaloreTrim trim = smith(helper, Knows.player(helper, 0), template, styledDust(helper, "voided")).get(TrimsGaloreComponents.TRIM.get());
			helper.assertTrue(trim != null && trim.style().isPresent(), template + " + voided dust refused at 0: " + trim);
		}
		helper.succeed();
	}

	@GameTest
	public void crafterCraftsAnyRecipe(GameTestHelper helper) {
		ItemStack o = new ItemStack(Items.CRYING_OBSIDIAN);
		var blank = net.minecraft.world.level.block.CrafterBlock.getPotentialResults(helper.getLevel(), net.minecraft.world.item.crafting.CraftingInput.of(3, 3,
			List.of(ItemStack.EMPTY, o, ItemStack.EMPTY, o, new ItemStack(TEMPLATES.getFirst()), o, ItemStack.EMPTY, o, ItemStack.EMPTY)));
		helper.assertTrue(blank.isPresent(), "the blank template did not autocraft");
		helper.succeed();
	}

	@GameTest
	public void tunerRefusesBelowLevelTen(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, DustTuners.BLOCK.get());
		ServerPlayer low = Knows.player(helper, 9);
		helper.useBlock(pos, low);
		helper.assertTrue(!(low.containerMenu instanceof DustTunerMenu), "opened at 9");
		ServerPlayer enough = Knows.player(helper, 10);
		helper.useBlock(pos, enough);
		helper.assertTrue(enough.containerMenu instanceof DustTunerMenu, "did not open at 10");
		helper.succeed();
	}

	/** The mortar's verdict on gold dust + {@code additive} for {@code player}. */
	private static MortarRules.Result mortar(GameTestHelper helper, ServerPlayer player, Item additive) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, Mortars.BLOCK.get());
		MortarBlockEntity mortar = helper.getBlockEntity(pos, MortarBlockEntity.class);
		mortar.insert(goldDust(), player);
		mortar.insert(new ItemStack(additive), player);
		MortarRules.Result result = mortar.result(player);
		helper.setBlock(pos, Blocks.AIR);
		return result;
	}

	/** Every gate in one synchronous test: the flag is restored before any other test can run. */
	@GameTest
	public void everyGatePassesWhenKnowledgeIsNotRequired(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		helper.assertTrue(mortar(helper, player, Items.SLIME_BALL) instanceof MortarRules.Result.Refused, "styled dust at 0 with the flag on");
		TrimsGaloreConfig.setRequireKnowledge(false);
		try {
			helper.assertTrue(mortar(helper, player, Items.SLIME_BALL) instanceof MortarRules.Result.Ok, "styled dust refused");
			helper.assertTrue(mortar(helper, player, Items.GLOW_INK_SAC) instanceof MortarRules.Result.Ok, "glow dust refused");
			helper.assertTrue(KnowledgeGate.allow(player, KnowledgeGate.dustLevel(styledDust(helper, "voided"))), "tuner's styled dust refused");
			BlockPos station = new BlockPos(1, 2, 3);
			helper.setBlock(station, TrimmingStations.BLOCK.get());
			helper.useBlock(station, player);
			helper.assertTrue(player.containerMenu instanceof TrimmingStationMenu, "station did not open");
			BlockPos tuner = new BlockPos(3, 2, 1);
			helper.setBlock(tuner, DustTuners.BLOCK.get());
			helper.useBlock(tuner, player);
			helper.assertTrue(player.containerMenu instanceof DustTunerMenu, "tuner did not open");
			player.getInventory().add(new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE));
			Knowledge.scan(player);
			helper.assertTrue(Knowledge.level(player) == 1, "knowledge is no longer counted");
		} finally {
			TrimsGaloreConfig.setRequireKnowledge(true);
		}
		helper.assertTrue(!Knowledge.has(player, 2), "the gate stayed off");
		helper.succeed();
	}
}
