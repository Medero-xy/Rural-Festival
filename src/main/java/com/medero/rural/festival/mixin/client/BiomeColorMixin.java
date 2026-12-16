package com.medero.rural.festival.mixin.client;

import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.season.Season;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biome.class)
public abstract class BiomeColorMixin {

    @Shadow
    public abstract float getBaseTemperature();

    @Shadow
    public abstract boolean hasPrecipitation();

    @Inject(method = "getGrassColor", at = @At("TAIL"), cancellable = true)
    private void injectSeasonalGrassColor(double x, double z, CallbackInfoReturnable<Integer> cir) {
        if (Minecraft.getInstance().level == null) return;

        Season currentSeason = SeasonManager.getCurrentSeason(Minecraft.getInstance().level);
        String seasonName = currentSeason.name().toLowerCase();

        BlockPos pos = BlockPos.containing(x, 64, z);

        // Pega a temperatura base do bioma pelo seu próprio Manager, em vez de depender de métodos obscuros da classe Biome
        float baseTemp = Minecraft.getInstance().level.getBiome(pos).value().getBaseTemperature();

        // Se chove (Planícies, Florestas), umidade média/alta. Se não chove (Deserto, Savana), umidade 0.
        float humidity = this.hasPrecipitation() ? 0.8f : 0.0f;

        int color = SeasonColormapLoader.getSeasonalColor("grass", seasonName, baseTemp, humidity);

        if (color != -1) {
            cir.setReturnValue(color);
        }
    }

    @Inject(method = "getFoliageColor", at = @At("TAIL"), cancellable = true)
    private void injectSeasonalFoliageColor(CallbackInfoReturnable<Integer> cir) {
        if (Minecraft.getInstance().level == null) return;

        Season currentSeason = SeasonManager.getCurrentSeason(Minecraft.getInstance().level);
        String seasonName = currentSeason.name().toLowerCase();

        // Temperatura base e umidade base
        float baseTemp = this.getBaseTemperature();
        float humidity = this.hasPrecipitation() ? 0.8f : 0.0f;

        int color = SeasonColormapLoader.getSeasonalColor("foliage", seasonName, baseTemp, humidity);

        if (color != -1) {
            cir.setReturnValue(color);
        }
    }
}