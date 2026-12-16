package com.medero.rural.festival.world;

import com.medero.rural.festival.RuralFestival;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import java.util.List;
import java.util.Optional;

public class BiomeFeatureDebugger {

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(BiomeFeatureDebugger::dumpBiomeFeatures);
    }

    private static void dumpBiomeFeatures(MinecraftServer server) {
        dumpBiome(server, Biomes.FOREST);
        dumpBiome(server, Biomes.DARK_FOREST);
    }

    private static void dumpBiome(MinecraftServer server, ResourceKey<Biome> biomeKey) {
        Registry<Biome> biomeRegistry = server.registryAccess().lookupOrThrow(Registries.BIOME);
        Registry<PlacedFeature> placedFeatureRegistry = server.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE);

        Biome biome = biomeRegistry.getValue(biomeKey.identifier());

        if (biome == null) {
            RuralFestival.LOGGER.info("Biome não encontrado: {}", biomeKey.identifier());
            return;
        }

        BiomeGenerationSettings generationSettings = biome.getGenerationSettings();
        List<HolderSet<PlacedFeature>> steps = generationSettings.features();
        GenerationStep.Decoration[] featureSteps = GenerationStep.Decoration.values();

        RuralFestival.LOGGER.info("========== BIOME DEBUG: {} ==========", biomeKey.identifier());

        for (int i = 0; i < steps.size(); i++) {
            String stepName = i < featureSteps.length ? featureSteps[i].name() : "UNKNOWN_STEP_" + i;
            RuralFestival.LOGGER.info("---- STEP {} ({}) ----", i, stepName);

            for (Holder<PlacedFeature> entry : steps.get(i)) {
                Optional<ResourceKey<PlacedFeature>> key = entry.unwrapKey();

                if (key.isPresent()) {
                    RuralFestival.LOGGER.info("Feature: {}", key.get().identifier());
                } else {
                    RuralFestival.LOGGER.info("Feature sem registry key: {}", entry.value());
                }
            }
        }

        RuralFestival.LOGGER.info("========== FIM BIOME DEBUG: {} ==========", biomeKey.identifier());
    }
}