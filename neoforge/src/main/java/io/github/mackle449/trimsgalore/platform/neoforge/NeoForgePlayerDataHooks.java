package io.github.mackle449.trimsgalore.platform.neoforge;

import com.mojang.serialization.Codec;
import io.github.mackle449.trimsgalore.platform.PlayerData;
import io.github.mackle449.trimsgalore.platform.PlayerDataHooks;
import io.github.mackle449.trimsgalore.platform.Registered;
import io.github.mackle449.trimsgalore.platform.SaveCarryOver;
import io.github.mackle449.trimsgalore.platform.Services;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class NeoForgePlayerDataHooks implements PlayerDataHooks {
	public NeoForgePlayerDataHooks() {
	}

	@Override
	public <T> PlayerData<T> create(Identifier id, Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec, T empty) {
		Registered<AttachmentType<T>> type = Services.REGISTRATION.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, id,
			() -> AttachmentType.builder(() -> empty)
				.serialize(codec.fieldOf("v"))
				.copyOnDeath()
				.sync((holder, to) -> holder == to, streamCodec)
				.build());
		return new NeoForgePlayerData<>(type, empty);
	}

	@Override
	public SaveCarryOver.SaveLayout saveLayout() {
		return SaveCarryOver.NEOFORGE;
	}

	private record NeoForgePlayerData<T>(Registered<AttachmentType<T>> type, T empty) implements PlayerData<T> {
		@Override
		public T get(Player player) {
			// hasData first: getData would attach (and later save) the empty value, which Fabric's getAttachedOrElse does not.
			return player.hasData(type.get()) ? player.getData(type.get()) : empty;
		}

		@Override
		public void set(Player player, T value) {
			player.setData(type.get(), value);
		}
	}
}
