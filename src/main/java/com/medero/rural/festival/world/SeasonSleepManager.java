package com.medero.rural.festival.world;

import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.world.World;

public class SeasonSleepManager {

    public static void register() {


        // 2. Impede que o jogador acorde imediatamente por ser de dia
        // O jogo checa isso constantemente enquanto o jogador tá na cama.
        EntitySleepEvents.ALLOW_BED.register((entity, sleepPos, state, vanillaResult) -> {
            if (entity instanceof PlayerEntity && entity.getEntityWorld().getRegistryKey() == World.OVERWORLD) {
                return ActionResult.SUCCESS; // Mantém o player deitado
            }
            return ActionResult.PASS;
        });
    }
}