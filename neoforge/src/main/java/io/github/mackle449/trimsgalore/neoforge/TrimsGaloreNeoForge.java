package io.github.mackle449.trimsgalore.neoforge;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.neoforge.config.ConfigFlagCondition;
import io.github.mackle449.trimsgalore.platform.neoforge.NeoForgeBus;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/** The NeoForge entrypoint: common init, then NeoForge-only registrations, all while the mod bus is open to hooks. */
@Mod("trimsgalore")
public class TrimsGaloreNeoForge {
	public TrimsGaloreNeoForge(IEventBus modBus, ModContainer container) {
		NeoForgeBus.MOD = modBus;
		try {
			TrimsGalore.init();
			ConfigFlagCondition.register();
		} finally {
			NeoForgeBus.MOD = null;
		}
	}
}
