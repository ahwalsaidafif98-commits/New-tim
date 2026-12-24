package io.github.mackle449.trimsgalore.item;

import java.util.function.Supplier;
import io.github.mackle449.trimsgalore.platform.Registered;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.mortar.Mortars;
import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;

public final class TrimsGaloreItems {
	public static final Registered<Item> TRIMMING_DUST = register("trimming_dust", Item::new, () -> new Item.Properties());
	/** Places the mortar block, where every dust recipe happens ({@code MortarRules}); no durability. */
	public static final Registered<Item> MORTAR_AND_PESTLE =
		register(Mortars.NAME, p -> new BlockItem(Mortars.BLOCK.get(), p), () -> new Item.Properties().component(DataComponents.LORE,
			new ItemLore(List.of(Component.translatable("item.trimsgalore.mortar_and_pestle.tooltip")
				.withStyle(Style.EMPTY.withColor(ChatFormatting.GRAY).withItalic(false))))));

	/** Only source: grinding a trim off armor at a grindstone (see {@code Grinding}). */
	public static final Registered<Item> TRIM_SHARDS = register("trim_shards", Item::new, () -> new Item.Properties());

	/** Diamond + 4 shards; a gem + an additive (or a styled colored dust) makes special dust (see {@code MortarRules}). */
	public static final Registered<Item> STYLISH_GEM = register("stylish_gem", Item::new, () -> new Item.Properties());

	/** Crafted from a netherite upgrade template and later-game materials; the trimming station (step 3) writes it. */
	public static final Registered<Item> BLANK_TRIM_TEMPLATE = register("blank_trim_template", Item::new, () -> new Item.Properties());
	/**
	 * Carries {@code trimsgalore:design}; smithing uses it up, the copy recipe duplicates it. Always glints (like a
	 * written book); its item name is the design's name (see {@link WrittenTrimTemplateItem}).
	 */
	public static final Registered<Item> WRITTEN_TRIM_TEMPLATE = register("written_trim_template", WrittenTrimTemplateItem::new,
		() -> new Item.Properties()
			.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
			// The name is the title and the item type is the subtitle, so the design's own name line is hidden here.
			.component(DataComponents.TOOLTIP_DISPLAY,
				new TooltipDisplay(false, new LinkedHashSet<>(List.of(TrimsGaloreComponents.DESIGN.get())))));

	/** A view of the player's knowledge and saved dusts (never carried state); using it opens the screen on the client. */
	public static final Registered<Item> TRIMMING_JOURNAL = register("trimming_journal", TrimmingJournalItem::new, () -> new Item.Properties().stacksTo(1));

	private TrimsGaloreItems() {
	}

	private static Registered<Item> register(String name, Function<Item.Properties, Item> factory, Supplier<Item.Properties> properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, TrimsGalore.id(name));
		return Services.REGISTRATION.register(Registries.ITEM, key.identifier(), () -> factory.apply(properties.get().setId(key)));
	}

	/** Forces class initialization, which registers the items, and adds them to the creative tabs. */
	public static void register() {
		Services.CONTENT.addToCreativeTab(
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("ingredients")),
			List.of(TRIMMING_DUST, BLANK_TRIM_TEMPLATE, TRIM_SHARDS, STYLISH_GEM));
		Services.CONTENT.addToCreativeTab(
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("tools_and_utilities")),
			List.of(MORTAR_AND_PESTLE, TRIMMING_JOURNAL));
	}
}
