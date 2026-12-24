package io.github.mackle449.trimsgalore.platform.neoforge;

import io.github.mackle449.trimsgalore.platform.NetworkHooks;
import java.util.function.BiConsumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class NeoForgeNetworkHooks implements NetworkHooks {
	private static final String VERSION = "1";

	public NeoForgeNetworkHooks() {
	}

	@Override
	public <T extends CustomPacketPayload> void registerServerbound(CustomPacketPayload.Type<T> type,
			StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> handler) {
		NeoForgeBus.mod().addListener((RegisterPayloadHandlersEvent event) -> event.registrar(VERSION)
			.playToServer(type, codec, (payload, context) -> handler.accept(payload, (ServerPlayer) context.player())));
	}

	/** No handler here: the client registers its own (A3b). */
	@Override
	public <T extends CustomPacketPayload> void registerClientbound(CustomPacketPayload.Type<T> type,
			StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		NeoForgeBus.mod().addListener((RegisterPayloadHandlersEvent event) -> event.registrar(VERSION).playToClient(type, codec));
	}

	@Override
	public void send(ServerPlayer player, CustomPacketPayload payload) {
		PacketDistributor.sendToPlayer(player, payload);
	}
}
