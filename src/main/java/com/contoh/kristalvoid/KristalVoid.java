package com.contoh.kristalvoid;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

public class KristalVoid implements ModInitializer {
    public static final String MOD_ID = "kristalvoid";

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ModBlocks.register();
        ModItems.register();
        ModBiomes.register();
    }
}
