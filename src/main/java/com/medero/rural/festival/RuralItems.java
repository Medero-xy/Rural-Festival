package com.medero.rural.festival;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import com.medero.rural.festival.item.EmptyWateringCanItem;
import com.medero.rural.festival.item.WateringCanItem;


public class RuralItems {
    public static Item EMPTY_WATERING_CAN;
    public static Item WATERING_CAN;

    public static void registerModItems() {
        Identifier emptyId = Identifier.fromNamespaceAndPath(RuralFestival.MOD_ID, "empty_watering_can");
        ResourceKey<Item> emptyKey = ResourceKey.create(Registries.ITEM, emptyId);

        EMPTY_WATERING_CAN = Registry.register(
                BuiltInRegistries.ITEM,
                emptyKey,
                new EmptyWateringCanItem(
                        new Item.Properties()
                                .setId(emptyKey)
                                .stacksTo(1)
                )
        );

        Identifier fullId = Identifier.fromNamespaceAndPath(RuralFestival.MOD_ID, "watering_can");
        ResourceKey<Item> fullKey = ResourceKey.create(Registries.ITEM, fullId);

        WATERING_CAN = Registry.register(
                BuiltInRegistries.ITEM,
                fullKey,
                new WateringCanItem(
                        new Item.Properties()
                                .setId(fullKey)
                                .stacksTo(1)
                                .durability(40),
                        EMPTY_WATERING_CAN
                )
        );
    }
}