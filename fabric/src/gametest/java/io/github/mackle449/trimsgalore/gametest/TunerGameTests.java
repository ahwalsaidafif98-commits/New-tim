package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.pricing.DustBill;
import io.github.mackle449.trimsgalore.pricing.DustDesign;
import io.github.mackle449.trimsgalore.pricing.DustPricing;
import io.github.mackle449.trimsgalore.pricing.Pigment;
import io.github.mackle449.trimsgalore.pricing.PigmentTable;
import io.github.mackle449.trimsgalore.recipe.DustTrimRecipe;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.Oklab;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.StyleParams.Value;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import io.github.mackle449.trimsgalore.trim.TunedDust;
import io.github.mackle449.trimsgalore.tuner.DustTuner;
import io.github.mackle449.trimsgalore.tuner.DustTunerMenu;
import io.github.mackle449.trimsgalore.tuner.DustTuners;
import io.github.mackle449.trimsgalore.tuner.TunerBill;
import io.github.mackle449.trimsgalore.tuner.TunerSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import io.github.mackle449.trimsgalore.platform.Services;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.item.equipment.trim.TrimPatterns;

/**
 * Dust Tuner step 3 (server): Craft takes exactly the server's own bill from the tuner's ingredient slots (extras stay),
 * an under-paid craft and a tampered design or count are rejected with nothing taken, a slot takes only its row's
 * items, closing returns the slots' items, Modify charges only what the design adds, and a tuned dust trims with its
 * colors and params.
 */
public class TunerGameTests {
	private static final BlockPos TUNER = new BlockPos(2, 2, 2);

	private static Holder<TrimStyle> style(GameTestHelper helper, String path) {
		return helper.getLevel().registryAccess().lookupOrThrow(TrimStyle.KEY).getOrThrow(ResourceKey.create(TrimStyle.KEY, TrimsGalore.id(path)));
	}

	private static Holder<TrimPattern> pattern(GameTestHelper helper, ResourceKey<TrimPattern> key) {
		return helper.getLevel().registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(key);
	}

	/** A tuner and a menu bound to it (as the block opens it), for a survival player. */
	private static DustTunerMenu tuner(GameTestHelper helper, ServerPlayer player) {
		player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); // mock players may start creative (free tuner)
		helper.setBlock(TUNER, DustTuners.BLOCK.get());
		DustTunerMenu menu = new DustTunerMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(TUNER)));
		player.containerMenu = menu;
		return menu;
	}

	/** Lays the menu's slots out for {@code rows} (as the client's layout packet does). */
	private static void layout(GameTestHelper helper, DustTunerMenu menu, List<TunerBill.Row> rows) {
		helper.assertTrue(menu.setLayout(rows.stream().map(r -> r.icon().getItem()).toList(), helper.getLevel().registryAccess()), "layout refused");
	}

	/** Puts {@code stack} in its laid-out row's slot (the slot must accept it), merging with what is there. */
	private static void put(GameTestHelper helper, DustTunerMenu menu, ItemStack stack) {
		for (int i = 0; i < DustTunerMenu.INGREDIENT_SLOTS; i++) {
			Slot slot = menu.getSlot(DustTunerMenu.INGREDIENT_START + i);
			if (slot.mayPlace(stack)) {
				ItemStack rest = slot.safeInsert(stack.copy());
				helper.assertTrue(rest.isEmpty(), "slot " + i + " full for " + stack);
				return;
			}
		}
		throw new IllegalStateException("no slot takes " + stack);
	}

	private static int count(DustTunerMenu menu, Item item) {
		int n = 0;
		Container c = menu.ingredients();
		for (int i = 0; i < c.getContainerSize(); i++) {
			if (c.getItem(i).is(item)) {
				n += c.getItem(i).getCount();
			}
		}
		return n;
	}

	/** A material's own pigment shades as a design palette (a plain vanilla palette: bills that material only). */
	private static List<Integer> palette(String material) {
		Pigment p = PigmentTable.current().pigments().get(Identifier.withDefaultNamespace(material));
		return p.shades().stream().map(l -> Oklab.toArgb(l.l(), l.a(), l.b())).toList();
	}

	/** {@code material}'s palette with shade 0 swapped for a far blue, so the price needs a second material. */
	private static List<Integer> twoMaterials(String material) {
		List<Integer> out = new ArrayList<>(palette(material));
		out.set(0, 0xFF2040D0);
		return out;
	}

	/** Lays the slots out for {@code rows} and fills each row's slot (the last one {@code shortBy} short). */
	private static void stock(GameTestHelper helper, DustTunerMenu menu, List<TunerBill.Row> rows, int shortBy) {
		layout(helper, menu, rows);
		for (int r = 0; r < rows.size(); r++) {
			TunerBill.Row row = rows.get(r);
			int n = row.count() - (r == rows.size() - 1 ? shortBy : 0);
			if (n > 0) {
				put(helper, menu, row.icon().copyWithCount(n));
			}
		}
	}

	private static List<TunerBill.Row> rows(List<Integer> shades, TunerSettings settings, int count) {
		DustBill bill = DustPricing.price(new DustDesign(shades, settings.style(), settings.glow()), count);
		return TunerBill.craft(bill, io.github.mackle449.trimsgalore.pricing.DustTuning.current(), settings.style());
	}

	@GameTest
	public void menuOpensThroughService(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos pos = new BlockPos(1, 1, 1);
		helper.setBlock(pos, DustTuners.BLOCK.get());
		BlockPos abs = helper.absolutePos(pos);
		Services.MENUS.open(player, helper.getLevel().getBlockState(abs).getMenuProvider(helper.getLevel(), abs));
		helper.assertTrue(player.containerMenu.getType() == DustTuners.MENU.get(), "opened " + player.containerMenu.getType());
		helper.succeed();
	}

	@GameTest
	public void craftTakesExactlyTheBillFromTheSlotsAndLeavesExtras(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		DustTunerMenu menu = tuner(helper, player);
		TunerSettings settings = new TunerSettings(Optional.of(style(helper, "pulsing")), true, Optional.empty());
		List<Integer> shades = twoMaterials("gold");
		List<TunerBill.Row> rows = rows(shades, settings, 3);
		helper.assertTrue(rows.size() >= 5, "gem, two materials, additive, ink expected: " + rows.size());
		stock(helper, menu, rows, 0);
		put(helper, menu, rows.get(1).icon().copyWithCount(2)); // two extra of the first material
		DustTuner.Result result = DustTuner.craft(player, menu, shades, settings, 3);
		helper.assertTrue(result.ok(), "craft refused: " + result.key());
		for (int r = 0; r < rows.size(); r++) {
			int left = count(menu, rows.get(r).icon().getItem());
			helper.assertTrue(left == (r == 1 ? 2 : 0), "row " + r + " left " + left + " of " + rows.get(r).icon());
		}
		ItemStack out = menu.getSlotItem(DustTunerMenu.OUTPUT_SLOT);
		TunedDust tuned = out.get(TrimsGaloreComponents.TUNED.get());
		helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == 3 && tuned != null, "output " + out);
		helper.assertTrue(!out.has(TrimsGaloreComponents.DUST.get()), "tuned dust must have no composition");
		TrimStyleComponent style = out.get(TrimsGaloreComponents.STYLE.get());
		helper.assertTrue(style != null && style.glow() && style.style().get().is(TrimsGalore.id("pulsing")), "style " + style);
		helper.assertTrue(tuned.palette().orElseThrow().colors().equals(shades), "palette is the design's shades");
		helper.succeed();
	}

	@GameTest
	public void creativeCraftsFreeWithEmptySlotsButSurvivalPays(GameTestHelper helper) {
		TunerSettings settings = new TunerSettings(Optional.of(style(helper, "twinkling")), false, Optional.empty());
		List<Integer> shades = palette("gold");
		for (boolean creative : new boolean[] {true, false}) {
			ServerPlayer player = Knows.player(helper);
			DustTunerMenu menu = tuner(helper, player); // empty ingredient slots
			layout(helper, menu, rows(shades, settings, 2));
			player.setGameMode(creative ? net.minecraft.world.level.GameType.CREATIVE : net.minecraft.world.level.GameType.SURVIVAL);
			DustTuner.Result result = DustTuner.craft(player, menu, shades, settings, 2);
			if (creative) {
				helper.assertTrue(result.ok(), "creative craft refused: " + result.key());
				ItemStack out = menu.getSlotItem(DustTunerMenu.OUTPUT_SLOT);
				helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == 2, "creative output " + out);
			} else {
				helper.assertTrue(!result.ok() && result.key().equals("missing"), "survival: " + result.key());
				helper.assertTrue(menu.getSlotItem(DustTunerMenu.OUTPUT_SLOT).isEmpty(), "survival output filled");
			}
		}
		helper.succeed();
	}

	@GameTest
	public void styledDustIsRefusedBelowItsLevelUnlessKnowledgeIsOff(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper, 5);
		DustTunerMenu menu = tuner(helper, player);
		TunerSettings settings = new TunerSettings(Optional.of(style(helper, "twinkling")), false, Optional.empty());
		List<Integer> shades = palette("gold");
		stock(helper, menu, rows(shades, settings, 1), 0);
		DustTuner.Result refused = DustTuner.craft(player, menu, shades, settings, 1);
		helper.assertTrue(!refused.ok() && refused.key().equals("knowledge"), "at 5: " + refused.key());
		helper.assertTrue(menu.getSlotItem(DustTunerMenu.OUTPUT_SLOT).isEmpty(), "output filled");
		Knowledge.setLevel(player, 0);
		io.github.mackle449.trimsgalore.config.TrimsGaloreConfig.setRequireKnowledge(false);
		try {
			DustTuner.Result result = DustTuner.craft(player, menu, shades, settings, 1);
			helper.assertTrue(result.ok(), "refused with knowledge off: " + result.key());
		} finally {
			io.github.mackle449.trimsgalore.config.TrimsGaloreConfig.setRequireKnowledge(true);
		}
		helper.succeed();
	}

	@GameTest
	public void underPaidCraftIsRejectedAndTakesNothing(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		DustTunerMenu menu = tuner(helper, player);
		TunerSettings settings = new TunerSettings(Optional.of(style(helper, "twinkling")), false, Optional.empty());
		List<Integer> shades = palette("gold");
		List<TunerBill.Row> rows = rows(shades, settings, 2);
		stock(helper, menu, rows, 1); // the last row one short
		DustTuner.Result result = DustTuner.craft(player, menu, shades, settings, 2);
		helper.assertTrue(!result.ok() && result.key().equals("missing"), "short craft: " + result.key());
		for (int r = 0; r < rows.size(); r++) {
			int expected = rows.get(r).count() - (r == rows.size() - 1 ? 1 : 0);
			helper.assertTrue(count(menu, rows.get(r).icon().getItem()) == expected, "took items from row " + r);
		}
		helper.assertTrue(menu.getSlotItem(DustTunerMenu.OUTPUT_SLOT).isEmpty(), "output filled");
		helper.succeed();
	}

	@GameTest
	public void slotsTakeOnlyTheirRowAndLeftoversMoveAfterTheRows(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		DustTunerMenu menu = tuner(helper, player);
		TunerSettings twinkling = new TunerSettings(Optional.of(style(helper, "twinkling")), false, Optional.empty());
		List<TunerBill.Row> rows = rows(palette("gold"), twinkling, 1); // gem, gold, additive
		layout(helper, menu, rows);
		int gold = -1;
		for (int r = 0; r < rows.size(); r++) {
			if (rows.get(r).kind() == TunerBill.Kind.MATERIAL) {
				gold = r;
			}
		}
		Slot goldSlot = menu.getSlot(DustTunerMenu.INGREDIENT_START + gold);
		helper.assertTrue(goldSlot.mayPlace(new ItemStack(Items.GOLD_INGOT)), "gold slot refuses gold");
		helper.assertTrue(!goldSlot.mayPlace(new ItemStack(Items.IRON_INGOT)) && !goldSlot.mayPlace(new ItemStack(Items.DIRT)), "gold slot takes iron/dirt");
		helper.assertTrue(!menu.getSlot(DustTunerMenu.INGREDIENT_START + rows.size()).mayPlace(new ItemStack(Items.GOLD_INGOT)),
			"a slot after the rows takes items");
		// Shift-click from the inventory lands in the row's slot; a wrong item stays in the inventory.
		player.getInventory().setItem(0, new ItemStack(Items.GOLD_INGOT, 3));
		player.getInventory().setItem(1, new ItemStack(Items.DIRT, 4));
		int inv0 = DustTunerMenu.INGREDIENT_START + DustTunerMenu.INGREDIENT_SLOTS + 27; // hotbar slot 0
		menu.clicked(inv0, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, player);
		menu.clicked(inv0 + 1, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, player);
		helper.assertTrue(goldSlot.getItem().is(Items.GOLD_INGOT) && goldSlot.getItem().getCount() == 3, "shift-click gold: " + goldSlot.getItem());
		helper.assertTrue(count(menu, Items.DIRT) == 0, "dirt went into a bill slot");
		// A design without gold: the gold moves after the new rows (take-only) and stays until taken.
		List<TunerBill.Row> iron = rows(palette("iron"), twinkling, 1);
		layout(helper, menu, iron);
		Slot after = menu.getSlot(DustTunerMenu.INGREDIENT_START + iron.size());
		helper.assertTrue(after.getItem().is(Items.GOLD_INGOT) && after.getItem().getCount() == 3 && after.isActive(), "leftover: " + after.getItem());
		helper.assertTrue(count(menu, Items.GOLD_INGOT) == 3, "leftover lost");
		// Implausible layouts are refused: a row kind twice, air.
		helper.assertTrue(!menu.setLayout(List.of(Items.GOLD_INGOT, Items.GOLD_INGOT), helper.getLevel().registryAccess()), "duplicate row accepted");
		helper.assertTrue(!menu.setLayout(List.of(Items.AIR), helper.getLevel().registryAccess()), "air accepted");
		helper.assertTrue(menu.layoutItems().size() == iron.size(), "a refused layout changed the slots");
		helper.succeed();
	}

	/**
	 * The client's layout packet path ({@link DustTunerMenu#requestLayout}), not {@code setLayout}: the first layout of a
	 * fresh menu applies at once, a second within the rate limit waits and lands on a later tick. (The first one never
	 * applied while the last-applied tick started at Long.MIN_VALUE: {@code now - MIN_VALUE} overflowed.)
	 */
	@GameTest
	public void layoutPacketsReachTheSlotsFirstAtOnceThenRateLimited(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		DustTunerMenu menu = tuner(helper, player);
		List<Item> first = List.of(TrimsGaloreItems.STYLISH_GEM.get(), Items.GOLD_INGOT, Items.LAPIS_LAZULI, Items.BLAZE_POWDER, Items.GLOW_INK_SAC);
		menu.requestLayout(first, helper.getLevel().registryAccess());
		helper.assertTrue(menu.layoutItems().equals(first), "first layout packet not applied: " + menu.layoutItems());
		List<Item> second = List.of(TrimsGaloreItems.STYLISH_GEM.get(), Items.GOLD_INGOT);
		menu.requestLayout(second, helper.getLevel().registryAccess());
		helper.assertTrue(menu.layoutItems().equals(first), "second layout applied inside the rate limit");
		helper.runAfterDelay(6, () -> {
			menu.broadcastChanges(); // a mock player doesn't tick its menu
			helper.assertTrue(menu.layoutItems().equals(second), "pending layout never applied: " + menu.layoutItems());
			helper.succeed();
		});
	}

	@GameTest
	public void aSpoofedFullLayoutThenAShortOneLosesNothing(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		DustTunerMenu menu = tuner(helper, player);
		List<Item> spoofed = List.of(Items.DIRT, Items.STONE, Items.COBBLESTONE, Items.SAND, Items.GRAVEL, Items.OAK_LOG, Items.OAK_PLANKS,
			Items.STICK, Items.APPLE, Items.BREAD, Items.WHEAT, Items.BONE, Items.STRING, Items.FEATHER, Items.LEATHER, Items.PAPER,
			Items.BOOK, Items.SNOWBALL, Items.CLAY_BALL);
		helper.assertTrue(spoofed.size() == DustTunerMenu.INGREDIENT_SLOTS, "need one item per slot: " + DustTunerMenu.INGREDIENT_SLOTS);
		helper.assertTrue(menu.setLayout(spoofed, helper.getLevel().registryAccess()), "spoofed layout refused");
		for (Item item : spoofed) {
			put(helper, menu, new ItemStack(item, 2));
		}
		// Every slot holds a stack that fits no row of the new layout: more leftovers than slots after the rows.
		helper.assertTrue(menu.setLayout(List.of(Items.GOLD_INGOT), helper.getLevel().registryAccess()), "short layout refused");
		for (Item item : spoofed) {
			int n = count(menu, item) + player.getInventory().countItem(item);
			helper.assertTrue(n == 2, item + " lost or duplicated: " + n);
		}
		helper.succeed();
	}

	@GameTest
	public void closingReturnsTheSlotsToThePlayer(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		DustTunerMenu menu = tuner(helper, player);
		TunerSettings settings = new TunerSettings(Optional.of(style(helper, "twinkling")), false, Optional.empty());
		List<TunerBill.Row> rows = rows(palette("gold"), settings, 2);
		stock(helper, menu, rows, 0);
		int gems = player.getInventory().countItem(TrimsGaloreItems.STYLISH_GEM.get());
		int gold = player.getInventory().countItem(Items.GOLD_INGOT);
		menu.removed(player);
		helper.assertTrue(menu.ingredients().isEmpty(), "slots not emptied on close");
		helper.assertTrue(player.getInventory().countItem(TrimsGaloreItems.STYLISH_GEM.get()) == gems + 1, "gem not returned");
		helper.assertTrue(player.getInventory().countItem(Items.GOLD_INGOT) == gold + 2, "gold not returned");
		helper.succeed();
	}

	@GameTest
	public void tamperedPriceDesignAndCountAreIgnored(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		DustTunerMenu menu = tuner(helper, player);
		TunerSettings settings = new TunerSettings(Optional.of(style(helper, "pulsing")), false,
			Optional.of(new StyleParams(Map.of("periodTicks", new Value.Num(99999), "bogus", new Value.Num(1)))));
		// A client claims the two-material design costs what plain gold does: the server prices it itself.
		List<Integer> real = twoMaterials("gold");
		List<TunerBill.Row> claimed = rows(palette("gold"), settings, 1);
		stock(helper, menu, claimed, 0);
		DustTuner.Result cheap = DustTuner.craft(player, menu, real, settings, 1);
		helper.assertTrue(!cheap.ok() && cheap.key().equals("missing"), "accepted a client's price: " + cheap.key());
		helper.assertTrue(count(menu, TrimsGaloreItems.STYLISH_GEM.get()) == 1, "took items for a refused craft");
		// Bad counts and see-through shades are refused before anything is priced.
		helper.assertTrue(DustTuner.craft(player, menu, real, settings, 0).key().equals("bad_count"), "count 0");
		helper.assertTrue(DustTuner.craft(player, menu, real, settings, 65).key().equals("bad_count"), "count 65");
		List<Integer> clear = new ArrayList<>(real);
		clear.set(3, 0x00FFFFFF);
		helper.assertTrue(DustTuner.craft(player, menu, clear, settings, 1).key().equals("bad_design"), "transparent shade");
		// With the real bill stocked, the craft takes exactly that and clamps the params (lenient names, unknown dropped).
		List<TunerBill.Row> actual = rows(real, settings, 1);
		menu.ingredients().clearContent();
		stock(helper, menu, actual, 0);
		DustTuner.Result ok = DustTuner.craft(player, menu, real, settings, 1);
		helper.assertTrue(ok.ok(), "real bill refused: " + ok.key());
		TunedDust tuned = menu.getSlotItem(DustTunerMenu.OUTPUT_SLOT).get(TrimsGaloreComponents.TUNED.get());
		StyleParams params = tuned.params().orElseThrow();
		helper.assertTrue(params.number("period_ticks").orElse(0.0) == 2400 && !params.values().containsKey("bogus"), "params " + params);
		helper.succeed();
	}

	@GameTest
	public void modifyChargesOnlyWhatTheDesignAdds(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		DustTunerMenu menu = tuner(helper, player);
		ItemStack goldDust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get(), 3);
		goldDust.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(TrimMaterials.GOLD));
		menu.setSlotItem(DustTunerMenu.DUST_SLOT, goldDust);
		TunerSettings pulsingGlow = new TunerSettings(Optional.of(style(helper, "pulsing")), true, Optional.empty());
		layout(helper, menu, rows(twoMaterials("gold"), pulsingGlow, 1)); // the craft bill lays the slots out
		put(helper, menu, new ItemStack(TrimsGaloreItems.STYLISH_GEM.get(), 1));
		put(helper, menu, new ItemStack(Items.GOLD_INGOT, 5));
		put(helper, menu, new ItemStack(Items.BLAZE_POWDER, 3));
		put(helper, menu, new ItemStack(Items.GLOW_INK_SAC, 3));
		DustTuner.Result result = DustTuner.modify(player, menu, palette("gold"), pulsingGlow);
		helper.assertTrue(result.ok(), "modify refused: " + result.key());
		helper.assertTrue(count(menu, Items.BLAZE_POWDER) == 0 && count(menu, Items.GLOW_INK_SAC) == 0, "additive and ink not taken");
		helper.assertTrue(count(menu, Items.GOLD_INGOT) == 5, "charged gold the dust already had");
		helper.assertTrue(count(menu, TrimsGaloreItems.STYLISH_GEM.get()) == 1, "charged a gem");
		ItemStack modified = menu.getSlotItem(DustTunerMenu.DUST_SLOT);
		helper.assertTrue(modified.getCount() == 3 && modified.has(TrimsGaloreComponents.TUNED.get()) && !modified.has(TrimsGaloreComponents.DUST.get()),
			"modified " + modified);
		// Again with the same settings: free. A second material: charged for it alone.
		helper.assertTrue(DustTuner.modify(player, menu, palette("gold"), pulsingGlow).ok(), "a no-change modify must be free");
		List<Integer> shades = twoMaterials("gold");
		DustBill bill = DustPricing.price(new DustDesign(shades, pulsingGlow.style(), true), 1);
		List<TunerBill.Row> added = TunerBill.modify(modified, bill, pulsingGlow, PigmentTable.current(),
			io.github.mackle449.trimsgalore.pricing.DustTuning.current());
		helper.assertTrue(added.size() == 1 && added.getFirst().kind() == TunerBill.Kind.MATERIAL && added.getFirst().count() == 3,
			"only the new material: " + added.size());
		helper.assertTrue(!DustTuner.modify(player, menu, shades, pulsingGlow).ok(), "new material without stock");
		put(helper, menu, added.getFirst().icon().copyWithCount(3));
		helper.assertTrue(DustTuner.modify(player, menu, shades, pulsingGlow).ok(), "new material stocked");
		helper.assertTrue(count(menu, added.getFirst().icon().getItem()) == 0 && count(menu, Items.GOLD_INGOT) == 5, "charged wrong");
		helper.succeed();
	}

	@GameTest
	public void modifyKeepsASpecialDustSpecial(GameTestHelper helper) {
		ServerPlayer player = Knows.player(helper);
		DustTunerMenu menu = tuner(helper, player);
		ItemStack special = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get(), 2);
		special.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style(helper, "magmatic")));
		menu.setSlotItem(DustTunerMenu.DUST_SLOT, special);
		layout(helper, menu, rows(palette("gold"), new TunerSettings(Optional.of(style(helper, "magmatic")), true, Optional.empty()), 1));
		put(helper, menu, new ItemStack(Items.GLOW_INK_SAC, 2));
		put(helper, menu, new ItemStack(Items.GOLD_INGOT, 1)); // on the craft bill, not Modify's
		// Switching to another style would end the special: refused, nothing changes.
		TunerSettings other = new TunerSettings(Optional.of(style(helper, "twinkling")), false, Optional.empty());
		DustTuner.Result refused = DustTuner.modify(player, menu, palette("gold"), other);
		helper.assertTrue(!refused.ok() && refused.key().equals("style_locked"), "restyled special dust: " + refused.key());
		helper.assertTrue(ItemStack.matches(menu.getSlotItem(DustTunerMenu.DUST_SLOT), special), "refused modify changed the dust");
		// Its own style with new settings and glow: stays special (no palette, no composition), pays only the ink.
		TunerSettings own = new TunerSettings(Optional.of(style(helper, "magmatic")), true,
			Optional.of(new StyleParams(Map.of("speed", new Value.Num(2)))));
		DustTuner.Result ok = DustTuner.modify(player, menu, palette("gold"), own);
		helper.assertTrue(ok.ok(), "modify refused: " + ok.key());
		ItemStack out = menu.getSlotItem(DustTunerMenu.DUST_SLOT);
		TunedDust tuned = out.get(TrimsGaloreComponents.TUNED.get());
		helper.assertTrue(out.getCount() == 2 && TunedDust.isSpecial(out) && tuned != null && tuned.palette().isEmpty()
			&& !out.has(TrimsGaloreComponents.DUST.get()), "no longer special: " + out);
		helper.assertTrue(out.get(TrimsGaloreComponents.STYLE.get()).glow() && out.get(TrimsGaloreComponents.STYLE.get()).style().get().is(TrimsGalore.id("magmatic")),
			"style/glow " + out.get(TrimsGaloreComponents.STYLE.get()));
		helper.assertTrue(tuned.params().orElseThrow().number("speed").orElse(0.0) == 2, "params " + tuned.params());
		helper.assertTrue(count(menu, Items.GLOW_INK_SAC) == 0 && count(menu, Items.GOLD_INGOT) == 1, "charged wrong");
		helper.assertTrue(io.github.mackle449.trimsgalore.knowledge.KnowledgeGate.dustLevel(out)
			>= io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels.current().specialLevel(), "special level lost");
		TrimsGaloreTrim trim = DustTrimRecipe.dustTrim(out, new PatternSource.Vanilla(pattern(helper, TrimPatterns.SENTRY))).orElseThrow();
		helper.assertTrue(trim.palette() instanceof PaletteSource.None && trim.styleParams().isPresent(), "smithing " + trim);
		helper.succeed();
	}

	@GameTest
	public void tunedDustTrimsWithItsColorsAndParamsAndIsFinal(GameTestHelper helper) {
		TunerSettings settings = new TunerSettings(Optional.of(style(helper, "pulsing")), false,
			Optional.of(new StyleParams(Map.of("mode", new Value.Text("fade"),
				"stops", new Value.Pairs(List.of(new Value.Pair(0.2, 1), new Value.Pair(0.7, 4)))))));
		TrimPalette palette = TrimPalette.of(palette("gold").stream().mapToInt(Integer::intValue).toArray());
		ItemStack dust = DustTuner.tunedDust(palette, settings, 1);
		TrimsGaloreTrim trim = DustTrimRecipe.dustTrim(dust, new PatternSource.Vanilla(pattern(helper, TrimPatterns.SENTRY))).orElseThrow();
		helper.assertTrue(trim.palette().equals(new PaletteSource.Colors(palette)), "palette " + trim.palette());
		helper.assertTrue(trim.styleParams().orElseThrow().pairs("stops").orElseThrow().size() == 2, "stops lost");
		helper.assertTrue(dust.getHoverName().getString().equals("Tuned Dust"), "name " + dust.getHoverName().getString());
		helper.assertTrue(!dust.has(TrimsGaloreComponents.DUST.get()), "tuned dust has a composition");
		helper.succeed();
	}
}
