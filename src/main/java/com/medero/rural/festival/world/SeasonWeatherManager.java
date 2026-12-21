package com.medero.rural.festival.world;

import com.medero.rural.festival.RuralFestival;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.season.TimeUtil;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

public class SeasonWeatherManager {

    private static final long DAY_LENGTH = 24000L;
    private static final int WEATHER_CHECK_INTERVAL = 1200;
    private static final int MIN_RAIN_TIME = 6000;
    private static final int MAX_RAIN_TIME = 12000;
    private static final int MIN_CLEAR_TIME = 6000;
    private static final int MAX_CLEAR_TIME = 18000;

    // Chance de nevar em cada um dos últimos dias do outono (0.20f = 20%)
    private static final float LATE_AUTUMN_SNOW_CHANCE = 0.20f;

    private static Season lastCheckedSeason = null;
    private static long lastCheckedDay = -1L;

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(world -> {
            if (world.dimension() != Level.OVERWORLD) {
                return;
            }

            checkNewDay(world);

            if (world.getGameTime() % WEATHER_CHECK_INTERVAL == 0) {
                updateWeather(world);
            }
        });

        // Ao sair do mundo, esquece o último dia para não misturar com o próximo mundo aberto
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            lastCheckedSeason = null;
            lastCheckedDay = -1L;
        });
    }

    // Roda uma vez quando o dia muda
    private static void checkNewDay(ServerLevel world) {
        long currentDay = TimeUtil.getDayTime(world) / DAY_LENGTH;
        if (currentDay == lastCheckedDay) {
            return;
        }

        Season currentSeason = SeasonManager.getCurrentSeason(world);
        boolean worldJustOpened = lastCheckedDay == -1L;
        boolean seasonChanged = currentSeason != lastCheckedSeason;

        lastCheckedDay = currentDay;
        lastCheckedSeason = currentSeason;

        // Acabou de abrir o mundo: mantém o clima que estava salvo
        if (worldJustOpened) {
            return;
        }

        if (seasonChanged && currentSeason == Season.WINTER) {
            startRain(world);
            RuralFestival.LOGGER.info("Inverno começou: iniciando neve.");
        } else if (SeasonManager.isLateAutumn(world)) {
            rollLateAutumnSnow(world);
        }
    }

    // Últimos dias do outono: um único sorteio por dia
    private static void rollLateAutumnSnow(ServerLevel world) {
        if (world.getRandom().nextFloat() < LATE_AUTUMN_SNOW_CHANCE) {
            startRain(world);
            RuralFestival.LOGGER.info("Fim do outono: hoje vai nevar.");
        } else {
            // Céu limpo até o próximo dia
            int timeLeftToday = (int) (DAY_LENGTH - TimeUtil.getDayTime(world) % DAY_LENGTH);
            world.getServer().setWeatherParameters(timeLeftToday, 0, false, false);
        }
    }

    private static void updateWeather(ServerLevel world) {
        if (world.players().isEmpty() || world.isRaining() || world.isThundering()) {
            return;
        }

        // Nos últimos dias do outono quem decide é o sorteio diário
        if (SeasonManager.isLateAutumn(world)) {
            return;
        }

        BlockPos pos = world.players().get(0).blockPosition();
        float rainChance = SeasonClimateManager.getSeasonRainChance(world, pos);
        // No primeiro dia do inverno nunca tem tempestade
        float thunderChance = isFirstWinterDay(world) ? 0.0f : SeasonClimateManager.getSeasonThunderChance(world, pos);
        float roll = world.getRandom().nextFloat();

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

    private static boolean isFirstWinterDay(ServerLevel world) {
        return SeasonManager.getCurrentSeason(world) == Season.WINTER && SeasonManager.getDayOfSeason(world) == 1;
    }

    // Chuva normal. Quando está frio o suficiente, o jogo mostra como neve
    private static void startRain(ServerLevel world) {
        int rainTime = randomBetween(world, MIN_RAIN_TIME, MAX_RAIN_TIME);
        world.getServer().setWeatherParameters(0, rainTime, true, false);
    }

    private static void startThunderstorm(ServerLevel world) {
        int rainTime = randomBetween(world, MIN_RAIN_TIME, MAX_RAIN_TIME);
        world.getServer().setWeatherParameters(0, rainTime, true, true);
    }

    private static void keepClear(ServerLevel world) {
        int clearTime = randomBetween(world, MIN_CLEAR_TIME, MAX_CLEAR_TIME);
        world.getServer().setWeatherParameters(clearTime, 0, false, false);
    }

    private static int randomBetween(ServerLevel world, int min, int max) {
        return world.getRandom().nextIntBetweenInclusive(min, max);
    }
}
