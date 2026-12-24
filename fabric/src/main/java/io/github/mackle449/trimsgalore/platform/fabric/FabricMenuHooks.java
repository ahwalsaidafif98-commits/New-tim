package io.github.mackle449.trimsgalore.platform.fabric;

import io.github.mackle449.trimsgalore.platform.MenuHooks;
import java.util.function.BiFunction;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

// Extended only because Fabric opens modded menu types that way; no opening data.
public final class FabricMenuHooks implements MenuHooks {
	public FabricMenuHooks() {
	}

	@Override
	public <M extends AbstractContainerMenu> MenuType<M> menuType(BiFunction<Integer, Inventory, M> factory) {
		return new ExtendedMenuType<M, Unit>((id, inventory, data) -> factory.apply(id, inventory), Unit.STREAM_CODEC);
	}

	@Override
	public void open(ServerPlayer player, MenuProvider provider) {
		player.openMenu(new UnitMenuProvider(provider));
	}

	private record UnitMenuProvider(MenuProvider delegate) implements ExtendedMenuProvider<Unit> {
		@Override
		public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
			return delegate.createMenu(containerId, inventory, player);
		}

		@Override
		public Component getDisplayName() {
			return delegate.getDisplayName();
		}

		@Override
		public Unit getScreenOpeningData(ServerPlayer player) {
			return Unit.INSTANCE;
		}
	}
}
