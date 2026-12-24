package io.github.mackle449.trimsgalore.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.mackle449.trimsgalore.grindstone.Grinding;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Why: vanilla input slots only take damageable or enchanted items; no data or API route adds templates.
 * Both input slots also take any trim template (both sides' menus must agree, so this is a common mixin).
 */
@Mixin(targets = {"net.minecraft.world.inventory.GrindstoneMenu$2", "net.minecraft.world.inventory.GrindstoneMenu$3"})
public class GrindstoneInputSlotMixin {
	@ModifyReturnValue(method = "mayPlace(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"))
	private boolean trimsgalore$acceptTemplates(boolean original, ItemStack stack) {
		return original || stack.is(Grinding.TEMPLATES);
	}
}
