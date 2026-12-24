package io.github.mackle449.trimsgalore.client.model;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** A baked item model that wraps another; {@code update} delegates unless a subclass overrides it. */
public abstract class DelegatingItemModel implements ItemModel {
	protected final ItemModel wrapped;

	protected DelegatingItemModel(ItemModel wrapped) {
		this.wrapped = wrapped;
	}

	@Override
	public void update(ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext displayContext,
			ClientLevel level, ItemOwner owner, int seed) {
		wrapped.update(state, stack, resolver, displayContext, level, owner, seed);
	}
}
