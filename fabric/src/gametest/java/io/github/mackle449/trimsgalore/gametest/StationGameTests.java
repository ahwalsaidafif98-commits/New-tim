package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.station.DesignWriter;
import io.github.mackle449.trimsgalore.station.DesignWriter.Result;
import io.github.mackle449.trimsgalore.station.TrimmingStationMenu;
import io.github.mackle449.trimsgalore.station.TrimmingStations;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.platform.Services;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Phase 4 step 3: the trimming station menu and the server side of Write ({@link DesignWriter}). */
public class StationGameTests {
	private static TrimDesign design() {
		Cells l1 = Cells.empty().with(22, 24, Cells.DRAWN).with(12, 10, Cells.pinned(3));
		return new TrimDesign(Optional.of("Station"), l1, Cells.empty());
	}

	private static TrimDesign edited() {
		return new TrimDesign(Optional.of("Edited"), design().layer1().with(23, 24, Cells.DRAWN), Cells.empty());
	}

	/** A well-formed object whose cells fail validation (value 10 fits 4 bits but is not a cell value). */
	private static TrimDesign malformed() {
		return new TrimDesign(Optional.empty(), Cells.empty().with(22, 24, Cells.DRAWN).with(12, 10, 10), Cells.empty());
	}

	private static ItemStack blank(int count) {
		return new ItemStack(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get(), count);
	}

	private static ItemStack written() {
		ItemStack stack = new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get());
		stack.set(TrimsGaloreComponents.DESIGN.get(), design());
		return stack;
	}

	/** Opens a station menu for the player the way the block would (server side). */
	private static TrimmingStationMenu open(GameTestHelper helper, ServerPlayer player, ItemStack input) {
		TrimmingStationMenu menu = new TrimmingStationMenu(1, player.getInventory(),
			ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		player.containerMenu = menu;
		menu.getSlot(TrimmingStationMenu.INPUT_SLOT).set(input);
		return menu;
	}

	private static int count(ServerPlayer player, net.minecraft.world.item.Item item) {
		int total = 0;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(item)) {
				total += stack.getCount();
			}
		}
		return total;
	}

	@GameTest
	public void writeFromBlankConsumesOneBlankAndOutputsTheDesign(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, blank(3));
		helper.assertTrue(DesignWriter.handle(player, design(), 100) == Result.WRITTEN, "write was not accepted");
		helper.assertTrue(menu.getInput().is(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()) && menu.getInput().getCount() == 2,
			"blanks left: " + menu.getInput());
		ItemStack out = menu.getOutput();
		helper.assertTrue(out.is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()) && out.getCount() == 1, "output was " + out);
		helper.assertTrue(design().equals(out.get(TrimsGaloreComponents.DESIGN.get())), "output design differs");
		// The output is take-only: nothing can be placed in it.
		helper.assertTrue(!menu.getSlot(TrimmingStationMenu.OUTPUT_SLOT).mayPlace(written()), "output accepted an item");
		helper.succeed();
	}

	@GameTest
	public void menuOpensThroughService(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos pos = new BlockPos(1, 1, 1);
		helper.setBlock(pos, TrimmingStations.BLOCK.get());
		BlockPos abs = helper.absolutePos(pos);
		Services.MENUS.open(player, helper.getLevel().getBlockState(abs).getMenuProvider(helper.getLevel(), abs));
		helper.assertTrue(player.containerMenu.getType() == TrimmingStations.MENU.get(), "opened " + player.containerMenu.getType());
		helper.succeed();
	}

	@GameTest
	public void writeUsesTheLastBlank(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, blank(1));
		helper.assertTrue(DesignWriter.handle(player, design(), 100) == Result.WRITTEN, "write was not accepted");
		helper.assertTrue(menu.getInput().isEmpty(), "input should be empty, was " + menu.getInput());
		helper.assertTrue(menu.getOutput().has(TrimsGaloreComponents.DESIGN.get()), "output has no design");
		helper.succeed();
	}

	@GameTest
	public void writtenTemplateIsTitledByNameAndGlints(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		TrimmingStationMenu menu = open(helper, player, blank(2));
		TrimDesign named = new TrimDesign(Optional.of("  Sunburst\u00a7 "), design().layer1(), Cells.empty());
		helper.assertTrue(DesignWriter.handle(player, named, 100) == Result.WRITTEN, "named write refused");
		ItemStack out = menu.getOutput();
		helper.assertTrue(out.getHoverName().getString().equals("Sunburst"), "hover name: " + out.getHoverName().getString());
		helper.assertTrue(!out.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME), "name must not be CUSTOM_NAME");
		helper.assertTrue(Boolean.TRUE.equals(out.get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE)), "no glint");
		java.util.List<net.minecraft.network.chat.Component> lines = out.getTooltipLines(
			net.minecraft.world.item.Item.TooltipContext.of(helper.getLevel()), null, net.minecraft.world.item.TooltipFlag.NORMAL);
		helper.assertTrue(lines.size() >= 2 && lines.get(1).getString().equals("Written Trim Template"), "tooltip: " + lines);
		helper.assertTrue(lines.stream().noneMatch(l -> l.getString().contains("\"")), "name line not hidden: " + lines);

		// Unnamed (and whitespace-only) is named "Design N" by the server, still glints.
		menu.getSlot(TrimmingStationMenu.OUTPUT_SLOT).set(ItemStack.EMPTY);
		TrimDesign blankName = new TrimDesign(Optional.of("   "), design().layer1(), Cells.empty());
		helper.assertTrue(DesignWriter.handle(player, blankName, 200) == Result.WRITTEN, "unnamed write refused");
		ItemStack plain = menu.getOutput();
		helper.assertTrue(plain.getHoverName().getString().equals("Design 1"), "default name: " + plain.getHoverName().getString());
		helper.assertTrue(plain.get(TrimsGaloreComponents.DESIGN.get()).name().equals(Optional.of("Design 1")), "default name not stored");
		helper.assertTrue(Boolean.TRUE.equals(plain.get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE)), "plain has no glint");
		helper.succeed();
	}

	@GameTest
	public void inputAcceptsOnlyTemplates(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, ItemStack.EMPTY);
		var input = menu.getSlot(TrimmingStationMenu.INPUT_SLOT);
		helper.assertTrue(input.mayPlace(blank(1)) && input.mayPlace(written()), "templates not accepted");
		helper.assertTrue(!input.mayPlace(new ItemStack(Items.DIAMOND)), "accepted a diamond");
		helper.assertTrue(!input.mayPlace(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE)), "accepted a vanilla template");
		helper.succeed();
	}

	@GameTest
	public void writeRejectedWithoutATemplate(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, ItemStack.EMPTY);
		helper.assertTrue(DesignWriter.handle(player, design(), 100) == Result.NO_TEMPLATE, "empty input accepted");
		helper.assertTrue(menu.getInput().isEmpty() && menu.getOutput().isEmpty(), "empty write had side effects");
		helper.succeed();
	}

	@GameTest
	public void writeOntoAWrittenTemplateRewritesIt(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, written());
		// A rejected rewrite leaves the written template and its design alone.
		helper.assertTrue(DesignWriter.handle(player, malformed(), 100) == Result.INVALID, "malformed rewrite accepted");
		helper.assertTrue(menu.getInput().getCount() == 1 && design().equals(menu.getInput().get(TrimsGaloreComponents.DESIGN.get()))
			&& menu.getOutput().isEmpty(), "rejected rewrite had side effects");
		helper.assertTrue(DesignWriter.handle(player, edited(), 100) == Result.WRITTEN, "rewrite refused");
		helper.assertTrue(menu.getInput().isEmpty(), "written input not consumed: " + menu.getInput());
		ItemStack out = menu.getOutput();
		helper.assertTrue(out.is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()) && out.getCount() == 1, "output was " + out);
		helper.assertTrue(edited().equals(out.get(TrimsGaloreComponents.DESIGN.get())), "output does not carry the new design");
		helper.succeed();
	}

	@GameTest
	public void writeOntoAStackOfWrittenTemplatesRewritesOne(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		ItemStack stack = written();
		stack.setCount(3);
		TrimmingStationMenu menu = open(helper, player, stack);
		helper.assertTrue(DesignWriter.handle(player, edited(), 100) == Result.WRITTEN, "rewrite refused");
		helper.assertTrue(menu.getInput().getCount() == 2 && design().equals(menu.getInput().get(TrimsGaloreComponents.DESIGN.get())),
			"the rest of the stack changed: " + menu.getInput());
		helper.assertTrue(menu.getOutput().getCount() == 1 && edited().equals(menu.getOutput().get(TrimsGaloreComponents.DESIGN.get())),
			"output was " + menu.getOutput());
		// Same cooldown as writing a blank.
		menu.getSlot(TrimmingStationMenu.OUTPUT_SLOT).set(ItemStack.EMPTY);
		helper.assertTrue(DesignWriter.handle(player, edited(), 101) == Result.COOLDOWN, "rewrite ignored the cooldown");
		helper.assertTrue(menu.getInput().getCount() == 2 && menu.getOutput().isEmpty(), "cooldown rejection had side effects");
		helper.succeed();
	}

	@GameTest
	public void writeRejectedWithoutAnOpenStation(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		player.getInventory().add(blank(2));
		helper.assertTrue(DesignWriter.handle(player, design(), 100) == Result.NOT_OPEN, "accepted without a menu");
		helper.assertTrue(count(player, TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()) == 2, "inventory changed");
		// A different menu being open doesn't count either.
		player.containerMenu = new net.minecraft.world.inventory.CraftingMenu(1, player.getInventory(),
			ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		helper.assertTrue(DesignWriter.handle(player, design(), 100) == Result.NOT_OPEN, "accepted with a crafting menu");
		helper.succeed();
	}

	@GameTest
	public void writeRejectsMalformedAndEmptyDesigns(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, blank(2));
		helper.assertTrue(DesignWriter.handle(player, malformed(), 100) == Result.INVALID, "malformed cell value accepted");
		TrimDesign empty = new TrimDesign(Optional.empty(), Cells.empty(), Cells.empty());
		helper.assertTrue(DesignWriter.handle(player, empty, 100) == Result.INVALID, "empty design accepted");
		TrimDesign longName = new TrimDesign(Optional.of("x".repeat(TrimDesign.MAX_NAME_LENGTH + 1)), design().layer1(), Cells.empty());
		helper.assertTrue(DesignWriter.handle(player, longName, 100) == Result.INVALID, "over-long name accepted");
		helper.assertTrue(menu.getInput().getCount() == 2 && menu.getOutput().isEmpty(), "rejected writes had side effects");
		// A rejection does not start the cooldown: a valid write right after is accepted.
		helper.assertTrue(DesignWriter.handle(player, design(), 100) == Result.WRITTEN, "valid write after rejections refused");
		helper.succeed();
	}

	@GameTest
	public void writeRejectedWhileTheOutputIsFull(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, blank(3));
		helper.assertTrue(DesignWriter.handle(player, design(), 100) == Result.WRITTEN, "first write refused");
		// Well past the cooldown, but the output has not been taken.
		helper.assertTrue(DesignWriter.handle(player, design(), 500) == Result.OUTPUT_FULL, "wrote over a full output");
		helper.assertTrue(menu.getInput().getCount() == 2, "blank consumed by a rejected write");
		helper.succeed();
	}

	@GameTest
	public void cooldownRejectsASecondWriteWithinASecondAndAcceptsAfter(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, blank(5));
		helper.assertTrue(DesignWriter.handle(player, design(), 1000) == Result.WRITTEN, "first write refused");
		menu.getSlot(TrimmingStationMenu.OUTPUT_SLOT).set(ItemStack.EMPTY);
		helper.assertTrue(DesignWriter.handle(player, design(), 1000 + DesignWriter.COOLDOWN_TICKS - 1) == Result.COOLDOWN,
			"second write inside the cooldown accepted");
		helper.assertTrue(menu.getInput().getCount() == 4 && menu.getOutput().isEmpty(), "cooldown rejection had side effects");
		helper.assertTrue(DesignWriter.handle(player, design(), 1000 + DesignWriter.COOLDOWN_TICKS) == Result.WRITTEN,
			"write after the cooldown refused");
		helper.assertTrue(menu.getInput().getCount() == 3, "blanks left: " + menu.getInput().getCount());
		helper.succeed();
	}

	@GameTest
	public void cooldownIsPerPlayer(GameTestHelper helper) {
		ServerPlayer a = Knows.player(helper);
		ServerPlayer b = Knows.player(helper);
		open(helper, a, blank(1));
		open(helper, b, blank(1));
		helper.assertTrue(DesignWriter.handle(a, design(), 2000) == Result.WRITTEN, "a refused");
		helper.assertTrue(DesignWriter.handle(b, design(), 2001) == Result.WRITTEN, "b refused by a's cooldown");
		helper.succeed();
	}

	@GameTest
	public void loadingAWrittenTemplateDoesNotConsumeIt(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, written());
		// The editor reads the design straight from the input stack; the server never touches it.
		helper.assertTrue(design().equals(menu.getInput().get(TrimsGaloreComponents.DESIGN.get())), "design not readable from the input");
		menu.slotsChanged(menu.getSlot(TrimmingStationMenu.INPUT_SLOT).container);
		menu.broadcastChanges();
		helper.assertTrue(menu.getInput().is(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()) && menu.getInput().getCount() == 1,
			"written template consumed or changed: " + menu.getInput());
		helper.assertTrue(menu.getOutput().isEmpty(), "output produced by loading");
		helper.succeed();
	}

	@GameTest
	public void inputAndOutputReturnToThePlayerOnClose(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, blank(3));
		helper.assertTrue(DesignWriter.handle(player, design(), 100) == Result.WRITTEN, "write refused");
		menu.removed(player);
		helper.assertTrue(menu.getInput().isEmpty() && menu.getOutput().isEmpty(), "slots not emptied on close");
		helper.assertTrue(count(player, TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()) == 2, "blanks returned: " + count(player, TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()));
		helper.assertTrue(count(player, TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()) == 1, "written returned: " + count(player, TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()));
		helper.succeed();
	}

	@GameTest
	public void writtenTemplateInTheInputReturnsOnClose(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, written());
		menu.removed(player);
		helper.assertTrue(menu.getInput().isEmpty(), "input not emptied");
		helper.assertTrue(count(player, TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get()) == 1, "written template lost");
		helper.succeed();
	}

	@GameTest
	public void quickMoveSendsTemplatesToTheInput(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		TrimmingStationMenu menu = open(helper, player, ItemStack.EMPTY);
		player.getInventory().setItem(0, blank(2));
		player.getInventory().setItem(1, new ItemStack(Items.DIAMOND));
		int hotbarSlot = menu.slots.stream().filter(s -> s.container == player.getInventory() && s.getContainerSlot() == 0).findFirst().orElseThrow().index;
		int diamondSlot = menu.slots.stream().filter(s -> s.container == player.getInventory() && s.getContainerSlot() == 1).findFirst().orElseThrow().index;
		menu.quickMoveStack(player, hotbarSlot);
		helper.assertTrue(menu.getInput().is(TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get()) && menu.getInput().getCount() == 2,
			"blank not shift-clicked into the input: " + menu.getInput());
		menu.quickMoveStack(player, diamondSlot);
		helper.assertTrue(menu.getInput().getCount() == 2, "a diamond went into the input");
		helper.succeed();
	}

	@GameTest
	public void stationIsRegistered(GameTestHelper helper) {
		helper.assertTrue(TrimmingStations.BLOCK.get().asItem() == TrimmingStations.ITEM.get(), "block item mismatch");
		helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(TrimmingStations.MENU.get()) != null, "menu type not registered");
		helper.succeed();
	}
}
