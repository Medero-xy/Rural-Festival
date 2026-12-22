package com.medero.rural.festival.mixin;

import com.medero.rural.festival.climate.ClimateMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

    // Desliga o sorteio de clima do Minecraft: quem manda é o mapa (SeasonWeatherManager)
    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
    private void ruralfestival$stopVanillaWeather(CallbackInfo ci) {
        if (ClimateMap.isActive((ServerLevel) (Object) this)) {
            ci.cancel();
        }
    }

    // Neve acumulando e caldeirão enchendo só onde está chovendo ou nevando de verdade
    @Redirect(method = "tickPrecipitation(Lnet/minecraft/core/BlockPos;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;isRaining()Z"))
    private boolean ruralfestival$regionalPrecipitation(ServerLevel level, BlockPos pos) {
        return ClimateMap.isActive(level)
                ? ClimateMap.at(level, pos.getX(), pos.getZ()).isWet()
                : level.isRaining();
    }
}
