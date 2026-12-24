package io.github.mackle449.trimsgalore.fabric;

import io.github.mackle449.trimsgalore.client.TrimsGaloreClient;
import io.github.mackle449.trimsgalore.client.config.ClientEffectsCommand;
import io.github.mackle449.trimsgalore.client.model.TrimmedArmorModels;
import net.fabricmc.api.ClientModInitializer;

/** Fabric client entrypoint: the shared client init, then the Fabric-only registrations. */
public final class TrimsGaloreFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		TrimsGaloreClient.init();
		ClientEffectsCommand.register();
		TrimmedArmorModels.register();
	}
}
