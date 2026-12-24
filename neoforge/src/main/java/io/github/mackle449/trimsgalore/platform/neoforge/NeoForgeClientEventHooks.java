package io.github.mackle449.trimsgalore.platform.neoforge;

import io.github.mackle449.trimsgalore.platform.ClientEventHooks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

public final class NeoForgeClientEventHooks implements ClientEventHooks {
	/** Per screen instance, as Fabric's {@code ScreenEvents.afterExtract(screen)}; weak so closed screens drop out. */
	private final Map<Screen, List<ScreenExtract>> screenExtracts = new WeakHashMap<>();

	public NeoForgeClientEventHooks() {
		// Fabric resets a screen's events on each init (resize), so callers re-register in onScreenAfterInit.
		NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Pre event) -> screenExtracts.remove(event.getScreen()));
		NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) -> {
			List<ScreenExtract> callbacks = screenExtracts.get(event.getScreen());
			if (callbacks != null) {
				for (ScreenExtract callback : callbacks) {
					callback.extract(event.getScreen(), event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), event.getPartialTick());
				}
			}
		});
	}

	@Override
	public void onClientStarted(Consumer<Minecraft> listener) {
		NeoForge.EVENT_BUS.addListener((ClientStartedEvent event) -> listener.accept(event.getClient()));
	}

	@Override
	public void onClientTickEnd(Consumer<Minecraft> listener) {
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> listener.accept(Minecraft.getInstance()));
	}

	@Override
	public void onJoin(Consumer<Minecraft> listener) {
		NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> listener.accept(Minecraft.getInstance()));
	}

	@Override
	public void onDisconnect(Consumer<Minecraft> listener) {
		NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> listener.accept(Minecraft.getInstance()));
	}

	@Override
	public void onAttackEntity(BiConsumer<Player, Entity> listener) {
		NeoForge.EVENT_BUS.addListener((AttackEntityEvent event) -> listener.accept(event.getEntity(), event.getTarget()));
	}

	@Override
	public void onScreenAfterInit(Consumer<Screen> listener) {
		NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) -> listener.accept(event.getScreen()));
	}

	@Override
	public void afterScreenExtract(Screen screen, ScreenExtract callback) {
		screenExtracts.computeIfAbsent(screen, s -> new ArrayList<>()).add(callback);
	}

	@Override
	public void onLevelExtractionEnd(Runnable listener) {
		NeoForge.EVENT_BUS.addListener((ExtractLevelRenderStateEvent event) -> listener.run());
	}
}
