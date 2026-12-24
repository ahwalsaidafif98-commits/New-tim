package io.github.mackle449.trimsgalore.tuner;

import io.github.mackle449.trimsgalore.EasierRecipes;
import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.List;
import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.pricing.PricingDataPayload;
import io.github.mackle449.trimsgalore.platform.Registered;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Registrations of the Dust Tuner: block, item, menu type, its packets and the pricing data sync. */
public final class DustTuners {
	private static final String NAME = "dust_tuner";
	private static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, TrimsGalore.id(NAME));
	private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, TrimsGalore.id(NAME));

	/** A smithing-table copy (wood, axe-mineable by the tag) that drops itself (loot table). */
	public static final Registered<Block> BLOCK = Services.REGISTRATION.register(Registries.BLOCK, BLOCK_KEY.identifier(),
		() -> new DustTunerBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SMITHING_TABLE).setId(BLOCK_KEY)));
	public static final Registered<Item> ITEM = Services.REGISTRATION.register(Registries.ITEM, ITEM_KEY.identifier(),
		() -> new BlockItem(BLOCK.get(), new Item.Properties().setId(ITEM_KEY).useBlockDescriptionPrefix()));
	public static final Registered<net.minecraft.world.inventory.MenuType<DustTunerMenu>> MENU = Services.REGISTRATION.register(Registries.MENU, TrimsGalore.id(NAME),
		() -> Services.MENUS.menuType((id, inventory) -> new DustTunerMenu(id, inventory)));

	private DustTuners() {
	}

	/** Forces class initialization, registers the packets and the sync, and adds the creative entry. */
	public static void register() {
		Services.CONTENT.addToCreativeTab(
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("functional_blocks")), List.of(ITEM));
		Services.NETWORK.registerServerbound(TunerPayloads.Craft.TYPE, TunerPayloads.Craft.STREAM_CODEC, (p, player) ->
			DustTuner.handle(player, p.containerId(), menu -> DustTuner.craft(player, menu, p.shades(), p.settings(), p.count())));
		Services.NETWORK.registerServerbound(TunerPayloads.Modify.TYPE, TunerPayloads.Modify.STREAM_CODEC, (p, player) ->
			DustTuner.handle(player, p.containerId(), menu -> DustTuner.modify(player, menu, p.shades(), p.settings())));
		Services.NETWORK.registerServerbound(TunerPayloads.Layout.TYPE, TunerPayloads.Layout.STREAM_CODEC,
			(p, player) -> DustTuner.handleLayout(player, p.containerId(), p.items()));
		Services.NETWORK.registerClientbound(PricingDataPayload.TYPE, PricingDataPayload.STREAM_CODEC);
		Services.SERVER_EVENTS.onPlayerJoin(DustTuners::sendPricing);
		Services.SERVER_EVENTS.onPlayerLeave(player -> DustTuner.forget(player.getUUID()));
		Services.SERVER_EVENTS.onGameRuleChange(EasierRecipes.RULE, server ->
			server.getPlayerList().getPlayers().forEach(DustTuners::sendPricing));
		Services.SERVER_EVENTS.onDataPackReloadEnd(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				sendPricing(player);
			}
		});
	}

	/** Sends the server's pigments and tuning so the screen prices exactly like the server. */
	private static void sendPricing(ServerPlayer player) {
		Services.NETWORK.send(player, PricingDataPayload.current(player.level().getGameRules().get(EasierRecipes.RULE.get())));
	}
}
