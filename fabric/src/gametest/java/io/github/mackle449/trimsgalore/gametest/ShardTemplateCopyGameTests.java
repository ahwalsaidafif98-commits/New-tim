package io.github.mackle449.trimsgalore.gametest;

import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import java.util.Arrays;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** Shaped template copy: template over its vanilla copy block, a trim shard in each bottom corner -> 2 templates. */
public class ShardTemplateCopyGameTests {
	/** Crafts a 3x3 grid filled in slot order; null and missing slots are empty. */
	private static Optional<ItemStack> craft(GameTestHelper helper, Item... slots) {
		ItemStack[] grid = new ItemStack[9];
		Arrays.setAll(grid, i -> i < slots.length && slots[i] != null ? new ItemStack(slots[i]) : ItemStack.EMPTY);
		CraftingInput input = CraftingInput.of(3, 3, Arrays.asList(grid));
		return helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
			.map(h -> h.value().assemble(input));
	}

	/** The recipe's layout, which fills the whole grid: " T " / " B " / "S S". */
	private static Optional<ItemStack> craftShaped(GameTestHelper helper, Item template, Item block, Item left, Item right) {
		return craft(helper, null, template, null, null, block, null, left, null, right);
	}

	@GameTest
	public void shardCopiesVanillaTemplate(GameTestHelper helper) {
		Item shard = TrimsGaloreItems.TRIM_SHARDS.get();
		Item[][] pairs = {{Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE, Items.COBBLESTONE},
			{Items.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE, Items.SANDSTONE}};
		for (Item[] pair : pairs) {
			ItemStack out = craftShaped(helper, pair[0], pair[1], shard, shard).orElse(null);
			helper.assertTrue(out != null, pair[0] + " + " + pair[1] + " did not match");
			helper.assertTrue(out.is(pair[0]) && out.getCount() == 2, "crafted " + out);
		}
		helper.succeed();
	}

	@GameTest
	public void copyNeedsShardAndRightTemplate(GameTestHelper helper) {
		Item shard = TrimsGaloreItems.TRIM_SHARDS.get();
		Item sentry = Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE;
		helper.assertTrue(craftShaped(helper, sentry, Items.COBBLESTONE, null, null).isEmpty(), "matched without a shard");
		helper.assertTrue(craftShaped(helper, sentry, Items.COBBLESTONE, shard, null).isEmpty(), "matched with one shard");
		helper.assertTrue(craftShaped(helper, TrimsGaloreItems.BLANK_TRIM_TEMPLATE.get(), Items.COBBLESTONE, shard, shard).isEmpty(),
			"blank template matched");
		helper.assertTrue(craftShaped(helper, sentry, Items.SANDSTONE, shard, shard).isEmpty(), "wrong block matched");
		helper.succeed();
	}

	@GameTest
	public void looseLayoutDoesNotCopy(GameTestHelper helper) {
		Item s = TrimsGaloreItems.TRIM_SHARDS.get();
		Item t = Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE;
		Item b = Items.COBBLESTONE;
		helper.assertTrue(craft(helper, t, b, s, s).isEmpty(), "filled in order matched");
		helper.assertTrue(craft(helper, t, b, null, s, s).isEmpty(), "2x2 square matched");
		helper.assertTrue(craft(helper, null, t, null, s, b, s).isEmpty(), "two-row T in the top rows matched");
		helper.assertTrue(craft(helper, null, null, null, null, t, null, s, b, s).isEmpty(), "two-row T in the bottom rows matched");
		helper.assertTrue(craft(helper, null, b, null, null, t, null, s, null, s).isEmpty(), "template and block swapped matched");
		helper.succeed();
	}
}
