package io.github.mackle449.trimsgalore.platform.neoforge;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.serialization.Codec;
import io.github.mackle449.trimsgalore.platform.ContentHooks;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;
import net.neoforged.neoforge.common.tooltip.TooltipAppender;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.event.RegisterTooltipAppendersEvent;
import net.neoforged.neoforge.registries.NewDatapackRegistryEvent;

public final class NeoForgeContentHooks implements ContentHooks {
	public NeoForgeContentHooks() {
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T> void registerSyncedDynamicRegistry(ResourceKey<? extends Registry<T>> key, Codec<T> codec) {
		NeoForgeBus.mod().addListener((NewDatapackRegistryEvent event) -> event.worldRegistry((ResourceKey<Registry<T>>) key, codec, codec));
	}

	@Override
	public GameRule<Boolean> booleanGameRule(GameRuleCategory category, boolean defaultValue) {
		// The arguments vanilla's GameRules.registerBoolean passes, without registering.
		return new GameRule<>(category, GameRuleType.BOOL, BoolArgumentType.bool(), GameRuleTypeVisitor::visitBoolean, Codec.BOOL,
			b -> b ? 1 : 0, defaultValue, FeatureFlagSet.of());
	}

	@Override
	public void addToCreativeTab(ResourceKey<CreativeModeTab> tab, List<? extends Supplier<? extends ItemLike>> items) {
		NeoForgeBus.mod().addListener((BuildCreativeModeTabContentsEvent event) -> {
			if (event.getTabKey().equals(tab)) {
				for (Supplier<? extends ItemLike> item : items) {
					event.accept(item.get());
				}
			}
		});
	}

	@Override
	public void addTooltipProvider(Supplier<? extends DataComponentType<? extends TooltipProvider>> type) {
		NeoForgeBus.mod().addListener((RegisterTooltipAppendersEvent event) ->
			event.registerComponentAppenderAfterAll(type, appender(type.get())));
	}

	private static <T extends TooltipProvider> TooltipAppender appender(DataComponentType<T> type) {
		return TooltipAppender.createComponentAppender(type);
	}

	@Override
	public void modifyDefaultComponents(Predicate<Item> items, BiConsumer<DataComponentMap.Builder, HolderLookup.Provider> modifier) {
		NeoForgeBus.mod().addListener((ModifyDefaultComponentsEvent event) -> event.modifyMatching(
			(item, components) -> items.test(item), (builder, registries, key) -> modifier.accept(builder, registries)));
	}
}
