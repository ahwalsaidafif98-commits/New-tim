package io.github.mackle449.trimsgalore;

import io.github.mackle449.trimsgalore.command.TrimsGaloreCommands;
import io.github.mackle449.trimsgalore.journal.Journal;
import io.github.mackle449.trimsgalore.loot.TrimmedLoot;
import io.github.mackle449.trimsgalore.grindstone.ShardRules;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.pricing.DustTuning;
import io.github.mackle449.trimsgalore.pricing.PigmentTable;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.recipe.TrimsGaloreRecipes;
import io.github.mackle449.trimsgalore.station.TrimmingStations;
import io.github.mackle449.trimsgalore.trim.CoalMaterial;
import io.github.mackle449.trimsgalore.trim.TrimStyles;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.tuner.DustTuners;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TrimsGalore {
	public static final String MOD_ID = "trimsgalore";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** Loader-independent initialization; each loader's entrypoint calls it. */
	public static void init() {
		io.github.mackle449.trimsgalore.config.TrimsGaloreConfig.load();
		Services.NETWORK.registerClientbound(
			io.github.mackle449.trimsgalore.config.ConfigSyncPayload.TYPE, io.github.mackle449.trimsgalore.config.ConfigSyncPayload.STREAM_CODEC);
		Services.SERVER_EVENTS.onPlayerJoin(player ->
			Services.NETWORK.send(player,
				new io.github.mackle449.trimsgalore.config.ConfigSyncPayload(io.github.mackle449.trimsgalore.config.TrimsGaloreConfig.useObsidian(),
					io.github.mackle449.trimsgalore.config.TrimsGaloreConfig.requireKnowledge())));
		TrimsGaloreSounds.register();
		TrimStyles.register();
		CoalMaterial.register();
		TrimsGaloreComponents.register();
		io.github.mackle449.trimsgalore.mortar.Mortars.register();
		TrimsGaloreItems.register();
		TrimmingStations.register();
		DustTuners.register();
		TrimsGaloreRecipes.register();
		io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers.register();
		Knowledge.register();
		Journal.register();
		ShardRules.register();
		TrimmedLoot.register();
		PigmentTable.register();
		DustTuning.register();
		TrimsGaloreCommands.register();
		LOGGER.info("Trims Galore initialized");
	}
}
