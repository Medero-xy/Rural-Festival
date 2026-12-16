package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WeatherEffectRenderer.class)
public class WeatherRenderingMixin {

    @Inject(
            method = "getPrecipitationAt(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;",
            at = @At("RETURN"),
            cancellable = true
    )
    private void ruralfestival$forceSnowTest(
            Level world,
            BlockPos pos,
            CallbackInfoReturnable<Biome.Precipitation> cir
    ) {
        if (world.isRaining()) {
            cir.setReturnValue(Biome.Precipitation.SNOW);
        }
    }

}