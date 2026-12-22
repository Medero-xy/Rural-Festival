package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.client.sky.WeatherEffects;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public class ClientLevelMixin {

    // Os respingos e o som da chuva do Minecraft dão lugar aos do mod (ver WeatherEffects)
    @Inject(method = "tickWeatherEffects()V", at = @At("HEAD"), cancellable = true)
    private void ruralfestival$hideVanillaSplashes(CallbackInfo ci) {
        if (WeatherEffects.isActive()) {
            ci.cancel();
        }
    }
}
