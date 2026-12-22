package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.client.sky.WeatherSky;
import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudRenderer.class)
public class CloudRendererMixin {

    // Esconde as nuvens do Minecraft onde o mod desenha as dele (ver WeatherSky)
    @Inject(
            method = "render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void ruralfestival$hideVanillaClouds(CallbackInfo ci) {
        if (WeatherSky.isActive()) {
            ci.cancel();
        }
    }
}
