package io.github.mackle449.trimsgalore.platform.fabric;

import io.github.mackle449.trimsgalore.platform.ServerEventHooks;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRule;

public final class FabricServerEventHooks implements ServerEventHooks {
	public FabricServerEventHooks() {
	}

	@Override
	public void onPlayerJoin(Consumer<ServerPlayer> handler) {
		ServerPlayConnectionEvents.JOIN.register((connection, sender, server) -> handler.accept(connection.getPlayer()));
	}

	@Override
	public void onPlayerLeave(Consumer<ServerPlayer> handler) {
		ServerPlayConnectionEvents.DISCONNECT.register((connection, server) -> handler.accept(connection.getPlayer()));
	}

	@Override
	public void onServerTickEnd(Consumer<MinecraftServer> handler) {
		ServerTickEvents.END_SERVER_TICK.register(handler::accept);
	}

	@Override
	public void onDataPackReloadEnd(Consumer<MinecraftServer> handler) {
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> handler.accept(server));
	}

	@Override
	public void onGameRuleChange(Supplier<GameRule<Boolean>> rule, Consumer<MinecraftServer> handler) {
		GameRuleEvents.changeCallback(rule.get()).register((value, server) -> handler.accept(server));
	}
}
