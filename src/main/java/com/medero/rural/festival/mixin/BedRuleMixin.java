package com.medero.rural.festival.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.medero.rural.festival.world.SeasonSleepManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * O Minecraft pergunta à "regra da cama" se dá para dormir em dois lugares: ao deitar
 * (ServerPlayer.startSleepInBed) e a cada tick deitado (Player.tick, que acorda o jogador
 * quando vira dia). Os dois passam a seguir o SeasonSleepManager.
 */
@Mixin({Player.class, ServerPlayer.class})
public abstract class BedRuleMixin {

    @WrapOperation(method = "*",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/attribute/BedRule;canSleep(Lnet/minecraft/world/level/Level;)Z"))
    private boolean ruralfestival$sleepAnyTime(BedRule rule, Level level, Operation<Boolean> original) {
        return original.call(rule, level) || SeasonSleepManager.canSleepAnyTime(rule, level);
    }
}
