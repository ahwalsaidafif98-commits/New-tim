package io.github.mackle449.trimsgalore.client;

import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** The armor sets the GUI previews show (Trimming Station, Dust Tuner): one list, one item table. */
public final class ArmorSets {
	/** Full sets (all four pieces), in cycle order; the tuner cycles these. */
	public static final List<String> FULL = List.of("iron", "chainmail", "copper", "gold", "diamond", "netherite", "leather");
	/** {@link #FULL} plus the turtle helmet (the station's order; the turtle has a helmet only). */
	public static final List<String> ALL = List.of("iron", "chainmail", "copper", "gold", "diamond", "netherite", "leather", "turtle");

	private ArmorSets() {
	}

	/** The set's pieces (iron for an unknown name); a fresh array. */
	public static Item[] items(String name) {
		return Table.SETS.getOrDefault(name, Table.SETS.get("iron")).clone();
	}

	/** The item table, loaded on first use (the names above are used by code that must not need the item registry). */
	private static final class Table {
		/** Each set's pieces in {@link PreviewStand#PIECES} order (helmet, chestplate, leggings, boots; null = none). */
		static final Map<String, Item[]> SETS = Map.of(
			"iron", new Item[] {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
			"chainmail", new Item[] {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
			"copper", new Item[] {Items.COPPER_HELMET, Items.COPPER_CHESTPLATE, Items.COPPER_LEGGINGS, Items.COPPER_BOOTS},
			"gold", new Item[] {Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS},
			"diamond", new Item[] {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS},
			"netherite", new Item[] {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS},
			"leather", new Item[] {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
			"turtle", new Item[] {Items.TURTLE_HELMET, null, null, null});
	}
}
