package io.github.mackle449.trimsgalore.grindstone;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * Grindstone trim removal. A trimmed piece alone in the grindstone (one item, no second input) with no removable
 * (non-curse) enchantment comes out without either trim component. Taking that result also gives trim shards,
 * put into the player's inventory (dropped at their feet if it is full), and no XP of its own.
 * An enchanted piece takes two grinds (user, 2026-11-25): the first is plain vanilla (enchantments off, curses and
 * trim kept, no shards), the second strips the trim. Merging two pieces is untouched, so a merged result keeps its trim.
 */
public final class Grinding {
	/** Every trim template (vanilla, blank, written). */
	public static final TagKey<Item> TEMPLATES = TagKey.create(Registries.ITEM, TrimsGalore.id("any_trim_templates"));

	private Grinding() {
	}

	/** The one stack in the two inputs if exactly one slot is filled with a single item, else empty. */
	private static ItemStack onlyInput(ItemStack first, ItemStack second) {
		if (first.isEmpty() == second.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack only = first.isEmpty() ? second : first;
		return only.getCount() == 1 ? only : ItemStack.EMPTY;
	}

	/** The stack in the one filled input slot (any count) if it is a trim template, else empty. */
	public static ItemStack loneTemplate(ItemStack first, ItemStack second) {
		if (first.isEmpty() == second.isEmpty()) {
			return ItemStack.EMPTY;
		}
		ItemStack only = first.isEmpty() ? second : first;
		return only.is(TEMPLATES) ? only : ItemStack.EMPTY;
	}

	private static boolean bothTemplates(ItemStack first, ItemStack second) {
		return first.is(TEMPLATES) && second.is(TEMPLATES);
	}

	private static boolean trimmed(ItemStack stack) {
		return stack.has(DataComponents.TRIM) || stack.has(TrimsGaloreComponents.TRIM.get());
	}

	/** Whether vanilla's one-item grind would take an enchantment off {@code stack}: it keeps curses. */
	public static boolean hasRemovableEnchantment(ItemStack stack) {
		return EnchantmentHelper.getEnchantmentsForCrafting(stack).keySet().stream()
			.anyMatch(e -> !e.is(EnchantmentTags.CURSE));
	}

	/** The lone trimmed piece in these inputs, enchanted or not, else empty. */
	public static ItemStack loneTrimmedPiece(ItemStack first, ItemStack second) {
		ItemStack only = onlyInput(first, second);
		return trimmed(only) ? only : ItemStack.EMPTY;
	}

	/**
	 * The piece whose trim this grind strips (client hint and server share the rule): a lone trimmed piece with no
	 * removable enchantment, else empty.
	 */
	public static ItemStack strippedPiece(ItemStack first, ItemStack second) {
		ItemStack piece = loneTrimmedPiece(first, second);
		return hasRemovableEnchantment(piece) ? ItemStack.EMPTY : piece;
	}

	/**
	 * The grindstone result for these inputs: {@code vanilla} (what the menu computed) unless this grind strips a
	 * trim, in which case it is the vanilla result (a curse-only piece's copy) or a plain copy, with the trim removed.
	 */
	public static ItemStack result(ItemStack vanilla, ItemStack first, ItemStack second) {
		ItemStack template = loneTemplate(first, second);
		if (!template.isEmpty()) {
			int shards = ShardRules.current().templateAmount(template);
			return shards == 0 ? ItemStack.EMPTY : new ItemStack(TrimsGaloreItems.TRIM_SHARDS.get(), shards);
		}
		if (bothTemplates(first, second)) {
			return ItemStack.EMPTY;
		}
		ItemStack piece = strippedPiece(first, second);
		if (piece.isEmpty()) {
			return vanilla;
		}
		ItemStack out = vanilla.isEmpty() ? piece.copy() : vanilla; // vanilla's is already a copy
		out.remove(DataComponents.TRIM);
		out.remove(TrimsGaloreComponents.TRIM.get());
		return out;
	}

	/**
	 * Gives the shards for the grindstone's current inputs (call before they are cleared); a no-op unless a trim is
	 * stripped. A lone template that grinds to shards only triggers the advancement: the result item is the shards.
	 */
	public static void giveShards(Player player, Container inputs) {
		ItemStack template = loneTemplate(inputs.getItem(0), inputs.getItem(1));
		if (!template.isEmpty() && ShardRules.current().templateAmount(template) > 0
			&& player instanceof net.minecraft.server.level.ServerPlayer sp) {
			io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers.GRIND_TRIM.get().trigger(sp);
		}
		int amount = ShardRules.current().amount(strippedPiece(inputs.getItem(0), inputs.getItem(1)));
		if (amount > 0 && player instanceof net.minecraft.server.level.ServerPlayer sp) {
			io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers.GRIND_TRIM.get().trigger(sp);
		}
		while (amount > 0) {
			ItemStack shards = new ItemStack(TrimsGaloreItems.TRIM_SHARDS.get(), Math.min(amount, 64));
			amount -= shards.getCount();
			player.getInventory().add(shards);
			if (!shards.isEmpty()) {
				player.drop(shards, false, Prediction.SERVER_ONLY);
			}
		}
	}
}
