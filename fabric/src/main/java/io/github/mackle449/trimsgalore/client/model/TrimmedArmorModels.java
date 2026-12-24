package io.github.mackle449.trimsgalore.client.model;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;

/** Registers the item-model wrappers ({@link ItemModelWrapping}) through the Fabric model loading API, no mixin. */
public final class TrimmedArmorModels {
	private TrimmedArmorModels() {
	}

	public static void register() {
		ModelLoadingPlugin.register(context -> context.modifyItemModelAfterBake().register((model, ctx) ->
			ItemModelWrapping.wrap(ctx.itemId(), model, ctx.sourceModel(), ctx.transformation(), ctx.bakingContext())));
	}
}
