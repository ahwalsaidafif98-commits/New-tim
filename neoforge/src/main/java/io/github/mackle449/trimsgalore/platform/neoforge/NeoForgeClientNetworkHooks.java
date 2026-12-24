package io.github.mackle449.trimsgalore.platform.neoforge;

import io.github.mackle449.trimsgalore.platform.ClientNetworkHooks;
import java.util.function.Consumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** Handlers for the clientbound types {@link NeoForgeNetworkHooks#registerClientbound} declared without one. */
public final class NeoForgeClientNetworkHooks implements ClientNetworkHooks {
	@Override
	public <T extends CustomPacketPayload> void registerReceiver(CustomPacketPayload.Type<T> type, Consumer<T> handler) {
		NeoForgeBus.mod().addListener((RegisterClientPayloadHandlersEvent event) ->
			event.register(type, (payload, context) -> handler.accept(payload)));
	}

	@Override
	public void sendToServer(CustomPacketPayload payload) {
		ClientPacketDistributor.sendToServer(payload);
	}
}
