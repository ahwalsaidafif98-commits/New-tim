package io.github.mackle449.trimsgalore.platform;

import java.util.function.BiConsumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Loader hooks for play-phase payloads. */
public interface NetworkHooks {
	/** Registers a client-to-server payload and its handler, which runs on the server thread. */
	<T extends CustomPacketPayload> void registerServerbound(CustomPacketPayload.Type<T> type,
			StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> handler);

	/** Registers a server-to-client payload type only; client receivers are registered client side. */
	<T extends CustomPacketPayload> void registerClientbound(CustomPacketPayload.Type<T> type,
			StreamCodec<? super RegistryFriendlyByteBuf, T> codec);

	/** Sends a registered clientbound payload to the player. */
	void send(ServerPlayer player, CustomPacketPayload payload);
}
