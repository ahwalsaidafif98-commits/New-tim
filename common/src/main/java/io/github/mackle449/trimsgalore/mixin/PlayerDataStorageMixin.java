package io.github.mackle449.trimsgalore.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.mackle449.trimsgalore.platform.SaveCarryOver;
import io.github.mackle449.trimsgalore.platform.Services;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Why: a world moved between Fabric and NeoForge keeps our player data only if the other loader's attachments move
 * before either loader deserializes the tag; no API sees the raw player tag. Server side only.
 */
@Mixin(PlayerDataStorage.class)
public class PlayerDataStorageMixin {
	// Moves our player attachments saved by the other loader; no API sees the raw player tag before attachments load.
	@ModifyReturnValue(method = "load", at = @At("RETURN"))
	private Optional<CompoundTag> trimsgalore$carryOver(Optional<CompoundTag> original) {
		original.ifPresent(tag -> SaveCarryOver.migrate(tag, Services.PLAYER_DATA.saveLayout()));
		return original;
	}
}
