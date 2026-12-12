package com.medero.rural.festival.world;

import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;


public class SeasonClimateManager {

    public static float getSeasonTemperatureOffset(World world, BlockPos pos) {
        Season season = SeasonManager.getCurrentSeason(world);
        RegistryEntry<Biome> biomeEntry = world.getBiome(pos);

        // Tropical (Jungle): Estável o ano todo. Nenhuma alteração.
        if (isTropicalBiome(biomeEntry)) {
            return 0.0f;
        }

        // Quente (Savanna/Desert): Chuvoso no Inverno.
        // O offset cai o suficiente para ficar nublado/chuvoso, mas não chega no congelante 0.15f
        if (isHotBiome(biomeEntry)) {
            return switch (season) {
                case SPRING -> 0.0f;
                case SUMMER -> 0.15f;
                case AUTUMN -> -0.1f;
                case WINTER -> -0.5f; // Com base quente, cai para ~1.0. Esfria, mas não neva.
            };
        }

        // Frio (Taiga/Snowy): Chuva no verão!
        if (isEarlyColdBiome(biomeEntry)) {
            return switch (season) {
                case SPRING -> -0.05f;
                case SUMMER -> 0.35f; // Aumenta agressivamente a temperatura no Verão para a neve virar chuva!
                case AUTUMN -> -0.22f;
                case WINTER -> -0.45f;
            };
        }

        // Temperado (Padrão - Planícies/Florestas): Neva no Inverno.
        return switch (season) {
            case SPRING -> 0.0f;
            case SUMMER -> 0.12f;
            case AUTUMN -> -0.08f;
            case WINTER -> -0.75f;
        };
    }

    public static float getEffectiveTemperature(World world, BlockPos pos) {
        int seaLevel = world.getSeaLevel();
        float baseTemperature = world.getBiome(pos).value().getTemperature();
        return baseTemperature + getSeasonTemperatureOffset(world, pos);
    }

    public static boolean canSeasonallySnow(World world, BlockPos pos) {
        RegistryEntry<Biome> biomeEntry = world.getBiome(pos);

        if (!biomeEntry.value().hasPrecipitation()) {
            return false;
        }

        if (isNeverSnowBiome(biomeEntry) || isSavannaBiome(biomeEntry)) {
            return false;
        }

        return getEffectiveTemperature(world, pos) <= 0.15f;
    }

    public static boolean isNeverSnowBiome(RegistryEntry<Biome> biomeEntry) {
        return biomeEntry.isIn(ConventionalBiomeTags.IS_DESERT)
                || biomeEntry.isIn(ConventionalBiomeTags.IS_BADLANDS);
    }

    public static boolean isSavannaBiome(RegistryEntry<Biome> biomeEntry) {
        return biomeEntry.isIn(ConventionalBiomeTags.IS_SAVANNA);
    }

    public static boolean isEarlyColdBiome(RegistryEntry<Biome> biomeEntry) {
        return biomeEntry.isIn(ConventionalBiomeTags.IS_SNOWY)
                || biomeEntry.isIn(ConventionalBiomeTags.IS_ICY)
                || biomeEntry.isIn(ConventionalBiomeTags.IS_TAIGA);
    }

    public static float getSeasonRainChance(World world, BlockPos pos) {
        Season season = SeasonManager.getCurrentSeason(world);
        RegistryEntry<Biome> biomeEntry = world.getBiome(pos);

        if (isNeverSnowBiome(biomeEntry) && !isSavannaBiome(biomeEntry)) {
            return 0.0f;
        }

        if (!biomeEntry.value().hasPrecipitation() && !isSavannaBiome(biomeEntry)) {
            return 0.0f;
        }

        if (isSavannaBiome(biomeEntry)) {
            return switch (season) {
                case SPRING -> 0.02f;
                case SUMMER -> 0.10f;
                case AUTUMN -> 0.01f;
                case WINTER -> 0.0f;
            };
        }

        return switch (season) {
            case SPRING -> 0.25f;
            case SUMMER -> 0.09f;
            case AUTUMN -> 0.08f;
            case WINTER -> 0.24f;
        };
    }

    public static float getSeasonThunderChance(World world, BlockPos pos) {
        Season season = SeasonManager.getCurrentSeason(world);
        RegistryEntry<Biome> biomeEntry = world.getBiome(pos);

        if (isNeverSnowBiome(biomeEntry) && !isSavannaBiome(biomeEntry)) {
            return 0.0f;
        }

        if (isSavannaBiome(biomeEntry)) {
            return switch (season) {
                case SPRING -> 0.01f;
                case SUMMER -> 0.18f;
                case AUTUMN -> 0.0f;
                case WINTER -> 0.0f;
            };
        }

        return switch (season) {
            case SPRING -> 0.06f;
            case SUMMER -> 0.15f;
            case AUTUMN -> 0.05f;
            case WINTER -> 0.02f;
        };
    }

    public static boolean shouldStartWinterBlizzard(World world) {
        Season season = SeasonManager.getCurrentSeason(world);
        int day = SeasonManager.getDayOfSeason(world);
        return season == Season.WINTER && day == 1;
    }

    public static boolean isTropicalBiome(RegistryEntry<Biome> biomeEntry) {
        return biomeEntry.isIn(ConventionalBiomeTags.IS_JUNGLE);
    }

    public static boolean isHotBiome(RegistryEntry<Biome> biomeEntry) {
        return biomeEntry.isIn(ConventionalBiomeTags.IS_DESERT)
                || biomeEntry.isIn(ConventionalBiomeTags.IS_BADLANDS)
                || biomeEntry.isIn(ConventionalBiomeTags.IS_SAVANNA);
    }
}