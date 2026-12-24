package com.contoh.kristalvoid;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public class ModBlocks {
    private static final ResourceKey<Block> BIJIH_KEY =
            ResourceKey.create(Registries.BLOCK, KristalVoid.id("bijih_kristal"));

    public static final Block BIJIH_KRISTAL = new DropExperienceBlock(
            UniformInt.of(3, 7),
            BlockBehaviour.Properties.of()
                    .setId(BIJIH_KEY)
                    .mapColor(MapColor.SAND)
                    .requiresCorrectToolForDrops()
                    .strength(3.0F, 9.0F)
                    .lightLevel(state -> 6));

    public static void register() {
        Registry.register(BuiltInRegistries.BLOCK, BIJIH_KEY, BIJIH_KRISTAL);
    }
}
