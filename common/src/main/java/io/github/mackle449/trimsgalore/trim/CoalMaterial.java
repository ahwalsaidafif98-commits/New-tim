package io.github.mackle449.trimsgalore.trim;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.TrimMaterial;

/**
 * The coal trim material (user, 2026-11-20): {@code data/trimsgalore/trim_material/coal.json}; coal and charcoal
 * provide it. Vanilla gives items their material through a delayed component, so this uses Fabric's default item
 * component event (no mixin); the registry lookup is skipped (logged nowhere) when a pack removes the material.
 */
public final class CoalMaterial {
	public static final ResourceKey<TrimMaterial> KEY = ResourceKey.create(Registries.TRIM_MATERIAL, TrimsGalore.id("coal"));

	private CoalMaterial() {
	}

	public static void register() {
		Services.CONTENT.modifyDefaultComponents(
			item -> item == Items.COAL || item == Items.CHARCOAL,
			(builder, registries) -> registries.lookupOrThrow(Registries.TRIM_MATERIAL).get(KEY)
				.ifPresent(holder -> builder.set(DataComponents.PROVIDES_TRIM_MATERIAL, holder)));
	}
}
