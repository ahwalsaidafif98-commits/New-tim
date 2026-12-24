package io.github.mackle449.trimsgalore.platform;

import java.util.function.Consumer;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;

/** Adds pools to a loot table as it loads. */
@FunctionalInterface
public interface LootModifier {
	/** Called once per loading loot table; {@code addPool} appends a pool to it. */
	void modify(ResourceKey<LootTable> key, Consumer<LootPool> addPool, HolderLookup.Provider registries);
}
