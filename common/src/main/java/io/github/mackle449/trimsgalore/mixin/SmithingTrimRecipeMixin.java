package io.github.mackle449.trimsgalore.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Why: no data or API route removes a component from a vanilla recipe's result, and a lingering
 * {@code trimsgalore:trim} would keep winning in TrimResolver over the vanilla trim just applied.
 * Only touches non-empty results, and drops only our component.
 */
@Mixin(SmithingTrimRecipe.class)
public class SmithingTrimRecipeMixin {
	@ModifyReturnValue(method = "applyTrim", at = @At("RETURN"))
	private static ItemStack trimsgalore$dropDustTrim(ItemStack result, ItemStack base, ItemStack addition, Holder<TrimPattern> pattern) {
		if (!result.isEmpty()) {
			result.remove(TrimsGaloreComponents.TRIM.get());
		}
		return result;
	}
}
