package com.medero.rural.festival.world;

import com.medero.rural.festival.RuralFestival;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.biome.GenerationSettings;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.PlacedFeature;

import java.util.List;
import java.util.Optional;

public class BiomeFeatureDebugger {

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(BiomeFeatureDebugger::dumpBiomeFeatures);
    }

    private static void dumpBiomeFeatures(MinecraftServer server) {
        dumpBiome(server, BiomeKeys.FOREST);
        dumpBiome(server, BiomeKeys.DARK_FOREST);
    }

    private static void dumpBiome(MinecraftServer server, RegistryKey<Biome> biomeKey) {
        Registry<Biome> biomeRegistry = server.getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        Registry<PlacedFeature> placedFeatureRegistry = server.getRegistryManager().getOrThrow(RegistryKeys.PLACED_FEATURE);

        Biome biome = biomeRegistry.get(biomeKey.getValue());

        if (biome == null) {
            RuralFestival.LOGGER.info("Biome não encontrado: {}", biomeKey.getValue());
            return;
        }

        GenerationSettings generationSettings = biome.getGenerationSettings();
        List<RegistryEntryList<PlacedFeature>> steps = generationSettings.getFeatures();
        GenerationStep.Feature[] featureSteps = GenerationStep.Feature.values();

        RuralFestival.LOGGER.info("========== BIOME DEBUG: {} ==========", biomeKey.getValue());

        for (int i = 0; i < steps.size(); i++) {
            String stepName = i < featureSteps.length ? featureSteps[i].name() : "UNKNOWN_STEP_" + i;
            RuralFestival.LOGGER.info("---- STEP {} ({}) ----", i, stepName);

            for (RegistryEntry<PlacedFeature> entry : steps.get(i)) {
                Optional<RegistryKey<PlacedFeature>> key = entry.getKey();

                if (key.isPresent()) {
                    RuralFestival.LOGGER.info("Feature: {}", key.get().getValue());
                } else {
                    RuralFestival.LOGGER.info("Feature sem registry key: {}", entry.value());
                }
            }
        }

        RuralFestival.LOGGER.info("========== FIM BIOME DEBUG: {} ==========", biomeKey.getValue());
    }
}