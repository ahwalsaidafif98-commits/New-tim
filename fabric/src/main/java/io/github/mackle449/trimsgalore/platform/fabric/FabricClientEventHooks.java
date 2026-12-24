package io.github.mackle449.trimsgalore.platform.fabric;

import io.github.mackle449.trimsgalore.platform.ClientEventHooks;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class FabricClientEventHooks implements ClientEventHooks {
	@Override
	public void onClientStarted(Consumer<Minecraft> listener) {
		ClientLifecycleEvents.CLIENT_STARTED.register(listener::accept);
	}

	@Override
	public void onClientTickEnd(Consumer<Minecraft> listener) {
		ClientTickEvents.END_CLIENT_TICK.register(listener::accept);
	}

	@Override
	public void onJoin(Consumer<Minecraft> listener) {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> listener.accept(client));
	}

	@Override
	public void onDisconnect(Consumer<Minecraft> listener) {
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> listener.accept(client));
	}

	@Override
	public void onAttackEntity(BiConsumer<Player, Entity> listener) {
		AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
			listener.accept(player, target);
			return InteractionResult.PASS;
		});
	}

	@Override
	public void onScreenAfterInit(Consumer<Screen> listener) {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> listener.accept(screen));
	}

	@Override
	public void afterScreenExtract(Screen screen, ScreenExtract callback) {
		ScreenEvents.afterExtract(screen).register(callback::extract);
	}

	@Override
	public void onLevelExtractionEnd(Runnable listener) {
		LevelExtractionEvents.END_EXTRACTION.register(context -> listener.run());
	}
}
