package com.medero.rural.festival.world;

import com.medero.rural.festival.RuralFestival;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

public class VanillaLeafLitterRemoval {

    public static void register() {
        ResourceKey<PlacedFeature> leafLitter = ResourceKey.create(
                net.minecraft.core.registries.Registries.PLACED_FEATURE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath("minecraft", "trees_birch_and_oak_leaf_litter")
        );

        BiomeModifications.create(RuralFestival.id("remove_vanilla_leaf_litter"))
                .add(
                        ModificationPhase.REMOVALS,
                        BiomeSelectors.includeByKey(Biomes.FOREST),
                        context -> context.getGenerationSettings().removeFeature(
                                GenerationStep.Decoration.VEGETAL_DECORATION,
                                leafLitter
                        )
                );
    }
}