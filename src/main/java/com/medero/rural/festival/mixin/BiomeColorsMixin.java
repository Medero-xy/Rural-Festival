package com.medero.rural.festival.mixin;

import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.tag.ModTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeColors.class)
public class BiomeColorsMixin {

    @Inject(method = "getAverageGrassColor", at = @At("HEAD"), cancellable = true)
    private static void modifyGrassColor(BlockAndTintGetter renderView, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int customColor = getCustomColor(renderView, pos, ModTags.Blocks.SEASONAL_GRASS, "grass");
        if (customColor != -1) cir.setReturnValue(customColor);
    }

    @Inject(method = "getAverageFoliageColor", at = @At("HEAD"), cancellable = true)
    private static void modifyFoliageColor(BlockAndTintGetter renderView, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || pos == null) return;
        BlockState state = client.level.getBlockState(pos);

        if (state.is(ModTags.Blocks.SEASONAL_BIRCH)) {
            int customColor = getCustomColor(renderView, pos, ModTags.Blocks.SEASONAL_BIRCH, "birch");
            if (customColor != -1) cir.setReturnValue(customColor);
            return;
        }

        int customColor = getCustomColor(renderView, pos, ModTags.Blocks.SEASONAL_FOLIAGE, "foliage");
        if (customColor != -1) cir.setReturnValue(customColor);
    }

    private static int getCustomColor(BlockAndTintGetter renderView, BlockPos pos, net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag, String familyName) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || pos == null) return -1;

        BlockState state = client.level.getBlockState(pos);
        if (!state.is(tag)) return -1;

        Season currentSeason = SeasonManager.getCurrentSeason((Level) client.level);
        String seasonName = currentSeason.name().toLowerCase();

        double temperature = client.level.getBiome(pos).value().getBaseTemperature();
        boolean hasRain = client.level.getBiome(pos).value().hasPrecipitation();
        double humidity = hasRain ? Math.max(0.4, 1.0 - (temperature * 0.5)) : 0.0;

        return SeasonColormapLoader.getSeasonalColor(familyName, seasonName, temperature, humidity);
    }
}