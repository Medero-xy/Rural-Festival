package com.medero.rural.festival.world;

import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class SeasonSleepManager {

    public static void register() {


        // 2. Impede que o jogador acorde imediatamente por ser de dia
        // O jogo checa isso constantemente enquanto o jogador tá na cama.
        EntitySleepEvents.ALLOW_BED.register((entity, sleepPos, state, vanillaResult) -> {
            if (entity instanceof Player && entity.level().dimension() == Level.OVERWORLD) {
                return InteractionResult.SUCCESS; // Mantém o player deitado
            }
            return InteractionResult.PASS;
        });
    }
}