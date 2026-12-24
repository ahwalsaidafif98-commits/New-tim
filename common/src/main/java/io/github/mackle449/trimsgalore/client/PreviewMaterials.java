package io.github.mackle449.trimsgalore.client;

import io.github.mackle449.trimsgalore.trim.CoalMaterial;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;

/** The vanilla trim materials the Trimming Station previews with, and each one's ingredient item (the picker's icon). */
public final class PreviewMaterials {
	/** The materials in picker order (palettes come from the client's registry, so packs recolor them). */
	public static final List<ResourceKey<TrimMaterial>> ALL = List.of(
		TrimMaterials.IRON, TrimMaterials.COPPER, TrimMaterials.GOLD, TrimMaterials.DIAMOND, TrimMaterials.EMERALD,
		TrimMaterials.AMETHYST, TrimMaterials.REDSTONE, TrimMaterials.LAPIS, TrimMaterials.QUARTZ, TrimMaterials.NETHERITE,
		TrimMaterials.RESIN, CoalMaterial.KEY);

	private PreviewMaterials() {
	}

	/** The material's ingredient item (a barrier for one not listed here). */
	public static Item icon(ResourceKey<TrimMaterial> material) {
		return Icons.TABLE.getOrDefault(material, Items.BARRIER);
	}

	private static final class Icons {
		static final Map<ResourceKey<TrimMaterial>, Item> TABLE = Map.ofEntries(
			Map.entry(TrimMaterials.IRON, Items.IRON_INGOT), Map.entry(TrimMaterials.COPPER, Items.COPPER_INGOT),
			Map.entry(TrimMaterials.GOLD, Items.GOLD_INGOT), Map.entry(TrimMaterials.DIAMOND, Items.DIAMOND),
			Map.entry(TrimMaterials.EMERALD, Items.EMERALD), Map.entry(TrimMaterials.AMETHYST, Items.AMETHYST_SHARD),
			Map.entry(TrimMaterials.REDSTONE, Items.REDSTONE), Map.entry(TrimMaterials.LAPIS, Items.LAPIS_LAZULI),
			Map.entry(TrimMaterials.QUARTZ, Items.QUARTZ), Map.entry(TrimMaterials.NETHERITE, Items.NETHERITE_INGOT),
			Map.entry(TrimMaterials.RESIN, Items.RESIN_BRICK), Map.entry(CoalMaterial.KEY, Items.COAL));
	}
}
