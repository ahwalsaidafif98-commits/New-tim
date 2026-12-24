package io.github.mackle449.trimsgalore.platform.neoforge;

import io.github.mackle449.trimsgalore.platform.MenuHooks;
import java.util.function.BiFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** Plain menu types: our menus carry no opening data. */
public final class NeoForgeMenuHooks implements MenuHooks {
	public NeoForgeMenuHooks() {
	}

	@Override
	public <M extends AbstractContainerMenu> MenuType<M> menuType(BiFunction<Integer, Inventory, M> factory) {
		return new MenuType<>(factory::apply, FeatureFlags.DEFAULT_FLAGS);
	}

	@Override
	public void open(ServerPlayer player, MenuProvider provider) {
		player.openMenu(provider);
	}
}
