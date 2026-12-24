package io.github.mackle449.trimsgalore.neoforge;

import io.github.mackle449.trimsgalore.client.TrimsGaloreClient;
import io.github.mackle449.trimsgalore.client.config.ClientEffectsCommand;
import io.github.mackle449.trimsgalore.platform.neoforge.NeoForgeBus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/** The NeoForge client entrypoint: the shared client init, then NeoForge-only client registrations, while the mod bus is open. */
@Mod(value = "trimsgalore", dist = Dist.CLIENT)
public class TrimsGaloreNeoForgeClient {
	public TrimsGaloreNeoForgeClient(IEventBus modBus, ModContainer container) {
		NeoForgeBus.MOD = modBus;
		try {
			TrimsGaloreClient.init();
			ClientEffectsCommand.register();
		} finally {
			NeoForgeBus.MOD = null;
		}
	}
}
