package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import com.medero.rural.festival.world.SeasonClimateManager;
import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.season.Season;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biome.class)
public abstract class BiomeColorMixin {

    @Shadow
    public abstract float getTemperature();

    @Shadow
    public abstract boolean hasPrecipitation();

    @Inject(method = "getGrassColorAt", at = @At("TAIL"), cancellable = true)
    private void injectSeasonalGrassColor(double x, double z, CallbackInfoReturnable<Integer> cir) {
        if (MinecraftClient.getInstance().world == null) return;

        Season currentSeason = SeasonManager.getCurrentSeason(MinecraftClient.getInstance().world);
        String seasonName = currentSeason.name().toLowerCase();

        BlockPos pos = BlockPos.ofFloored(x, 64, z);

        // Pega a temperatura base do bioma pelo seu próprio Manager, em vez de depender de métodos obscuros da classe Biome
        float baseTemp = MinecraftClient.getInstance().world.getBiome(pos).value().getTemperature();

        // Se chove (Planícies, Florestas), umidade média/alta. Se não chove (Deserto, Savana), umidade 0.
        float humidity = this.hasPrecipitation() ? 0.8f : 0.0f;

        int color = SeasonColormapLoader.getSeasonalColor("grass", seasonName, baseTemp, humidity);

        if (color != -1) {
            cir.setReturnValue(color);
        }
    }

    @Inject(method = "getFoliageColor", at = @At("TAIL"), cancellable = true)
    private void injectSeasonalFoliageColor(CallbackInfoReturnable<Integer> cir) {
        if (MinecraftClient.getInstance().world == null) return;

        Season currentSeason = SeasonManager.getCurrentSeason(MinecraftClient.getInstance().world);
        String seasonName = currentSeason.name().toLowerCase();

        // Temperatura base e umidade base
        float baseTemp = this.getTemperature();
        float humidity = this.hasPrecipitation() ? 0.8f : 0.0f;

        int color = SeasonColormapLoader.getSeasonalColor("foliage", seasonName, baseTemp, humidity);

        if (color != -1) {
            cir.setReturnValue(color);
        }
    }
}