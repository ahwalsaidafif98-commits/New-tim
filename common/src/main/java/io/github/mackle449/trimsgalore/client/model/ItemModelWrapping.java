package io.github.mackle449.trimsgalore.client.model;

import com.mojang.math.Transformation;
import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.Optional;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.item.SelectItemModel;
import net.minecraft.client.renderer.item.properties.select.TrimMaterialProperty;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4fc;

/**
 * Wraps baked item models for custom trims; each loader calls {@link #wrap} after an item model bakes. An item is
 * wrapped when its client item definition contains a {@code select} on {@code trim_material}, which is how vanilla
 * (and resource packs following it) give armor trim icons. The untrimmed model used for our layer's transforms is that
 * select's fallback.
 */
public final class ItemModelWrapping {
	private ItemModelWrapping() {
	}

	/**
	 * @param itemId         the client item's id
	 * @param baked          the model vanilla baked
	 * @param unbaked        the unbaked model it was baked from
	 * @param transformation the transformation it was baked with
	 * @param bakingContext  the context it was baked in
	 * @return {@code baked}, or a wrapper around it
	 */
	public static ItemModel wrap(Identifier itemId, ItemModel baked, ItemModel.Unbaked unbaked, Matrix4fc transformation,
			ItemModel.BakingContext bakingContext) {
		return wrap(itemId, baked, unbaked, transformation, bakingContext, false);
	}

	/** As above; {@code unbakedIsBase} when {@code unbaked} is already the untrimmed base model (NeoForge's own trim wrapper strips the select). */
	public static ItemModel wrap(Identifier itemId, ItemModel baked, ItemModel.Unbaked unbaked, Matrix4fc transformation,
			ItemModel.BakingContext bakingContext, boolean unbakedIsBase) {
		if (itemId.equals(TrimsGalore.id("trimming_dust"))) {
			return wrapDust(baked, unbaked, transformation, bakingContext);
		}
		Optional<Base> base = findBase(unbaked, transformation, unbakedIsBase);
		if (base.isEmpty()) {
			return baked;
		}
		ModelBaker baker = bakingContext.blockModelBaker();
		try {
			ResolvedModel resolved = baker.getModel(base.get().model());
			ModelRenderProperties properties = ModelRenderProperties.fromResolvedModel(baker, resolved, resolved.getTopTextureSlots());
			return new TrimmedArmorItemModel(baked, properties, base.get().transform());
		} catch (RuntimeException e) {
			TrimsGalore.LOGGER.warn("Not wrapping item model {} for custom trims", itemId, e);
			return baked;
		}
	}

	/** The dust's client item is a plain {@code minecraft:model}; its model and transform give the icon layer its shape. */
	private static ItemModel wrapDust(ItemModel baked, ItemModel.Unbaked unbaked, Matrix4fc transformation, ItemModel.BakingContext bakingContext) {
		if (!(unbaked instanceof CuboidItemModelWrapper.Unbaked cuboid)) {
			return baked;
		}
		ModelBaker baker = bakingContext.blockModelBaker();
		try {
			ResolvedModel resolved = baker.getModel(cuboid.model());
			ModelRenderProperties properties = ModelRenderProperties.fromResolvedModel(baker, resolved, resolved.getTopTextureSlots());
			return new TrimmingDustItemModel(baked, properties, Transformation.compose(transformation, cuboid.transformation()));
		} catch (RuntimeException e) {
			TrimsGalore.LOGGER.warn("Not wrapping the trimming dust item model", e);
			return baked;
		}
	}

	private record Base(Identifier model, Matrix4fc transform) {
	}

	/**
	 * Walks the unbaked tree to the trim select and then down its fallback to a plain model, composing local
	 * transforms the way each unbaked model's {@code bake} does ({@code Transformation.compose}).
	 */
	private static Optional<Base> findBase(ItemModel.Unbaked unbaked, Matrix4fc transform, boolean underTrimSelect) {
		return switch (unbaked) {
			case CuboidItemModelWrapper.Unbaked model -> underTrimSelect
				? Optional.of(new Base(model.model(), Transformation.compose(transform, model.transformation())))
				: Optional.empty();
			case SelectItemModel.Unbaked select -> {
				Matrix4fc composed = Transformation.compose(transform, select.transformation());
				boolean trimSelect = underTrimSelect || select.unbakedSwitch().property() instanceof TrimMaterialProperty;
				yield select.fallback().flatMap(fallback -> findBase(fallback, composed, trimSelect));
			}
			default -> Optional.empty(); // other shapes (conditions, composites, specials) are left alone
		};
	}
}
