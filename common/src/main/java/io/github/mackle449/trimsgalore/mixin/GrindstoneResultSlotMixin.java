package io.github.mackle449.trimsgalore.mixin;

import io.github.mackle449.trimsgalore.grindstone.Grinding;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Why: the grindstone's result slot is an anonymous class and the only place that knows the result was taken (vanilla
 * pays its XP there); no Fabric event covers it. Gives trim shards for a ground trim before the inputs are
 * cleared; nothing otherwise. Server side only.
 */
@Mixin(targets = "net.minecraft.world.inventory.GrindstoneMenu$4")
public class GrindstoneResultSlotMixin {
	@Shadow
	@Final
	GrindstoneMenu this$0;

	@Inject(method = "onTake", at = @At("HEAD"))
	private void trimsgalore$giveShards(Player player, ItemStack taken, CallbackInfo ci) {
		if (player instanceof ServerPlayer) {
			Grinding.giveShards(player, this.this$0.repairSlots);
		}
	}
}
