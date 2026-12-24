package io.github.mackle449.trimsgalore.platform.neoforge;

import com.mojang.brigadier.CommandDispatcher;
import io.github.mackle449.trimsgalore.platform.DataHooks;
import io.github.mackle449.trimsgalore.platform.LootModifier;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class NeoForgeDataHooks implements DataHooks {
	public NeoForgeDataHooks() {
	}

	@Override
	public void registerServerReloadListener(Identifier id, PreparableReloadListener listener) {
		NeoForge.EVENT_BUS.addListener((AddServerReloadListenersEvent event) -> event.addListener(id, listener));
	}

	@Override
	public void registerCommands(BiConsumer<CommandDispatcher<CommandSourceStack>, CommandBuildContext> registrar) {
		NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> registrar.accept(event.getDispatcher(), event.getBuildContext()));
	}

	/** No load source on NeoForge, so unlike Fabric every table gets the pools, even one another mod replaced. */
	@Override
	public void modifyLootTables(LootModifier modifier) {
		NeoForge.EVENT_BUS.addListener((LootTableLoadEvent event) ->
			modifier.modify(event.getKey(), event.getTable()::addPool, new Lookups(event.getRegistries())));
	}

	/**
	 * The event's getters as the {@code HolderLookup.Provider} our {@link LootModifier} takes. TrimmedLoot only builds
	 * RegistryOps from it, and RegistryOps only uses the result of {@code lookup} as a {@code HolderGetter}, so the
	 * getters pass through unchecked (the loot table registry itself is still loading: a getter, not a lookup).
	 */
	private record Lookups(HolderGetter.Provider getters) implements HolderLookup.Provider {
		@Override
		public Stream<ResourceKey<? extends Registry<?>>> listRegistryKeys() {
			throw new UnsupportedOperationException("Loot table load registries cannot be listed");
		}

		@Override
		@SuppressWarnings({"unchecked", "rawtypes"})
		public <T> Optional<? extends HolderLookup.RegistryLookup<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
			return (Optional) getters.lookup(key);
		}
	}
}
