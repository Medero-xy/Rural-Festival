package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.client.render.WeatherRendering;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WeatherRendering.class)
public class WeatherRenderingMixin {

    @Inject(
            method = "getPrecipitationAt(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/world/biome/Biome$Precipitation;",
            at = @At("RETURN"),
            cancellable = true
    )
    private void ruralfestival$forceSnowTest(
            World world,
            BlockPos pos,
            CallbackInfoReturnable<Biome.Precipitation> cir
    ) {
        if (world.isRaining()) {
            cir.setReturnValue(Biome.Precipitation.SNOW);
        }
    }

}