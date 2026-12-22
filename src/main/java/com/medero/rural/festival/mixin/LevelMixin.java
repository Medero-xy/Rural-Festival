package com.medero.rural.festival.mixin;

import com.medero.rural.festival.climate.ClimateMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelMixin {

    // "Está chovendo neste bloco?" passa a ser respondido pelo mapa de clima
    @Inject(method = "isRainingAt", at = @At("HEAD"), cancellable = true)
    private void ruralfestival$regionalRain(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        if (ClimateMap.isActive(level)) {
            cir.setReturnValue(ClimateMap.isRainingOn(level, pos));
        }
    }
}
