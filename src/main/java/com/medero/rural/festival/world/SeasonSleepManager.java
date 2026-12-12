package com.medero.rural.festival.world;

import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.world.World;

public class SeasonSleepManager {

    public static void register() {
        // 1. Permite DEITAR na cama a qualquer hora do dia
        EntitySleepEvents.ALLOW_SLEEP_TIME.register((player, sleepPos, vanillaResult) -> {

            // Se estiver no Overworld, nós ignoramos a checagem de tempo e deixamos deitar!
            if (player.getEntityWorld().getRegistryKey() == World.OVERWORLD) {
                return ActionResult.SUCCESS; // SUCCESS significa "Sim, o horário é válido"
            }

            // Para outras dimensões (Nether/End), deixamos o jogo decidir (vai explodir)
            return ActionResult.PASS;
        });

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