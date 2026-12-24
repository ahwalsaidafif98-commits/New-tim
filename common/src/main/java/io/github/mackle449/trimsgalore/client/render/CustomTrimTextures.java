package io.github.mackle449.trimsgalore.client.render;

import io.github.mackle449.trimsgalore.client.render.design.DesignTextureCache;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingTrims;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedPipeline;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/** Static holder for the shared custom trim texture cache (created lazily on the render thread). */
public final class CustomTrimTextures {
	private static CustomTrimTextureCache instance;

	private CustomTrimTextures() {
	}

	public static synchronized CustomTrimTextureCache cache() {
		if (instance == null) {
			instance = new CustomTrimTextureCache(Minecraft.getInstance().getTextureManager());
		}
		return instance;
	}

	/**
	 * End of a client tick, between frames: closes the trim textures retired since the last one (the cache's and
	 * Echoing's per-wearer ones) and ages Voided's color strips.
	 */
	public static synchronized void releaseRetired() {
		if (instance != null) {
			instance.releaseRetired();
		}
		EchoingTrims.releaseRetired(Minecraft.getInstance());
		VoidedPipeline.endTick();
	}

	/**
	 * Reload listener: drops every runtime texture (and memoized blend palette) so rebuilt resources are picked up,
	 * forgets the loaded lava and Voided's meshes.
	 */
	public static ResourceManagerReloadListener reloadListener() {
		return (ResourceManager manager) -> {
			synchronized (CustomTrimTextures.class) {
				if (instance != null) {
					instance.clear();
				}
			}
			DesignTextureCache.shared().clear();
			BlendPaletteResolver.clear();
			LavaAnimations.reload();
			SpecialPresets.reload();
			VoidedRenderer.clearCaches();
			EchoingTrims.reset(Minecraft.getInstance());
		};
	}
}
