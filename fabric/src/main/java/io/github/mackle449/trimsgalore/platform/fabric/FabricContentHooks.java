package io.github.mackle449.trimsgalore.platform.fabric;

import com.mojang.serialization.Codec;
import io.github.mackle449.trimsgalore.platform.ContentHooks;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.fabricmc.fabric.api.item.v1.ItemComponentTooltipProviderRegistry;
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

public final class FabricContentHooks implements ContentHooks {
	public FabricContentHooks() {
	}

	@Override
	public <T> void registerSyncedDynamicRegistry(ResourceKey<? extends Registry<T>> key, Codec<T> codec) {
		DynamicRegistries.registerSynced(key, codec);
	}

	@Override
	public GameRule<Boolean> booleanGameRule(GameRuleCategory category, boolean defaultValue) {
		return GameRuleBuilder.forBoolean(defaultValue).category(category).build();
	}

	@Override
	public void addToCreativeTab(ResourceKey<CreativeModeTab> tab, List<? extends Supplier<? extends ItemLike>> items) {
		CreativeModeTabEvents.modifyOutputEvent(tab).register(entries -> {
			for (Supplier<? extends ItemLike> item : items) {
				entries.accept(item.get());
			}
		});
	}

	@Override
	public void addTooltipProvider(Supplier<? extends DataComponentType<? extends TooltipProvider>> type) {
		ItemComponentTooltipProviderRegistry.addLast(type.get());
	}

	@Override
	public void modifyDefaultComponents(Predicate<Item> items, BiConsumer<DataComponentMap.Builder, HolderLookup.Provider> modifier) {
		DefaultItemComponentEvents.MODIFY.register(context -> context.modify(items,
			(builder, registries, item) -> modifier.accept(builder, registries)));
	}
}
