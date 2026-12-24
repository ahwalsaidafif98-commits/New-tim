package io.github.mackle449.trimsgalore.platform;

import com.mojang.brigadier.CommandDispatcher;
import java.util.function.BiConsumer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;

/** Loader hooks into data loading and server commands. */
public interface DataHooks {
	/** Registers a listener that reloads with the server data packs. */
	void registerServerReloadListener(Identifier id, PreparableReloadListener listener);

	/** Registers commands whenever the server builds its command tree. */
	void registerCommands(BiConsumer<CommandDispatcher<CommandSourceStack>, CommandBuildContext> registrar);

	/** Lets the modifier add pools to loot tables as they load. */
	void modifyLootTables(LootModifier modifier);
}
