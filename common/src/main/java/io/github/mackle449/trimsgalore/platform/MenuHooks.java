package io.github.mackle449.trimsgalore.platform;

import java.util.function.BiFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** Loader hooks for modded menus (vanilla keeps its menu type constructor private). */
public interface MenuHooks {
	/** A menu type with no opening data; call inside a {@link RegistrationHooks} supplier. */
	<M extends AbstractContainerMenu> MenuType<M> menuType(BiFunction<Integer, Inventory, M> factory);

	/** Opens a menu of a type made by {@link #menuType}. */
	void open(ServerPlayer player, MenuProvider provider);
}
