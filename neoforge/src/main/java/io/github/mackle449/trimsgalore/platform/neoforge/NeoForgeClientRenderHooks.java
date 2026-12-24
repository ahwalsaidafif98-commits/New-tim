package io.github.mackle449.trimsgalore.platform.neoforge;

import io.github.mackle449.trimsgalore.platform.ClientRenderHooks;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;

public final class NeoForgeClientRenderHooks implements ClientRenderHooks {
	@Override
	public void registerReloadListener(Identifier id, PreparableReloadListener listener) {
		NeoForgeBus.mod().addListener((AddClientReloadListenersEvent event) -> event.addListener(id, listener));
	}

	@Override
	public <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void registerMenuScreen(
			Supplier<? extends MenuType<? extends M>> type, ScreenFactory<M, U> factory) {
		NeoForgeBus.mod().addListener((RegisterMenuScreensEvent event) ->
			event.<M, U>register(type.get(), (menu, inventory, title) -> factory.create(menu, inventory, title)));
	}

	@Override
	public <E extends BlockEntity, S extends BlockEntityRenderState> void registerBlockEntityRenderer(
			Supplier<BlockEntityType<E>> type, BlockEntityRendererProvider<? super E, ? super S> provider) {
		NeoForgeBus.mod().addListener((EntityRenderersEvent.RegisterRenderers event) ->
			event.registerBlockEntityRenderer(type.get(), provider));
	}

	/** NeoForge keys PiP renderers by their state class; one throwaway renderer reports it. */
	@Override
	public void registerPictureInPictureRenderer(Supplier<PictureInPictureRenderer<?>> factory) {
		NeoForgeBus.mod().addListener((RegisterPictureInPictureRenderersEvent event) -> {
			PictureInPictureRenderer<?> probe = factory.get();
			Class<?> stateClass = probe.getRenderStateClass();
			probe.close();
			register(event, stateClass, factory);
		});
	}

	@SuppressWarnings("unchecked")
	private static <T extends PictureInPictureRenderState> void register(RegisterPictureInPictureRenderersEvent event,
			Class<?> stateClass, Supplier<PictureInPictureRenderer<?>> factory) {
		event.register((Class<T>) stateClass, () -> (PictureInPictureRenderer<T>) factory.get());
	}

	@Override
	public Supplier<BlockStateModel> registerExtraBlockModel(Identifier modelId, String debugName) {
		StandaloneModelKey<BlockStateModel> key = new StandaloneModelKey<>(() -> debugName);
		NeoForgeBus.mod().addListener((ModelEvent.RegisterStandalone event) ->
			event.register(key, SimpleUnbakedStandaloneModel.blockStateModel(modelId)));
		return () -> Minecraft.getInstance().getModelManager().getStandaloneModel(key);
	}
}
