package com.medero.rural.festival.crop;

import net.minecraft.world.item.Item;

public class CropDefinition {

    private final String id;
    private final int daysToGrow;
    private final int maxAge;
    private final Item harvestItem;
    private final Item seedBagItem;

    public CropDefinition(String id, int daysToGrow, int maxAge, Item harvestItem, Item seedBagItem) {
        this.id = id;
        this.daysToGrow = daysToGrow;
        this.maxAge = maxAge;
        this.harvestItem = harvestItem;
        this.seedBagItem = seedBagItem;
    }

    public String getId() {
        return id;
    }

    public int getDaysToGrow() {
        return daysToGrow;
    }

    public int getMaxAge() {
        return maxAge;
    }

    public Item getHarvestItem() {
        return harvestItem;
    }

    public Item getSeedBagItem() {
        return seedBagItem;
    }
}