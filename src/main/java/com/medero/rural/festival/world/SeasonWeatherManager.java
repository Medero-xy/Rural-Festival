package com.medero.rural.festival.world;

import com.medero.rural.festival.RuralFestival;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class SeasonWeatherManager {

    private static final int WEATHER_CHECK_INTERVAL = 1200;
    private static final int MIN_RAIN_TIME = 6000;
    private static final int MAX_RAIN_TIME = 12000;
    private static final int MIN_THUNDER_TIME = 4000;
    private static final int MAX_THUNDER_TIME = 9000;
    private static final int MIN_CLEAR_TIME = 6000;
    private static final int MAX_CLEAR_TIME = 18000;

    private static Season lastCheckedSeason = null;
    private static long lastWinterBlizzardDay = -1L;

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (world.isClient()) {
                return;
            }

            if (world.getRegistryKey() != World.OVERWORLD) {
                return;
            }

            checkSeasonTransition(world);

            if (world.getTime() % WEATHER_CHECK_INTERVAL != 0) {
                return;
            }

            updateWeather(world);
        });
    }

    private static void checkSeasonTransition(ServerWorld world) {
        Season currentSeason = SeasonManager.getCurrentSeason(world);

        if (lastCheckedSeason == null) {
            lastCheckedSeason = currentSeason;
            return;
        }

        if (lastCheckedSeason != currentSeason) {
            RuralFestival.LOGGER.info("Mudança de estação detectada: {} -> {}", lastCheckedSeason, currentSeason);

            if (currentSeason == Season.WINTER) {
                tryStartWinterBlizzard(world);
            }

            lastCheckedSeason = currentSeason;
        }
    }

    private static void updateWeather(ServerWorld world) {
        if (!world.getPlayers().isEmpty()) {
            ServerPlayerEntity anchorPlayer = world.getPlayers().get(0);
            BlockPos pos = anchorPlayer.getBlockPos();

            float rainChance = SeasonClimateManager.getSeasonRainChance(world, pos);
            float thunderChance = SeasonClimateManager.getSeasonThunderChance(world, pos);
            float roll = world.random.nextFloat();

            if (!world.isRaining() && !world.isThundering()) {
                if (roll < thunderChance) {
                    startThunderstorm(world);
                    RuralFestival.LOGGER.info("Clima sazonal: iniciando tempestade.");
                } else if (roll < rainChance) {
                    startRain(world);
                    RuralFestival.LOGGER.info("Clima sazonal: iniciando chuva.");
                } else {
                    keepClear(world);
                }
            }
        }
    }

    private static void tryStartWinterBlizzard(ServerWorld world) {
        long currentDay = world.getTimeOfDay() / 24000L;

        if (lastWinterBlizzardDay == currentDay) {
            return;
        }

        startThunderstorm(world);
        lastWinterBlizzardDay = currentDay;
        RuralFestival.LOGGER.info("Inverno começou: iniciando nevasca de entrada.");
    }

    private static void startRain(ServerWorld world) {
        int rainTime = randomBetween(world, MIN_RAIN_TIME, MAX_RAIN_TIME);
        world.setWeather(0, rainTime, true, false);
    }

    private static void startThunderstorm(ServerWorld world) {
        int rainTime = randomBetween(world, MIN_RAIN_TIME, MAX_RAIN_TIME);
        int thunderTime = randomBetween(world, MIN_THUNDER_TIME, MAX_THUNDER_TIME);
        world.setWeather(0, rainTime, true, true);
    }

    private static void keepClear(ServerWorld world) {
        int clearTime = randomBetween(world, MIN_CLEAR_TIME, MAX_CLEAR_TIME);
        world.setWeather(clearTime, 0, false, false);
    }

    private static int randomBetween(ServerWorld world, int min, int max) {
        return world.random.nextBetween(min, max);
    }
}