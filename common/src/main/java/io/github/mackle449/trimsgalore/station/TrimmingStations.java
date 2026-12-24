package io.github.mackle449.trimsgalore.station;

import java.util.List;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.platform.Registered;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Registrations of the trimming station: block, item, menu type and the write packet. */
public final class TrimmingStations {
	private static final String NAME = "trimming_station";
	private static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, TrimsGalore.id(NAME));
	private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, TrimsGalore.id(NAME));

	/** A smithing-table copy (wood, axe-mineable by the tag) that drops itself (loot table). */
	public static final Registered<Block> BLOCK = Services.REGISTRATION.register(Registries.BLOCK, BLOCK_KEY.identifier(),
		() -> new TrimmingStationBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SMITHING_TABLE).setId(BLOCK_KEY)));
	public static final Registered<Item> ITEM = Services.REGISTRATION.register(Registries.ITEM, ITEM_KEY.identifier(),
		() -> new BlockItem(BLOCK.get(), new Item.Properties().setId(ITEM_KEY).useBlockDescriptionPrefix()));
	public static final Registered<MenuType<TrimmingStationMenu>> MENU = Services.REGISTRATION.register(Registries.MENU, TrimsGalore.id(NAME),
		() -> Services.MENUS.menuType((id, inventory) -> new TrimmingStationMenu(id, inventory)));

	private TrimmingStations() {
	}

	/** Forces class initialization (registering block, item, menu), registers the packet and adds the creative entry. */
	public static void register() {
		Services.CONTENT.addToCreativeTab(
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("functional_blocks")), List.of(ITEM));
		Services.NETWORK.registerServerbound(WriteDesignPayload.TYPE, WriteDesignPayload.STREAM_CODEC,
			(payload, player) -> DesignWriter.handle(player, payload.design(), player.level().getServer().getTickCount()));
		Services.SERVER_EVENTS.onPlayerLeave(player -> DesignWriter.forget(player.getUUID()));
	}
}
