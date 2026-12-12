package com.medero.rural.festival.mixin;

import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import com.medero.rural.festival.tag.ModTags;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.color.world.BiomeColors;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeColors.class)
public class BiomeColorsMixin {

    @Inject(method = "getGrassColor", at = @At("HEAD"), cancellable = true)
    private static void modifyGrassColor(BlockRenderView renderView, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int customColor = getCustomColor(renderView, pos, ModTags.Blocks.SEASONAL_GRASS, "grass");
        if (customColor != -1) cir.setReturnValue(customColor);
    }

    @Inject(method = "getFoliageColor", at = @At("HEAD"), cancellable = true)
    private static void modifyFoliageColor(BlockRenderView renderView, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || pos == null) return;
        BlockState state = client.world.getBlockState(pos);

        if (state.isIn(ModTags.Blocks.SEASONAL_BIRCH)) {
            int customColor = getCustomColor(renderView, pos, ModTags.Blocks.SEASONAL_BIRCH, "birch");
            if (customColor != -1) cir.setReturnValue(customColor);
            return;
        }

        int customColor = getCustomColor(renderView, pos, ModTags.Blocks.SEASONAL_FOLIAGE, "foliage");
        if (customColor != -1) cir.setReturnValue(customColor);
    }

    private static int getCustomColor(BlockRenderView renderView, BlockPos pos, net.minecraft.registry.tag.TagKey<net.minecraft.block.Block> tag, String familyName) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || pos == null) return -1;

        BlockState state = client.world.getBlockState(pos);
        if (!state.isIn(tag)) return -1;

        Season currentSeason = SeasonManager.getCurrentSeason((World) client.world);
        String seasonName = currentSeason.name().toLowerCase();

        double temperature = client.world.getBiome(pos).value().getTemperature();
        boolean hasRain = client.world.getBiome(pos).value().hasPrecipitation();
        double humidity = hasRain ? Math.max(0.4, 1.0 - (temperature * 0.5)) : 0.0;

        return SeasonColormapLoader.getSeasonalColor(familyName, seasonName, temperature, humidity);
    }
}