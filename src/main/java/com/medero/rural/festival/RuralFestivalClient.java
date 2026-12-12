package com.medero.rural.festival;

import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonHudOverlay;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.resource.ResourceType;
import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.color.world.BiomeColors;
import net.minecraft.client.render.RenderLayer;

import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
// Não importe RenderLayer normal!

public class RuralFestivalClient implements ClientModInitializer {

    private static final int PARTICLE_INTERVAL = 2;
    private int tickCounter = 0;


    @Override
    public void onInitializeClient() {

        // =========================================================
        // A LINHA MÁGICA DA TRANSPARÊNCIA (Que estava faltando)
        // =========================================================
        BlockRenderLayerMap.putBlock(RuralBlocks.NATURAL_LEAF_LITTER, BlockRenderLayer.CUTOUT_MIPPED);

        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SeasonColormapLoader());

        // Verifica a cada tick se a estação mudou
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world != null) {
                Season currentRealSeason = com.medero.rural.festival.season.SeasonManager.getCurrentSeason(client.world);
                if (com.medero.rural.festival.season.SeasonManager.clientSeason == null) {
                    com.medero.rural.festival.season.SeasonManager.clientSeason = currentRealSeason;
                } else if (com.medero.rural.festival.season.SeasonManager.clientSeason != currentRealSeason) {
                    com.medero.rural.festival.season.SeasonManager.clientSeason = currentRealSeason;
                    if (client.worldRenderer != null) {
                        client.worldRenderer.reload();
                    }
                }
            } else {
                com.medero.rural.festival.season.SeasonManager.clientSeason = null;
            }
        });

        // Cor das Folhas da Bétula (Pega do seu Colormap)
        ColorProviderRegistry.BLOCK.register((state, view, pos, tintIndex) -> {
            net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
            if (client.world == null || pos == null) return 0x80a755;

            Season currentSeason = com.medero.rural.festival.season.SeasonManager.getCurrentSeason(client.world);
            String seasonName = currentSeason.name().toLowerCase();

            double temperature = client.world.getBiome(pos).value().getTemperature();
            boolean hasRain = client.world.getBiome(pos).value().hasPrecipitation();
            double humidity = hasRain ? Math.max(0.4, 1.0 - (temperature * 0.5)) : 0.0;

            int color = SeasonColormapLoader.getSeasonalColor("birch", seasonName, temperature, humidity);
            return color != -1 ? color : 0x80a755;
        }, net.minecraft.block.Blocks.BIRCH_LEAVES);

        HudRenderCallback.EVENT.register(new SeasonHudOverlay());

        // Cor Seca (Dry Foliage) para a nossa Leaf Litter
        ColorProviderRegistry.BLOCK.register((state, world, pos, tintIndex) -> {
            if (world != null && pos != null) {
                try {
                    return BiomeColors.getDryFoliageColor(world, pos);
                } catch (Exception | NoSuchMethodError e) {
                    return 0xAFAFAF;
                }
            }
            return 0xAFAFAF;
        }, RuralBlocks.NATURAL_LEAF_LITTER);
        
    }


}