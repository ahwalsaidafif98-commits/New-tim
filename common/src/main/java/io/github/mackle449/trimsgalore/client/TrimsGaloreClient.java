package io.github.mackle449.trimsgalore.client;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.journal.JournalScreen;
import io.github.mackle449.trimsgalore.client.mortar.MortarRenderer;
import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.CustomTrimTextures;
import io.github.mackle449.trimsgalore.client.render.ScaledGuiItems;
import io.github.mackle449.trimsgalore.client.render.echoing.EchoingSounds;
import io.github.mackle449.trimsgalore.client.render.voided.VoidedRenderer;
import io.github.mackle449.trimsgalore.client.station.TrimmingStationScreen;
import io.github.mackle449.trimsgalore.config.ConfigSyncPayload;
import io.github.mackle449.trimsgalore.config.TrimsGaloreConfig;
import io.github.mackle449.trimsgalore.grindstone.ShardRules;
import io.github.mackle449.trimsgalore.grindstone.ShardRulesPayload;
import io.github.mackle449.trimsgalore.item.TrimmingJournalItem;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevelsPayload;
import io.github.mackle449.trimsgalore.mortar.Mortars;
import io.github.mackle449.trimsgalore.platform.ClientServices;
import io.github.mackle449.trimsgalore.station.TrimmingStations;

public final class TrimsGaloreClient {
	private TrimsGaloreClient() {
	}

	/** Shared client init; each loader's client entrypoint calls it, then its own loader-only registrations. */
	public static void init() {
		// Client options (config/trimsgalore-client.json): reduce trim effects, toggled by /trimsgalore_client effects.
		io.github.mackle449.trimsgalore.client.config.TrimsGaloreClientConfig.load();
		ClientServices.RENDER.registerReloadListener(TrimsGalore.id("custom_trim_textures"), CustomTrimTextures.reloadListener());
		// Blend palettes honor equipment trim_overrides; vanilla's equipment assets aren't reachable, so we load a copy.
		ClientServices.RENDER.registerReloadListener(TrimsGalore.id("blend_equipment_assets"), BlendPaletteResolver.overrideAssets());
		// Runtime trim textures retired during a frame close between frames, once nothing submitted can still draw them.
		ClientServices.EVENTS.onClientTickEnd(client -> CustomTrimTextures.releaseRetired());
		// Voided under shader packs: stars drawn offscreen by our shader before the world pass (Iris swaps programs only in it).
		ClientServices.EVENTS.onLevelExtractionEnd(VoidedRenderer::drawPackStars);
		// Enlarged GUI icons render at their drawn size (vanilla's item atlas would blow up Voided's stars).
		ClientServices.RENDER.registerPictureInPictureRenderer(ScaledGuiItems.Renderer::new);
		MortarRenderer.init();
		ClientServices.RENDER.registerBlockEntityRenderer(Mortars.BLOCK_ENTITY, MortarRenderer::new);
		// Echoing blooms: client sound listener, local attack input, hits, per-tick pruning (looks only, no packets).
		EchoingSounds.register();
		ClientServices.RENDER.registerMenuScreen(TrimmingStations.MENU, TrimmingStationScreen::new);
		io.github.mackle449.trimsgalore.client.tuner.TunerClient.register();
		io.github.mackle449.trimsgalore.client.grindstone.GrindstoneHint.register();
		// The journal is only a view of player data: using the item opens the screen, no menu. Levels come from the server.
		TrimmingJournalItem.clientOpener = JournalScreen::open;
		ClientServices.NETWORK.registerReceiver(KnowledgeLevelsPayload.TYPE, payload -> KnowledgeLevels.setSynced(payload.levels()));
		ClientServices.NETWORK.registerReceiver(ShardRulesPayload.TYPE, payload -> ShardRules.setSynced(payload.rules()));
		ClientServices.NETWORK.registerReceiver(ConfigSyncPayload.TYPE,
			payload -> TrimsGaloreConfig.setSynced(payload.useObsidian(), payload.requireKnowledge()));
		ClientServices.EVENTS.onDisconnect(client -> TrimsGaloreConfig.setSynced(false, true));
		// GUI memory is per session: forget it when the player leaves the world.
		ClientServices.EVENTS.onDisconnect(client -> GuiMemory.clear());
		// A screen open at disconnect can re-fill the holder in removed() after the clear above, so clear on join too.
		ClientServices.EVENTS.onJoin(client -> GuiMemory.clear());
		// Dev only: -Dtrimsgalore.sceneShots=<dir> captures the loader match scene, then quits.
		DevSceneCapture.registerIfRequested();
		TrimsGalore.LOGGER.info("Trims Galore client initialized");
	}
}
