package com.medero.rural.festival;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import com.medero.rural.festival.item.EmptyWateringCanItem;
import com.medero.rural.festival.item.WateringCanItem;


public class RuralItems {
    public static Item EMPTY_WATERING_CAN;
    public static Item WATERING_CAN;

    public static void registerModItems() {
        Identifier emptyId = Identifier.of(RuralFestival.MOD_ID, "empty_watering_can");
        RegistryKey<Item> emptyKey = RegistryKey.of(RegistryKeys.ITEM, emptyId);

        EMPTY_WATERING_CAN = Registry.register(
                Registries.ITEM,
                emptyKey,
                new EmptyWateringCanItem(
                        new Item.Settings()
                                .registryKey(emptyKey)
                                .maxCount(1)
                )
        );

        Identifier fullId = Identifier.of(RuralFestival.MOD_ID, "watering_can");
        RegistryKey<Item> fullKey = RegistryKey.of(RegistryKeys.ITEM, fullId);

        WATERING_CAN = Registry.register(
                Registries.ITEM,
                fullKey,
                new WateringCanItem(
                        new Item.Settings()
                                .registryKey(fullKey)
                                .maxCount(1)
                                .maxDamage(40),
                        EMPTY_WATERING_CAN
                )
        );
    }
}