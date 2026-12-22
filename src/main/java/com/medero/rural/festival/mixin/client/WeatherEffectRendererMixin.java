package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.client.sky.WeatherEffects;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public class WeatherEffectRendererMixin {

    // A chuva e a neve do Minecraft dão lugar às do mod (ver WeatherEffects)
    @Inject(method = "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/oit/OitStage;)V",
            at = @At("HEAD"), cancellable = true)
    private void ruralfestival$hideVanillaRain(CallbackInfo ci) {
        if (WeatherEffects.isActive()) {
            ci.cancel();
        }
    }
}
