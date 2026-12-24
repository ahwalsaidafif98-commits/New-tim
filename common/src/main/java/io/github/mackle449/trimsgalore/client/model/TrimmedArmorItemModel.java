package io.github.mackle449.trimsgalore.client.model;

import io.github.mackle449.trimsgalore.client.render.ItemTrimLayers;
import io.github.mackle449.trimsgalore.trim.ResolvedTrim;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimResolver;
import java.util.Optional;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;

/**
 * Wraps a trimmable armor item's baked model. Vanilla and {@code Ref} trims fall straight through to the
 * vanilla model; a custom ({@code Colors} or {@code Blend}) palette or any styled trim renders the untrimmed base
 * model plus our trim layer.
 */
public final class TrimmedArmorItemModel extends DelegatingItemModel {
	private final ModelRenderProperties baseProperties;
	private final Matrix4fc baseTransform;

	/**
	 * @param baseProperties render properties (display transforms, lighting) of the untrimmed base model, so
	 *                       the trim layer lines up with it exactly
	 * @param baseTransform  the base model's composed local transform
	 */
	public TrimmedArmorItemModel(ItemModel wrapped, ModelRenderProperties baseProperties, Matrix4fc baseTransform) {
		super(wrapped);
		this.baseProperties = baseProperties;
		this.baseTransform = baseTransform;
	}

	@Override
	public void update(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver,
		ItemDisplayContext displayContext, ClientLevel level, ItemOwner owner, int seed) {
		// Resolved once per update: GUI items update every frame.
		Optional<ResolvedTrim> trim = TrimResolver.resolve(stack);
		Optional<TrimPalette> palette = ItemTrimLayers.customPalette(stack, trim);
		if (palette.isEmpty()) {
			wrapped.update(state, stack, resolver, displayContext, level, owner, seed);
			return;
		}
		// Ours wins over minecraft:trim; strip the vanilla trim so its baked layer doesn't draw under ours.
		ItemStack base = stack;
		if (stack.has(DataComponents.TRIM)) {
			base = stack.copy();
			base.remove(DataComponents.TRIM);
		}
		wrapped.update(state, base, resolver, displayContext, level, owner, seed);
		// A trim style (pulsing palette shift, glow) changes only this trim layer, never the armor base.
		ItemTrimLayers.appendLayer(state, stack, trim, palette.get(), ItemTrimLayers.trimLook(trim), baseProperties, baseTransform,
			displayContext);
		// Twinkling draws its sparkle frames as one more layer over the trim.
		ItemTrimLayers.appendTrimOverlay(state, stack, trim, palette.get(), baseProperties, baseTransform, displayContext);
	}
}
