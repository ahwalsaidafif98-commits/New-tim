package com.contoh.crystaldamn;

import net.fabricmc.fabric.api.biome.v1.TheEndBiomes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

public class ModBiomes {
    public static final ResourceKey<Biome> DATARAN_KRISTAL_END =
            ResourceKey.create(Registries.BIOME, CrystalDamn.id("dataran_kristal_end"));

    public static void register() {
        // Muncul di dataran tinggi pulau luar The End. Bobot 1.0 = setara end_highlands.
        TheEndBiomes.addHighlandsBiome(DATARAN_KRISTAL_END, 1.0);
    }
}
