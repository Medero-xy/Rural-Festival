package com.medero.rural.festival.tag;

import net.minecraft.block.Block;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

public class ModTags {
    public static class Blocks {
        public static final TagKey<Block> SEASONAL_GRASS = createTag("seasonal_grass");
        public static final TagKey<Block> SEASONAL_FOLIAGE = createTag("seasonal_foliage");
        public static final TagKey<Block> SEASONAL_BIRCH = createTag("seasonal_birch");

        private static TagKey<Block> createTag(String name) {
            return TagKey.of(RegistryKeys.BLOCK, Identifier.of("ruralfestival", name));
        }
    }

    public static void register() {
        System.out.println("Registrando Tags do Rural Festival...");
    }
}