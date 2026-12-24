package io.github.mackle449.trimsgalore.platform.fabric;

import com.mojang.serialization.Codec;
import io.github.mackle449.trimsgalore.platform.PlayerData;
import io.github.mackle449.trimsgalore.platform.PlayerDataHooks;
import io.github.mackle449.trimsgalore.platform.SaveCarryOver;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

public final class FabricPlayerDataHooks implements PlayerDataHooks {
	public FabricPlayerDataHooks() {
	}

	@Override
	public <T> PlayerData<T> create(Identifier id, Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec, T empty) {
		AttachmentType<T> type = AttachmentRegistry.create(id, builder -> builder
			.persistent(codec)
			.copyOnDeath()
			.syncWith(streamCodec, AttachmentSyncPredicate.targetOnly()));
		return new FabricPlayerData<>(type, empty);
	}

	@Override
	public SaveCarryOver.SaveLayout saveLayout() {
		return SaveCarryOver.FABRIC;
	}

	private record FabricPlayerData<T>(AttachmentType<T> type, T empty) implements PlayerData<T> {
		@Override
		public T get(Player player) {
			return player.getAttachedOrElse(type, empty);
		}

		@Override
		public void set(Player player, T value) {
			player.setAttached(type, value);
		}
	}
}
