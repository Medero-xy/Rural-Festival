package com.medero.rural.festival.tag;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public class ModTags {
    public static class Blocks {
        public static final TagKey<Block> SEASONAL_GRASS = createTag("seasonal_grass");
        public static final TagKey<Block> SEASONAL_FOLIAGE = createTag("seasonal_foliage");
        public static final TagKey<Block> SEASONAL_BIRCH = createTag("seasonal_birch");

        private static TagKey<Block> createTag(String name) {
            return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("ruralfestival", name));
        }
    }

    public static void register() {
        System.out.println("Registrando Tags do Rural Festival...");
    }
}