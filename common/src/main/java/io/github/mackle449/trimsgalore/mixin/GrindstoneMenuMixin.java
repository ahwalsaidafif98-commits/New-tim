package io.github.mackle449.trimsgalore.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.mackle449.trimsgalore.grindstone.Grinding;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Why: neither Fabric API nor data can change what a grindstone outputs; {@code computeResult} is the one place that
 * builds it. Changes nothing unless a lone trimmed piece is in the grindstone (then the trim is removed).
 */
@Mixin(GrindstoneMenu.class)
public class GrindstoneMenuMixin {
	@ModifyReturnValue(
		method = "computeResult(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;",
		at = @At("RETURN"))
	private ItemStack trimsgalore$removeTrim(ItemStack original, ItemStack first, ItemStack second) {
		return Grinding.result(original, first, second);
	}
}
