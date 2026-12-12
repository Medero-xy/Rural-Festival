package com.medero.rural.festival.world;

import com.medero.rural.festival.RuralFestival;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.PlacedFeature;

public class VanillaLeafLitterRemoval {

    public static void register() {
        RegistryKey<PlacedFeature> leafLitter = RegistryKey.of(
                net.minecraft.registry.RegistryKeys.PLACED_FEATURE,
                net.minecraft.util.Identifier.of("minecraft", "trees_birch_and_oak_leaf_litter")
        );

        BiomeModifications.create(RuralFestival.id("remove_vanilla_leaf_litter"))
                .add(
                        ModificationPhase.REMOVALS,
                        BiomeSelectors.includeByKey(BiomeKeys.FOREST),
                        context -> context.getGenerationSettings().removeFeature(
                                GenerationStep.Feature.VEGETAL_DECORATION,
                                leafLitter
                        )
                );
    }
}