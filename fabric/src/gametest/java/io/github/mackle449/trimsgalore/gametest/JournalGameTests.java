package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.journal.Journal;
import io.github.mackle449.trimsgalore.journal.Journal.Result;
import io.github.mackle449.trimsgalore.journal.JournalData;
import io.github.mackle449.trimsgalore.journal.JournalEntry;
import io.github.mackle449.trimsgalore.trim.Cells;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/** The trimming journal: its recipe, saving dust from the offhand, the 32 cap, duplicates, death and edits. */
public class JournalGameTests {
	private static ItemStack dust(ResourceKey<TrimMaterial> material) {
		ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		dust.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(material));
		return dust;
	}

	/** A distinct dust per {@code goldWeight} (1 to 839): gold and iron in that ratio. */
	private static ItemStack mix(int goldWeight) {
		Map<ResourceKey<TrimMaterial>, Integer> weights = new HashMap<>();
		weights.put(TrimMaterials.GOLD, goldWeight);
		weights.put(TrimMaterials.IRON, DustComposition.TOTAL - goldWeight);
		ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		dust.set(TrimsGaloreComponents.DUST.get(), DustComposition.create(weights).getOrThrow());
		return dust;
	}

	private static Holder<TrimStyle> style(GameTestHelper helper, String path) {
		return helper.getLevel().registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(path)));
	}

	private static Result save(ServerPlayer player, ItemStack offhand) {
		player.setItemInHand(InteractionHand.OFF_HAND, offhand);
		return Journal.saveHeld(player);
	}

	private static void craft(CraftingMenu menu, ItemStack... grid) {
		for (int i = 0; i < 9; i++) {
			var slot = menu.getInputGridSlots().get(i);
			slot.container.setItem(slot.getContainerSlot(), i < grid.length ? grid[i] : ItemStack.EMPTY);
		}
		menu.slotsChanged(menu.getInputGridSlots().get(0).container);
	}

	private static ItemStack gridItem(CraftingMenu menu, int i) {
		return menu.getInputGridSlots().get(i).getItem();
	}

	@GameTest
	public void recipeGivesAJournalAndConsumesTheTemplate(GameTestHelper helper) {
		for (Item template : List.of(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE)) {
			for (int count : new int[] {1, 3}) {
				ServerPlayer player = Knows.player(helper, 0);
				CraftingMenu menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
				craft(menu, new ItemStack(Items.BOOK), new ItemStack(template, count));
				ItemStack result = menu.getSlot(CraftingMenu.RESULT_SLOT).getItem();
				helper.assertTrue(result.is(TrimsGaloreItems.TRIMMING_JOURNAL.get()), template + " x" + count + " gave " + result);
				menu.clicked(CraftingMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
				helper.assertTrue(menu.getCarried().is(TrimsGaloreItems.TRIMMING_JOURNAL.get()), "journal not taken: " + menu.getCarried());
				helper.assertTrue(gridItem(menu, 0).isEmpty(), "the book was not used up: " + gridItem(menu, 0));
				helper.assertTrue(gridItem(menu, 1).getCount() == count - 1,
					"template not consumed (x" + count + "): " + gridItem(menu, 1));
			}
		}
		helper.succeed();
	}

	@GameTest
	public void recipeNeedsExactlyABookAndATemplate(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		CraftingMenu menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		craft(menu, new ItemStack(Items.BOOK), new ItemStack(Items.PAPER));
		helper.assertTrue(menu.getSlot(CraftingMenu.RESULT_SLOT).getItem().isEmpty(), "book + paper");
		craft(menu, new ItemStack(Items.BOOK), new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE), new ItemStack(Items.PAPER));
		helper.assertTrue(menu.getSlot(CraftingMenu.RESULT_SLOT).getItem().isEmpty(), "an extra ingredient");
		craft(menu, new ItemStack(Items.BOOK), new ItemStack(Items.BOOK));
		helper.assertTrue(menu.getSlot(CraftingMenu.RESULT_SLOT).getItem().isEmpty(), "two books");
		craft(menu, new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE), new ItemStack(Items.BOOK));
		helper.assertTrue(menu.getSlot(CraftingMenu.RESULT_SLOT).getItem().is(TrimsGaloreItems.TRIMMING_JOURNAL.get()), "order should not matter");
		helper.succeed();
	}

	@GameTest
	public void savesTheOffhandDustAndConsumesNothing(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		ItemStack held = dust(TrimMaterials.GOLD);
		held.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(Optional.of(style(helper, "slime")), true));
		helper.assertTrue(save(player, held) == Result.SAVED, "not saved");
		JournalData data = Journal.data(player);
		helper.assertTrue(data.size() == 1, "size " + data.size());
		JournalEntry e = data.entries().get(0);
		helper.assertTrue(e.palette().equals(new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD))), "palette " + e.palette());
		helper.assertTrue(e.style().equals(Optional.of(TrimsGalore.id("slime"))) && e.glow(), "style/glow " + e);
		helper.assertTrue(player.getItemInHand(InteractionHand.OFF_HAND) == held && held.getCount() == 1, "the dust was consumed");

		ItemStack special = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		special.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style(helper, "magmatic")));
		helper.assertTrue(save(player, special) == Result.SAVED, "special dust not saved");
		helper.assertTrue(Journal.data(player).entries().get(1).special(), "not special");
		helper.succeed();
	}

	@GameTest
	public void savesTheLookOfTrimmedArmor(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		var registries = helper.getLevel().registryAccess();
		// Ours: a palette, a style and glow.
		ItemStack ours = new ItemStack(Items.IRON_CHESTPLATE);
		TrimPalette colors = TrimPalette.of(0xFF111111, 0xFF222222, 0xFF333333, 0xFF444444, 0xFF555555, 0xFF666666, 0xFF777777, 0xFF888888);
		ours.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(new PatternSource.Vanilla(registries.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.COAST)),
			new PaletteSource.Colors(colors), Optional.of(style(helper, "pulsing")), true));
		helper.assertTrue(save(player, ours) == Result.SAVED, "our trim not saved");
		JournalEntry e = Journal.data(player).entries().get(0);
		helper.assertTrue(e.palette().equals(new PaletteSource.Colors(colors)) && e.style().equals(Optional.of(TrimsGalore.id("pulsing"))) && e.glow(), "entry " + e);
		// Vanilla's: the material becomes a one-material blend.
		ItemStack vanilla = new ItemStack(Items.IRON_CHESTPLATE);
		vanilla.set(DataComponents.TRIM, new ArmorTrim(registries.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.EMERALD),
			registries.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.COAST)));
		helper.assertTrue(save(player, vanilla) == Result.SAVED, "vanilla trim not saved");
		helper.assertTrue(Journal.data(player).entries().get(1).palette().equals(new PaletteSource.Blend(DustComposition.of(TrimMaterials.EMERALD))),
			"vanilla palette " + Journal.data(player).entries().get(1).palette());
		// A Ref palette (a vanilla-style palette id) resolves to its material's blend.
		ItemStack ref = new ItemStack(Items.IRON_CHESTPLATE);
		ref.set(TrimsGaloreComponents.TRIM.get(), new TrimsGaloreTrim(new PatternSource.Vanilla(registries.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.COAST)),
			new PaletteSource.Ref(registries.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD).value().paletteId()), Optional.empty(), false));
		helper.assertTrue(save(player, ref) == Result.SAVED, "ref trim not saved");
		helper.assertTrue(Journal.data(player).entries().get(2).palette().equals(new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD))), "ref palette");
		helper.succeed();
	}

	@GameTest
	public void refusesAnythingElse(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		for (ItemStack stack : List.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND), new ItemStack(Items.IRON_CHESTPLATE),
			new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get()), new ItemStack(TrimsGaloreItems.TRIMMING_JOURNAL.get()))) {
			helper.assertTrue(save(player, stack) == Result.NOTHING_HELD, "saved " + stack);
		}
		// Glow alone is not a dust look.
		ItemStack glowOnly = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		glowOnly.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(Optional.empty(), true));
		helper.assertTrue(save(player, glowOnly) == Result.NOTHING_HELD, "glow-only dust saved");
		helper.assertTrue(Journal.data(player).size() == 0, "something was saved");
		helper.succeed();
	}

	@GameTest
	public void the33rdSaveIsRefused(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		for (int i = 1; i <= JournalData.MAX_ENTRIES; i++) {
			helper.assertTrue(save(player, mix(i)) == Result.SAVED, "save " + i);
		}
		ItemStack extra = mix(100);
		helper.assertTrue(save(player, extra) == Result.FULL, "the 33rd was not refused");
		helper.assertTrue(Journal.data(player).size() == 32, "size " + Journal.data(player).size());
		helper.assertTrue(player.getItemInHand(InteractionHand.OFF_HAND) == extra, "the dust was taken");
		// Deleting one makes room again.
		helper.assertTrue(Journal.delete(player, 0), "delete failed");
		helper.assertTrue(save(player, extra) == Result.SAVED && Journal.data(player).size() == 32, "no room after a delete");
		helper.succeed();
	}

	@GameTest
	public void exactDuplicatesAreRefused(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		helper.assertTrue(save(player, dust(TrimMaterials.GOLD)) == Result.SAVED, "first");
		helper.assertTrue(save(player, dust(TrimMaterials.GOLD)) == Result.DUPLICATE, "same dust twice");
		ItemStack slimy = dust(TrimMaterials.GOLD);
		slimy.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style(helper, "slime")));
		helper.assertTrue(save(player, slimy) == Result.SAVED, "a styled variant is a different dust");
		helper.assertTrue(save(player, slimy.copy()) == Result.DUPLICATE, "the styled variant twice");
		ItemStack glowing = dust(TrimMaterials.GOLD);
		glowing.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(Optional.empty(), true));
		helper.assertTrue(save(player, glowing) == Result.SAVED, "glow is a different dust");
		helper.assertTrue(Journal.data(player).size() == 3, "size " + Journal.data(player).size());
		helper.succeed();
	}

	@GameTest
	public void entriesSurviveDeath(GameTestHelper helper) {
		ServerPlayer old = Knows.player(helper, 0);
		save(old, dust(TrimMaterials.GOLD));
		save(old, dust(TrimMaterials.EMERALD));
		ServerPlayer reborn = helper.makeMockServerPlayerInLevel();
		helper.assertTrue(Journal.data(reborn).size() == 0, "a fresh player starts empty");
		// What PlayerList.respawn fires after a death (alive = false); Fabric's attachment API copies "copyOnDeath" ones from it.
		ServerPlayerEvents.AFTER_RESPAWN.invoker().afterRespawn(old, reborn, false);
		helper.assertTrue(Journal.data(reborn).equals(Journal.data(old)) && Journal.data(reborn).size() == 2,
			"journal after death: " + Journal.data(reborn).size());
		helper.succeed();
	}

	@GameTest
	public void renameAndDeleteAreValidated(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		save(player, mix(1));
		save(player, mix(2));
		save(player, mix(3));
		helper.assertTrue(Journal.rename(player, 1, "  Sunset  "), "valid rename");
		helper.assertTrue(Journal.data(player).entries().get(1).name().equals("Sunset"), "stripped: " + Journal.data(player).entries().get(1).name());
		helper.assertTrue(Journal.rename(player, 1, "a§b\nc"), "control characters are removed, not rejected");
		helper.assertTrue(Journal.data(player).entries().get(1).name().equals("abc"), "cleaned: " + Journal.data(player).entries().get(1).name());
		helper.assertTrue(Journal.rename(player, 0, "x".repeat(60)), "long names are cut");
		helper.assertTrue(Journal.data(player).entries().get(0).name().length() == 32, "cut to " + Journal.data(player).entries().get(0).name().length());
		JournalData before = Journal.data(player);
		for (String bad : new String[] {"", "   ", "§§", "\n\t"}) {
			helper.assertTrue(!Journal.rename(player, 2, bad), "accepted '" + bad + "'");
		}
		helper.assertTrue(!Journal.rename(player, -1, "No") && !Journal.rename(player, 3, "No") && !Journal.rename(player, 999, "No"), "bad index renamed");
		helper.assertTrue(Journal.data(player).equals(before), "a rejected rename changed the journal");
		helper.assertTrue(!Journal.delete(player, -1) && !Journal.delete(player, 3), "bad index deleted");
		helper.assertTrue(Journal.data(player).equals(before), "a rejected delete changed the journal");
		helper.assertTrue(Journal.delete(player, 1), "valid delete");
		helper.assertTrue(Journal.data(player).size() == 2 && Journal.data(player).entries().get(1).name().startsWith("Dust"), "after delete");
		helper.succeed();
	}

	private static ItemStack written(String name, int x) {
		return written(name, x, 10);
	}

	private static ItemStack written(String name, int x, int y) {
		ItemStack stack = new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get());
		stack.set(TrimsGaloreComponents.DESIGN.get(),
			new TrimDesign(Optional.ofNullable(name), Cells.empty().with(x, y, Cells.DRAWN), Cells.empty()));
		return stack;
	}

	@GameTest
	public void aWrittenTemplateSavesItsDesignAndADustStillSavesAsADust(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		ItemStack template = written("Wing", 10);
		helper.assertTrue(save(player, template) == Result.SAVED, "design not saved");
		JournalData data = Journal.data(player);
		helper.assertTrue(data.designs().size() == 1 && data.size() == 0, "lists " + data.designs().size() + "/" + data.size());
		helper.assertTrue(data.designs().get(0).name().equals(Optional.of("Wing")), "name " + data.designs().get(0).name());
		helper.assertTrue(player.getItemInHand(InteractionHand.OFF_HAND) == template && template.getCount() == 1, "the template was consumed");

		helper.assertTrue(save(player, written("Other name", 10)) == Result.DUPLICATE, "same drawing saved twice");
		helper.assertTrue(save(player, written(null, 11)) == Result.SAVED, "unnamed design not saved");
		helper.assertTrue(Journal.data(player).designs().get(1).name().equals(Optional.of("Design 2")), "default name");

		helper.assertTrue(save(player, dust(TrimMaterials.GOLD)) == Result.SAVED, "dust not saved");
		data = Journal.data(player);
		helper.assertTrue(data.size() == 1 && data.designs().size() == 2, "dust went to the wrong list");
		helper.assertTrue(save(player, new ItemStack(TrimsGaloreItems.WRITTEN_TRIM_TEMPLATE.get())) == Result.NOTHING_HELD, "a template without a design saved");

		helper.assertTrue(Journal.renameDesign(player, 0, " Big wing ") && !Journal.renameDesign(player, 0, "§") && !Journal.renameDesign(player, 5, "x"), "rename rules");
		helper.assertTrue(Journal.data(player).designs().get(0).name().equals(Optional.of("Big wing")), "renamed");
		helper.assertTrue(!Journal.deleteDesign(player, 2) && Journal.deleteDesign(player, 0) && Journal.data(player).designs().size() == 1, "delete rules");
		helper.succeed();
	}

	@GameTest
	public void the33rdDesignIsRefused(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 0);
		for (int i = 0; i < JournalData.MAX_DESIGNS; i++) {
			helper.assertTrue(save(player, written("D" + i, 20 + i % 8, 20 + i / 8)) == Result.SAVED, "design " + i + " not saved");
		}
		helper.assertTrue(save(player, written("Extra", 30, 30)) == Result.FULL, "33rd design saved");
		helper.assertTrue(save(player, dust(TrimMaterials.GOLD)) == Result.SAVED, "a full design list blocked a dust");
		helper.succeed();
	}
}
