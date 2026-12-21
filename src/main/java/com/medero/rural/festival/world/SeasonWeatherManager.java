package com.medero.rural.festival.world;

import com.medero.rural.festival.climate.ClimateMap;
import com.medero.rural.festival.climate.Weather;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Liga o mapa de clima ao servidor. O Minecraft só tem um clima para o mundo todo, então aqui
 * ele fica "chovendo" quando chove perto de algum jogador. Quem decide se chove em cada bloco
 * é o ClimateMap (ver LevelMixin e ServerLevelMixin).
 */
public class SeasonWeatherManager {

    private static final int CHECK_INTERVAL = 20;
    private static final int NEARBY = 128; // blocos ao redor do jogador
    private static final float FADE_SPEED = 0.01f;

    private static boolean rainNearby = false;
    private static boolean stormNearby = false;

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(world -> {
            if (!ClimateMap.isActive(world)) {
                return;
            }
            if (world.getGameTime() % CHECK_INTERVAL == 0) {
                checkNearPlayers(world);
            }
            world.setRainLevel(approach(world.getRainLevel(1.0f), rainNearby));
            world.setThunderLevel(approach(world.getThunderLevel(1.0f), stormNearby));
        });
    }

    private static void checkNearPlayers(ServerLevel world) {
        rainNearby = false;
        stormNearby = false;

        for (ServerPlayer player : world.players()) {
            BlockPos pos = player.blockPosition();
            for (int dx = -NEARBY; dx <= NEARBY; dx += NEARBY) {
                for (int dz = -NEARBY; dz <= NEARBY; dz += NEARBY) {
                    Weather weather = ClimateMap.at(world, pos.getX() + dx, pos.getZ() + dz);
                    rainNearby |= weather.isWet();
                    stormNearby |= weather == Weather.STORM;
                }
            }
        }
    }

    /** Aproxima o valor aos poucos, para a chuva começar e parar com suavidade. */
    public static float approach(float current, boolean active) {
        return active ? Math.min(1.0f, current + FADE_SPEED) : Math.max(0.0f, current - FADE_SPEED);
    }
}
