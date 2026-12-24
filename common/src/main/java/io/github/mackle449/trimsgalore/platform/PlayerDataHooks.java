package io.github.mackle449.trimsgalore.platform;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/** Loader hooks for per-player saved data. */
public interface PlayerDataHooks {
	/**
	 * Creates player data that is saved under {@code id}, kept on death and synced to the owning player only; call
	 * from a static initializer, use {@code get}/{@code set} only after init.
	 */
	<T> PlayerData<T> create(Identifier id, Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> streamCodec, T empty);

	/** Where this loader keeps attachments in the player tag. */
	SaveCarryOver.SaveLayout saveLayout();
}
