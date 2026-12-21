package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import com.medero.rural.festival.season.SeasonManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Prioridade maior que a do Sodium (1000), que também altera esses dois métodos
@Mixin(value = Biome.class, priority = 1100)
public abstract class BiomeColorMixin {

    @Shadow
    public abstract float getBaseTemperature();

    @Shadow
    public abstract boolean hasPrecipitation();

    // Temperatura real do bioma, sem o frio visual do BiomeVisualWeatherMixin
    @Unique
    private float ruralfestival$realTemperature;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void ruralfestival$saveRealTemperature(CallbackInfo ci) {
        this.ruralfestival$realTemperature = this.getBaseTemperature();
    }

    @Inject(method = "getGrassColor", at = @At("TAIL"), cancellable = true)
    private void injectSeasonalGrassColor(double x, double z, CallbackInfoReturnable<Integer> cir) {
        ruralfestival$applySeasonalColor("grass", cir);
    }

    @Inject(method = "getFoliageColor", at = @At("TAIL"), cancellable = true)
    private void injectSeasonalFoliageColor(CallbackInfoReturnable<Integer> cir) {
        ruralfestival$applySeasonalColor("foliage", cir);
    }

    @Unique
    private void ruralfestival$applySeasonalColor(String family, CallbackInfoReturnable<Integer> cir) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        String seasonName = SeasonManager.getCurrentSeason(level).name().toLowerCase();

        // Se chove (Planícies, Florestas), umidade alta. Se não chove (Deserto, Savana), umidade 0.
        float humidity = this.hasPrecipitation() ? 0.8f : 0.0f;

        int color = SeasonColormapLoader.getSeasonalColor(family, seasonName, this.ruralfestival$realTemperature, humidity);
        if (color != -1) {
            cir.setReturnValue(color);
        }
    }
}
