package com.medero.rural.festival.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.medero.rural.festival.client.sky.WeatherFog;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public class FogRendererMixin {

    // Logo depois que o Minecraft escolhe a névoa e antes do Sodium e do Iris copiarem os valores
    @Inject(method = "setupFog",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/fog/FogData;renderDistanceStart:F", opcode = Opcodes.PUTFIELD))
    private void ruralfestival$weatherFog(Camera camera, int renderDistanceInChunks, DeltaTracker deltaTracker,
                                          float darkenWorldAmount, ClientLevel level, boolean shouldCreateBossFog,
                                          CallbackInfoReturnable<FogData> cir, @Local FogData fog) {
        WeatherFog.apply(fog, camera, level, deltaTracker.getGameTimeDeltaPartialTick(false));
    }
}
