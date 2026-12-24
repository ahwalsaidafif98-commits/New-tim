package io.github.mackle449.trimsgalore.fabric;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.config.ConfigFlagCondition;
import net.fabricmc.api.ModInitializer;

/** The Fabric entrypoint: common init, then Fabric-only registrations. */
public class TrimsGaloreFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		TrimsGalore.init();
		// Needs the config that init() loads; data packs use the condition later, at server start.
		ConfigFlagCondition.register();
	}
}
