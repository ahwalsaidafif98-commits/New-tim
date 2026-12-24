package io.github.mackle449.trimsgalore.mortar;

import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.platform.Registered;
import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** The mortar block and its block entity; the item ({@code TrimsGaloreItems.MORTAR_AND_PESTLE.get()}) places it. */
public final class Mortars {
	public static final String NAME = "mortar_and_pestle";
	private static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, TrimsGalore.id(NAME));

	/** Deepslate-like, breaks by hand (faster with a pickaxe), drops itself (loot table) and its contents. */
	public static final Registered<Block> BLOCK = Services.REGISTRATION.register(Registries.BLOCK, TrimsGalore.id(NAME),
		() -> new MortarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(1.0F, 6.0F)
			.sound(SoundType.POLISHED_DEEPSLATE).noOcclusion().setId(BLOCK_KEY)));
	public static final Registered<BlockEntityType<MortarBlockEntity>> BLOCK_ENTITY = Services.REGISTRATION.register(
		Registries.BLOCK_ENTITY_TYPE, TrimsGalore.id(NAME), () -> new BlockEntityType<>(MortarBlockEntity::new, Set.of(BLOCK.get())));

	private Mortars() {
	}

	/** Forces class initialization (the block item registers with the other items) and clears refusal cooldowns on disconnect. */
	public static void register() {
		Services.SERVER_EVENTS.onPlayerLeave(MortarBlock::forget);
	}
}
