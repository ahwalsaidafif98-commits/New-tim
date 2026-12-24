package io.github.mackle449.trimsgalore.platform.fabric;

import com.mojang.brigadier.CommandDispatcher;
import io.github.mackle449.trimsgalore.platform.DataHooks;
import io.github.mackle449.trimsgalore.platform.LootModifier;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableSource;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;

public final class FabricDataHooks implements DataHooks {
	public FabricDataHooks() {
	}

	@Override
	public void registerServerReloadListener(Identifier id, PreparableReloadListener listener) {
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(id, listener);
	}

	@Override
	public void registerCommands(BiConsumer<CommandDispatcher<CommandSourceStack>, CommandBuildContext> registrar) {
		CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> registrar.accept(dispatcher, context));
	}

	@Override
	public void modifyLootTables(LootModifier modifier) {
		LootTableEvents.MODIFY.register((key, builder, source, registries) -> {
			// A table is skipped only when another mod replaced it (REPLACED); vanilla's feature packs count
			// (the experimental trade_rebalance pack ships its own pillager_outpost and ancient_city, which Fabric
			// reports as DATA_PACK), so a builtin-only check would silently skip them.
			if (source == LootTableSource.REPLACED) {
				return;
			}
			modifier.modify(key, builder::pool, registries);
		});
	}
}
