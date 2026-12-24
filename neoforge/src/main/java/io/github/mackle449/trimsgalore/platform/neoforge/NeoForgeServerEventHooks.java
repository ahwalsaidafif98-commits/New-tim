package io.github.mackle449.trimsgalore.platform.neoforge;

import io.github.mackle449.trimsgalore.platform.ServerEventHooks;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRule;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.GameRuleChangedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class NeoForgeServerEventHooks implements ServerEventHooks {
	public NeoForgeServerEventHooks() {
	}

	@Override
	public void onPlayerJoin(Consumer<ServerPlayer> handler) {
		NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> handler.accept((ServerPlayer) event.getEntity()));
	}

	@Override
	public void onPlayerLeave(Consumer<ServerPlayer> handler) {
		NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> handler.accept((ServerPlayer) event.getEntity()));
	}

	@Override
	public void onServerTickEnd(Consumer<MinecraftServer> handler) {
		NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> handler.accept(event.getServer()));
	}

	/** A null player is the /reload broadcast; a join syncs one player and Fabric's END_DATA_PACK_RELOAD skips joins. */
	@Override
	public void onDataPackReloadEnd(Consumer<MinecraftServer> handler) {
		NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
			if (event.getPlayer() == null) {
				handler.accept(event.getPlayerList().getServer());
			}
		});
	}

	@Override
	public void onGameRuleChange(Supplier<GameRule<Boolean>> rule, Consumer<MinecraftServer> handler) {
		NeoForge.EVENT_BUS.addListener((GameRuleChangedEvent event) -> event.runIfMatching(rule.get(), value -> handler.accept(event.getServer())));
	}
}
