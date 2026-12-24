package io.github.mackle449.trimsgalore.platform;

import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Client registrations: reload listeners, screens, renderers and extra models. Call during client init. */
public interface ClientRenderHooks {
	/** Builds a menu's screen (vanilla's own constructor type is private). */
	@FunctionalInterface
	interface ScreenFactory<M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> {
		U create(M menu, Inventory inventory, Component title);
	}

	/** Registers a listener that reloads with the client resources. */
	void registerReloadListener(Identifier id, PreparableReloadListener listener);

	/** Binds a menu type to its screen. Pass the {@code Registered}; implementations call {@code get()} when allowed. */
	<M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void registerMenuScreen(
			Supplier<? extends MenuType<? extends M>> type, ScreenFactory<M, U> factory);

	/** Binds a block entity type to its renderer. Pass the {@code Registered}; implementations call {@code get()} when allowed. */
	<E extends BlockEntity, S extends BlockEntityRenderState> void registerBlockEntityRenderer(
			Supplier<BlockEntityType<E>> type, BlockEntityRendererProvider<? super E, ? super S> provider);

	/** Registers a picture-in-picture GUI renderer. */
	void registerPictureInPictureRenderer(Supplier<PictureInPictureRenderer<?>> factory);

	/**
	 * Registers a standalone block model baked with the others. The supplier returns it, or null if it did not
	 * resolve.
	 */
	Supplier<BlockStateModel> registerExtraBlockModel(Identifier modelId, String debugName);
}
