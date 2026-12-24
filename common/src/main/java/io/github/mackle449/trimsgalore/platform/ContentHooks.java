package io.github.mackle449.trimsgalore.platform;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/** Loader hooks that add content to vanilla systems. */
public interface ContentHooks {
	/** Registers a dynamic registry that is loaded from data packs and synced to clients. */
	<T> void registerSyncedDynamicRegistry(ResourceKey<? extends Registry<T>> key, Codec<T> codec);

	/** Builds a boolean game rule without registering it; register it in {@code Registries.GAME_RULE}. */
	GameRule<Boolean> booleanGameRule(GameRuleCategory category, boolean defaultValue);

	/**
	 * Appends the items to the end of the creative tab, in list order. Pass the {@code Registered}; implementations
	 * call {@code get()} when allowed.
	 */
	void addToCreativeTab(ResourceKey<CreativeModeTab> tab, List<? extends Supplier<? extends ItemLike>> items);

	/**
	 * Appends a component type that renders its own tooltip line, after the ones already added. Pass the
	 * {@code Registered}; implementations call {@code get()} when allowed.
	 */
	void addTooltipProvider(Supplier<? extends DataComponentType<? extends TooltipProvider>> type);

	/** Edits the default components of every item the predicate accepts. */
	void modifyDefaultComponents(Predicate<Item> items, BiConsumer<DataComponentMap.Builder, HolderLookup.Provider> modifier);
}
