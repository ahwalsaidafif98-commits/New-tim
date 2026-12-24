package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.mortar.MortarBlockEntity;
import io.github.mackle449.trimsgalore.mortar.MortarRules;
import io.github.mackle449.trimsgalore.mortar.Mortars;
import io.github.mackle449.trimsgalore.trim.CoalMaterial;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.level.GameType;

/** The mortar block (insert, take out, grind, refusals, knowledge, drops) and its blending rules. */
public class MortarGameTests {
	private static final Item[] MATERIAL_ITEMS = {
		Items.GOLD_INGOT, Items.DIAMOND, Items.IRON_INGOT, Items.COPPER_INGOT,
		Items.EMERALD, Items.LAPIS_LAZULI, Items.QUARTZ, Items.REDSTONE};
	private static final BlockPos POS = new BlockPos(1, 2, 1);

	private static ItemStack dust(ResourceKey<TrimMaterial> material) {
		ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		stack.set(TrimsGaloreComponents.DUST.get(), DustComposition.of(material));
		return stack;
	}

	// ---- the block ----

	private static MortarBlockEntity place(GameTestHelper helper) {
		helper.setBlock(POS, Mortars.BLOCK.get());
		return (MortarBlockEntity) helper.getBlockEntity(POS, MortarBlockEntity.class);
	}

	private static ServerPlayer survivor(GameTestHelper helper, int knowledge) {
		ServerPlayer player = Knows.player(helper, knowledge);
		player.setGameMode(GameType.SURVIVAL);
		return player;
	}

	/** Uses the mortar holding {@code held} in the main hand (empty = grind, or take out when sneaking). */
	private static void use(GameTestHelper helper, ServerPlayer player, ItemStack held) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		helper.useBlock(POS, player);
	}

	private static void insert(GameTestHelper helper, ServerPlayer player, ItemStack... items) {
		for (ItemStack item : items) {
			use(helper, player, item.copy());
		}
	}

	private static List<ItemStack> drops(GameTestHelper helper) {
		List<ItemStack> out = new ArrayList<>();
		for (ItemEntity entity : helper.getEntities(EntityTypes.ITEM, POS, 3)) {
			out.add(entity.getItem());
		}
		return out;
	}

	@GameTest
	public void itemsGoInOneAtATimeAndComeBackOutLastFirst(GameTestHelper helper) {
		MortarBlockEntity mortar = place(helper);
		ServerPlayer player = survivor(helper, 100);
		ItemStack gold = new ItemStack(Items.GOLD_INGOT, 3);
		use(helper, player, gold);
		helper.assertTrue(mortar.count() == 1 && gold.getCount() == 2, "insert: bowl " + mortar.count() + ", hand " + gold);
		insert(helper, player, new ItemStack(Items.DIAMOND));
		// Not a mortar ingredient: it never goes in.
		ItemStack stick = new ItemStack(Items.STICK);
		use(helper, player, stick);
		helper.assertTrue(mortar.count() == 2 && stick.getCount() == 1, "a stick went in");
		// Sneak + empty hand: the last item (the diamond) comes back.
		player.setShiftKeyDown(true);
		use(helper, player, ItemStack.EMPTY);
		player.setShiftKeyDown(false);
		helper.assertTrue(mortar.count() == 1 && mortar.contents().getFirst().is(Items.GOLD_INGOT), "take out left " + mortar.contents());
		helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 1, "the diamond did not come back");
		// At most 8: the ninth stays in the hand.
		for (int i = 0; i < 7; i++) {
			insert(helper, player, new ItemStack(Items.REDSTONE));
		}
		ItemStack ninth = new ItemStack(Items.REDSTONE);
		use(helper, player, ninth);
		helper.assertTrue(mortar.count() == MortarRules.CAPACITY && ninth.getCount() == 1, "ninth: bowl " + mortar.count() + ", hand " + ninth);
		helper.succeed();
	}

	@GameTest
	public void clickingRightAfterAGrindKeepsGrindingInsteadOfInserting(GameTestHelper helper) {
		MortarBlockEntity mortar = place(helper);
		ServerPlayer player = survivor(helper, 100);
		insert(helper, player, new ItemStack(Items.GOLD_INGOT));
		use(helper, player, ItemStack.EMPTY); // grind step 1
		helper.assertTrue(mortar.progress() == 1, "no progress");
		ItemStack gold = new ItemStack(Items.GOLD_INGOT, 2);
		use(helper, player, gold); // within the grace window: grinds (step 2) instead of inserting
		helper.assertTrue(gold.getCount() == 2, "inserted during the grace window");
		helper.assertTrue(mortar.count() == 0 && mortar.progress() == 0, "second click did not grind: " + mortar.count() + "/" + mortar.progress());
		helper.runAfterDelay(11, () -> {
			use(helper, player, gold);
			helper.assertTrue(mortar.count() == 1 && gold.getCount() == 1, "no insert after the grace window: " + mortar.count());
			helper.succeed();
		});
	}

	@GameTest
	public void grindingTakesTwoStepsPerItemThenPopsTheDustOut(GameTestHelper helper) {
		MortarBlockEntity mortar = place(helper);
		ServerPlayer player = survivor(helper, 100);
		insert(helper, player, new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.GOLD_INGOT),
			new ItemStack(Items.DIAMOND));
		for (int i = 1; i < 8; i++) {
			use(helper, player, ItemStack.EMPTY);
			helper.assertTrue(mortar.progress() == i && mortar.count() == 4, "step " + i + ": progress " + mortar.progress());
		}
		helper.assertTrue(drops(helper).isEmpty(), "dropped before the last step");
		use(helper, player, ItemStack.EMPTY);
		helper.assertTrue(mortar.count() == 0 && mortar.progress() == 0, "bowl not emptied");
		List<ItemStack> out = drops(helper);
		helper.assertTrue(out.size() == 1 && out.getFirst().is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getFirst().getCount() == 4, "dropped " + out);
		DustComposition dust = out.getFirst().get(TrimsGaloreComponents.DUST.get());
		helper.assertTrue(dust != null && dust.weight(TrimMaterials.GOLD) == 630 && dust.weight(TrimMaterials.DIAMOND) == 210, "weights " + dust);
		helper.succeed();
	}

	@GameTest
	public void severalDustsStyleInOneGrindAndTheLeftoversPopOut(GameTestHelper helper) {
		MortarBlockEntity mortar = place(helper);
		ServerPlayer player = survivor(helper, 100);
		insert(helper, player, dust(TrimMaterials.GOLD), dust(TrimMaterials.IRON), new ItemStack(Items.MAGMA_CREAM),
			new ItemStack(Items.MAGMA_CREAM), new ItemStack(Items.MAGMA_CREAM));
		for (int i = 0; i < 10; i++) {
			use(helper, player, ItemStack.EMPTY);
		}
		helper.assertTrue(mortar.count() == 0 && mortar.progress() == 0, "bowl not emptied");
		List<ItemStack> out = drops(helper);
		int styled = 0;
		int cream = 0;
		for (ItemStack stack : out) {
			if (stack.is(Items.MAGMA_CREAM)) {
				cream += stack.getCount();
				continue;
			}
			DustComposition dust = stack.get(TrimsGaloreComponents.DUST.get());
			TrimStyleComponent style = stack.get(TrimsGaloreComponents.STYLE.get());
			helper.assertTrue(stack.is(TrimsGaloreItems.TRIMMING_DUST.get()) && dust != null && dust.weight(TrimMaterials.GOLD) == 420
				&& dust.weight(TrimMaterials.IRON) == 420, "dropped " + out);
			helper.assertTrue(style != null && style.style().get().is(TrimsGalore.id("magmatic")), "not magmatic: " + out);
			styled += stack.getCount();
		}
		helper.assertTrue(styled == 2 && cream == 1, "dropped " + out);
		helper.succeed();
	}

	@GameTest
	public void changingTheContentsRestartsTheGrind(GameTestHelper helper) {
		MortarBlockEntity mortar = place(helper);
		ServerPlayer player = survivor(helper, 100);
		insert(helper, player, new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.DIAMOND));
		use(helper, player, ItemStack.EMPTY);
		helper.assertTrue(mortar.progress() == 1, "no progress");
		io.github.mackle449.trimsgalore.mortar.MortarBlock.forget(player); // skip the grind grace window
		insert(helper, player, new ItemStack(Items.IRON_INGOT));
		helper.assertTrue(mortar.progress() == 0 && mortar.steps() == 6, "progress " + mortar.progress() + " of " + mortar.steps());
		helper.succeed();
	}

	@GameTest
	public void invalidContentsAreRefusedAndNothingIsConsumed(GameTestHelper helper) {
		MortarBlockEntity mortar = place(helper);
		ServerPlayer player = survivor(helper, 100);
		insert(helper, player, new ItemStack(Items.BLAZE_POWDER), new ItemStack(Items.GLOW_INK_SAC));
		for (int i = 0; i < 6; i++) {
			use(helper, player, ItemStack.EMPTY);
		}
		helper.assertTrue(mortar.count() == 2 && mortar.progress() == 0 && drops(helper).isEmpty(), "refused grind changed the bowl");
		var result = mortar.result(player);
		helper.assertTrue(result instanceof MortarRules.Result.Refused r && r.key().equals(MortarRules.STYLE_EXACT), "result " + result);
		// The block's grind reports the same refusal (the action-bar line it sends).
		helper.assertTrue(mortar.grind(helper.getLevel(), player) instanceof MortarRules.Result.Refused r2 && r2.key().equals(MortarRules.STYLE_EXACT), "grind");
		helper.succeed();
	}

	@GameTest
	public void knowledgeGatesTheResultAndNothingIsConsumed(GameTestHelper helper) {
		MortarBlockEntity mortar = place(helper);
		ServerPlayer low = survivor(helper, 5);
		insert(helper, low, dust(TrimMaterials.GOLD), new ItemStack(Items.SLIME_BALL));
		for (int i = 0; i < 4; i++) {
			use(helper, low, ItemStack.EMPTY);
		}
		helper.assertTrue(mortar.count() == 2 && mortar.progress() == 0, "ground below the slime level");
		var result = mortar.result(low);
		helper.assertTrue(result instanceof MortarRules.Result.Refused r && r.key().equals(MortarRules.KNOWLEDGE) && r.args().equals(List.of(6)),
			"result " + result);
		ServerPlayer enough = survivor(helper, 6);
		for (int i = 0; i < 4; i++) {
			use(helper, enough, ItemStack.EMPTY);
		}
		List<ItemStack> out = drops(helper);
		TrimStyleComponent style = out.isEmpty() ? null : out.getFirst().get(TrimsGaloreComponents.STYLE.get());
		helper.assertTrue(out.size() == 1 && style != null && style.style().get().is(TrimsGalore.id("slime")), "at 6 dropped " + out);
		helper.succeed();
	}

	@GameTest
	public void glowNeedsLevelFour(GameTestHelper helper) {
		MortarBlockEntity mortar = place(helper);
		ServerPlayer player = survivor(helper, 3);
		insert(helper, player, dust(TrimMaterials.GOLD), new ItemStack(Items.GLOW_INK_SAC));
		helper.assertTrue(mortar.result(player) instanceof MortarRules.Result.Refused r && r.key().equals(MortarRules.KNOWLEDGE), "glow at 3");
		var ok = mortar.result(survivor(helper, 4));
		helper.assertTrue(ok instanceof MortarRules.Result.Ok o && o.product().glow(), "glow at 4: " + ok);
		helper.succeed();
	}

	@GameTest
	public void breakingTheMortarDropsItAndItsContents(GameTestHelper helper) {
		place(helper);
		ServerPlayer player = survivor(helper, 100);
		insert(helper, player, new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.DIAMOND));
		helper.getLevel().destroyBlock(helper.absolutePos(POS), true);
		List<ItemStack> out = drops(helper);
		helper.assertTrue(out.stream().anyMatch(s -> s.is(Items.GOLD_INGOT)) && out.stream().anyMatch(s -> s.is(Items.DIAMOND))
			&& out.stream().anyMatch(s -> s.is(TrimsGaloreItems.MORTAR_AND_PESTLE.get())), "dropped " + out);
		helper.succeed();
	}

	@GameTest
	public void theMortarItemPlacesTheBlockAndStillCrafts(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ItemStack item = new ItemStack(TrimsGaloreItems.MORTAR_AND_PESTLE.get());
		helper.assertTrue(item.getItem() instanceof BlockItem block && block.getBlock() == Mortars.BLOCK.get(), "not the block's item");
		helper.assertTrue(!item.isDamageableItem(), "the mortar still has durability");
		var holder = level.recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, TrimsGalore.id("mortar_and_pestle")));
		helper.assertTrue(holder.isPresent(), "mortar_and_pestle recipe missing");
		CraftingRecipe craft = (CraftingRecipe) holder.get().value();
		CraftingInput pattern = CraftingInput.of(3, 3, List.of(
			ItemStack.EMPTY, new ItemStack(Items.FLINT), ItemStack.EMPTY,
			new ItemStack(Items.DEEPSLATE), new ItemStack(Items.BOWL), new ItemStack(Items.DEEPSLATE),
			new ItemStack(Items.DEEPSLATE), new ItemStack(Items.DEEPSLATE), new ItemStack(Items.DEEPSLATE)));
		helper.assertTrue(craft.matches(pattern, level), "mortar recipe does not match its pattern");
		helper.assertTrue(craft.assemble(pattern).is(TrimsGaloreItems.MORTAR_AND_PESTLE.get()), "mortar recipe made the wrong item");
		// The crafting-grid mortar recipes are gone.
		for (String id : List.of("mortar_blend", "style_dust", "glow_dust", "special_dust")) {
			ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE, TrimsGalore.id(id));
			helper.assertTrue(level.recipeAccess().byKey(key).isEmpty(), id + " still loaded");
		}
		helper.succeed();
	}

	// ---- blending rules ----

	@GameTest
	public void mortarBlendsOneToEightInputs(GameTestHelper helper) {
		for (int n = 1; n <= 8; n++) {
			ItemStack[] inputs = new ItemStack[n];
			List<DustComposition> expected = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				inputs[i] = new ItemStack(MATERIAL_ITEMS[i]);
				expected.add(DustComposition.of(inputs[i].get(DataComponents.PROVIDES_TRIM_MATERIAL).unwrapKey().orElseThrow()));
			}
			ItemStack out = Grind.out(helper, inputs);
			helper.assertTrue(out.is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getCount() == n, n + " inputs gave " + out);
			helper.assertTrue(DustComposition.blend(expected).equals(out.get(TrimsGaloreComponents.DUST.get())), n + " inputs blended wrongly");
		}
		helper.succeed();
	}

	/** Coal and charcoal provide the coal material (default item component event), so the mortar blends them like any material. */
	@GameTest
	public void coalAndCharcoalAreMaterialsOnTheMortarPath(GameTestHelper helper) {
		ResourceKey<TrimMaterial> coal = CoalMaterial.KEY;
		for (Item item : new Item[] {Items.COAL, Items.CHARCOAL}) {
			ItemStack stack = new ItemStack(item);
			helper.assertTrue(stack.get(DataComponents.PROVIDES_TRIM_MATERIAL) != null
				&& coal.equals(stack.get(DataComponents.PROVIDES_TRIM_MATERIAL).unwrapKey().orElse(null)), item + " does not provide coal");
			ItemStack out = Grind.out(helper, stack, new ItemStack(Items.GOLD_INGOT));
			DustComposition dust = out.get(TrimsGaloreComponents.DUST.get());
			helper.assertTrue(out.getCount() == 2 && dust != null && dust.weight(coal) == 420 && dust.weight(TrimMaterials.GOLD) == 420, item + " blend " + dust);
		}
		helper.succeed();
	}

	@GameTest
	public void dustReblendsWithItem(GameTestHelper helper) {
		ItemStack out = Grind.out(helper, dust(TrimMaterials.GOLD), new ItemStack(Items.DIAMOND));
		DustComposition dust = out.get(TrimsGaloreComponents.DUST.get());
		helper.assertTrue(out.getCount() == 2 && dust != null, "no 2-dust output");
		helper.assertTrue(dust.weight(TrimMaterials.GOLD) == 420 && dust.weight(TrimMaterials.DIAMOND) == 420, "weights " + dust);
		helper.succeed();
	}

	@GameTest
	public void invalidBowlsAreRefused(GameTestHelper helper) {
		helper.assertTrue(MortarRules.CANNOT_GRIND.equals(Grind.refusal(helper, new ItemStack(Items.STICK))), "stick");
		helper.assertTrue(MortarRules.CANNOT_GRIND.equals(Grind.refusal(helper, new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.STICK))), "gold + stick");
		helper.assertTrue(MortarRules.EMPTY.equals(Grind.refusal(helper)), "empty bowl");
		helper.assertTrue(MortarRules.CANNOT_GRIND.equals(Grind.refusal(helper, new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get()))), "dust without component");
		helper.assertTrue(MortarRules.CANNOT_GRIND.equals(Grind.refusal(helper, new ItemStack(TrimsGaloreItems.TRIM_SHARDS.get()))), "shards");
		ItemStack direct = new ItemStack(Items.AMETHYST_SHARD);
		direct.set(DataComponents.PROVIDES_TRIM_MATERIAL, Holder.direct(new TrimMaterial(TrimsGalore.id("direct"), Component.empty())));
		helper.assertTrue(!Grind.matches(helper, direct), "direct-holder material matched");
		helper.succeed();
	}
}
