package com.contoh.crystaldamn;

import java.util.function.Function;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SmithingTemplateItem;

public class ModItems {
    public static final Item PECAHAN_KRISTAL = add("pecahan_kristal", Item::new, new Item.Properties());

    public static final Item PEDANG_KRISTAL = add("pedang_kristal", Item::new,
            new Item.Properties().sword(KristalTier.MATERIAL, 3.0F, -2.4F));

    public static final Item BELATI_KRISTAL = add("belati_kristal", BelatiKristalItem::new,
            new Item.Properties().sword(KristalTier.MATERIAL, 1.0F, -1.4F));

    public static final Item KAPAK_KRISTAL = add("kapak_kristal",
            p -> new AxeItem(KristalTier.MATERIAL, 5.0F, -3.0F, p), new Item.Properties());

    public static final Item TEMPLATE_TRIM_KRISTAL = add("kristal_armor_trim_smithing_template",
            SmithingTemplateItem::createArmorTrimTemplate, new Item.Properties());

    public static final Item BIJIH_KRISTAL = add("bijih_kristal",
            p -> new BlockItem(ModBlocks.BIJIH_KRISTAL, p),
            new Item.Properties().useBlockDescriptionPrefix());

    public static void register() {
        tab("combat", PEDANG_KRISTAL, BELATI_KRISTAL, KAPAK_KRISTAL);
        tab("ingredients", PECAHAN_KRISTAL, TEMPLATE_TRIM_KRISTAL);
        tab("natural_blocks", BIJIH_KRISTAL);
    }

    private static void tab(String name, Item... items) {
        ResourceKey<CreativeModeTab> key =
                ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace(name));
        CreativeModeTabEvents.modifyOutputEvent(key).register(output -> {
            for (Item item : items) {
                output.accept(item);
            }
        });
    }

    private static Item add(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, CrystalDamn.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
    }
}
