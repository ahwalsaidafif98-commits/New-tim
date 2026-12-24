package io.github.mackle449.trimsgalore.recipe;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import net.minecraft.core.registries.Registries;

public final class TrimsGaloreRecipes {
	private TrimsGaloreRecipes() {
	}

	/** Registers the recipe serializers; the recipes themselves are enabled by data JSON. */
	public static void register() {
		Services.REGISTRATION.register(Registries.RECIPE_SERIALIZER, TrimsGalore.id("smithing_dust_trim"), () -> DustTrimRecipe.SERIALIZER);
		Services.REGISTRATION.register(Registries.RECIPE_SERIALIZER, TrimsGalore.id("smithing_design_trim"), () -> DesignTrimRecipe.SERIALIZER);
		Services.REGISTRATION.register(Registries.RECIPE_SERIALIZER, TrimsGalore.id("copy_template"), () -> CopyTemplateRecipe.SERIALIZER);
	}
}
