package com.medero.rural.festival.client;

import com.medero.rural.festival.climate.ClimateMap;
import com.medero.rural.festival.climate.Weather;
import com.medero.rural.festival.world.SeasonWeatherManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.multiplayer.ClientLevel;

/** Mostra na tela o clima do lugar onde o jogador está. */
public class ClientClimate {

    private static ClientLevel lastLevel = null;
    private static float rain = 0.0f;
    private static float thunder = 0.0f;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientLevel level = client.level;
            if (level == null || client.player == null || !ClimateMap.isActive(level)) {
                lastLevel = null;
                return;
            }

            Weather weather = ClimateMap.at(level, client.player.getX(), client.player.getZ());
            boolean storm = weather == Weather.STORM;

            if (lastLevel != level) {
                // Acabou de entrar no mundo: já começa com o clima certo
                lastLevel = level;
                rain = weather.isWet() ? 1.0f : 0.0f;
                thunder = storm ? 1.0f : 0.0f;
            } else {
                rain = SeasonWeatherManager.approach(rain, weather.isWet());
                thunder = SeasonWeatherManager.approach(thunder, storm);
            }

            level.setRainLevel(rain);
            level.setThunderLevel(thunder);
        });
    }
}
