package com.medero.rural.festival.world;

import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;


public class SeasonClimateManager {

    // Frio suficiente para nevar? Os últimos dias do outono contam como inverno
    public static boolean isColdEnoughToSnow(Level world, BlockPos pos) {
        return isColdEnoughToSnow(world, pos, SeasonManager.getCurrentDay(world));
    }

    public static boolean isColdEnoughToSnow(Level world, BlockPos pos, long day) {
        Season season = SeasonManager.isLateAutumn(day) ? Season.WINTER : SeasonManager.getSeasonOfDay(day);
        return isColdIn(world, pos, season);
    }

    /** Frio suficiente para nevar (e para a neve e o gelo não derreterem) nesta estação? */
    public static boolean isColdIn(Level world, BlockPos pos, Season season) {
        return temperatureAt(world, pos, season) <= SNOW_POINT;
    }

    public static final float SNOW_POINT = 0.15f;

    /** Temperatura aqui: a do bioma, mais a da estação, e mais frio no alto das montanhas. */
    public static float temperatureAt(Level world, BlockPos pos, Season season) {
        float baseTemperature = world.getBiome(pos).value().getBaseTemperature();
        return baseTemperature + getSeasonTemperatureOffset(world, pos, season) - altitudeCooling(world, pos);
    }

    // Como no Minecraft: a partir de 17 blocos acima do mar, esfria 0.05 a cada 40 blocos.
    // Assim o topo das montanhas guarda neve mesmo fora do inverno.
    private static float altitudeCooling(Level world, BlockPos pos) {
        int start = world.getSeaLevel() + 17;
        return pos.getY() > start ? (pos.getY() - start) * 0.05f / 40f : 0;
    }

    /**
     * A neve e o gelo derretem aqui agora? Só na primavera, no verão e no fim do inverno (dia 29
     * em diante, que já conta como primavera), e só onde está quente. Picos gelados, geleiras e
     * biomas de neve que continuam frios na estação ficam congelados.
     */
    public static boolean shouldThaw(Level world, BlockPos pos) {
        Season season = SeasonManager.getCurrentSeason(world);
        int day = SeasonManager.getDayOfSeason(world);
        Season felt = switch (season) {
            case SPRING, SUMMER -> season;
            case WINTER -> day >= 29 ? Season.SPRING : null;
            case AUTUMN -> null;
        };
        return felt != null && !isColdIn(world, pos, felt);
    }

    public static float getSeasonTemperatureOffset(Level world, BlockPos pos) {
        return getSeasonTemperatureOffset(world, pos, SeasonManager.getCurrentSeason(world));
    }

    private static float getSeasonTemperatureOffset(Level world, BlockPos pos, Season season) {
        Holder<Biome> biomeEntry = world.getBiome(pos);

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

    public static float getEffectiveTemperature(Level world, BlockPos pos) {
        return temperatureAt(world, pos, SeasonManager.getCurrentSeason(world));
    }

    public static boolean canSeasonallySnow(Level world, BlockPos pos) {
        Holder<Biome> biomeEntry = world.getBiome(pos);

        if (!biomeEntry.value().hasPrecipitation()) {
            return false;
        }

        if (isNeverSnowBiome(biomeEntry) || isSavannaBiome(biomeEntry)) {
            return false;
        }

        return getEffectiveTemperature(world, pos) <= 0.15f;
    }

    public static boolean isNeverSnowBiome(Holder<Biome> biomeEntry) {
        return biomeEntry.is(ConventionalBiomeTags.IS_DESERT)
                || biomeEntry.is(ConventionalBiomeTags.IS_BADLANDS);
    }

    public static boolean isSavannaBiome(Holder<Biome> biomeEntry) {
        return biomeEntry.is(ConventionalBiomeTags.IS_SAVANNA);
    }

    public static boolean isEarlyColdBiome(Holder<Biome> biomeEntry) {
        return biomeEntry.is(ConventionalBiomeTags.IS_SNOWY)
                || biomeEntry.is(ConventionalBiomeTags.IS_ICY)
                || biomeEntry.is(ConventionalBiomeTags.IS_TAIGA);
    }

    public static float getSeasonRainChance(Level world, BlockPos pos) {
        Season season = SeasonManager.getCurrentSeason(world);
        Holder<Biome> biomeEntry = world.getBiome(pos);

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

    public static float getSeasonThunderChance(Level world, BlockPos pos) {
        Season season = SeasonManager.getCurrentSeason(world);
        Holder<Biome> biomeEntry = world.getBiome(pos);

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

    public static boolean shouldStartWinterBlizzard(Level world) {
        Season season = SeasonManager.getCurrentSeason(world);
        int day = SeasonManager.getDayOfSeason(world);
        return season == Season.WINTER && day == 1;
    }

    public static boolean isTropicalBiome(Holder<Biome> biomeEntry) {
        return biomeEntry.is(ConventionalBiomeTags.IS_JUNGLE);
    }

    public static boolean isHotBiome(Holder<Biome> biomeEntry) {
        return biomeEntry.is(ConventionalBiomeTags.IS_DESERT)
                || biomeEntry.is(ConventionalBiomeTags.IS_BADLANDS)
                || biomeEntry.is(ConventionalBiomeTags.IS_SAVANNA);
    }
}