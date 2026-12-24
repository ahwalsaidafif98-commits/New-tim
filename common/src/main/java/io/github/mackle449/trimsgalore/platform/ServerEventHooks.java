package io.github.mackle449.trimsgalore.platform;

import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRule;

/** Loader hooks for server events. */
public interface ServerEventHooks {
	/** Runs the handler when a player joins. */
	void onPlayerJoin(Consumer<ServerPlayer> handler);

	/** Runs the handler when a player disconnects. */
	void onPlayerLeave(Consumer<ServerPlayer> handler);

	/** Runs the handler at the end of every server tick. */
	void onServerTickEnd(Consumer<MinecraftServer> handler);

	/** Runs the handler after data packs finish reloading, whether or not the reload succeeded. */
	void onDataPackReloadEnd(Consumer<MinecraftServer> handler);

	/**
	 * Runs the handler when the game rule's value changes. Pass the {@code Registered}; implementations call
	 * {@code get()} when allowed.
	 */
	void onGameRuleChange(Supplier<GameRule<Boolean>> rule, Consumer<MinecraftServer> handler);
}
