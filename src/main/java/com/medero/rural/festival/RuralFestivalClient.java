package com.medero.rural.festival;

import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonHudOverlay;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.server.packs.PackType;
import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import com.medero.rural.festival.world.SeasonClimateManager;

public class RuralFestivalClient implements ClientModInitializer {

    private static final int PARTICLE_INTERVAL = 2;
    private int tickCounter = 0;


    @Override
    public void onInitializeClient() {

        // =========================================================
        // A LINHA MÁGICA DA TRANSPARÊNCIA (Que estava faltando)
        // =========================================================
        BlockRenderLayerMap.putBlock(RuralBlocks.NATURAL_LEAF_LITTER, ChunkSectionLayer.CUTOUT);

        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SeasonColormapLoader());

        // Verifica a cada tick se a estação mudou
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != null) {
                Season currentRealSeason = com.medero.rural.festival.season.SeasonManager.getCurrentSeason(client.level);
                if (com.medero.rural.festival.season.SeasonManager.clientSeason == null) {
                    com.medero.rural.festival.season.SeasonManager.clientSeason = currentRealSeason;
                } else if (com.medero.rural.festival.season.SeasonManager.clientSeason != currentRealSeason) {
                    com.medero.rural.festival.season.SeasonManager.clientSeason = currentRealSeason;
                    if (client.levelRenderer != null) {
                        client.levelRenderer.allChanged();
                    }
                }
            } else {
                com.medero.rural.festival.season.SeasonManager.clientSeason = null;
            }
        });

        // Cor das Folhas da Bétula (Pega do seu Colormap)
        ColorProviderRegistry.BLOCK.register((state, view, pos, tintIndex) -> {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
            if (client.level == null || pos == null) return 0x80a755;

            Season currentSeason = com.medero.rural.festival.season.SeasonManager.getCurrentSeason(client.level);
            String seasonName = currentSeason.name().toLowerCase();

            double temperature = client.level.getBiome(pos).value().getBaseTemperature();
            boolean hasRain = client.level.getBiome(pos).value().hasPrecipitation();
            double humidity = hasRain ? Math.max(0.4, 1.0 - (temperature * 0.5)) : 0.0;

            int color = SeasonColormapLoader.getSeasonalColor("birch", seasonName, temperature, humidity);
            return color != -1 ? color : 0x80a755;
        }, net.minecraft.world.level.block.Blocks.BIRCH_LEAVES);

        HudRenderCallback.EVENT.register(new SeasonHudOverlay());

        // Cor Seca (Dry Foliage) para a nossa Leaf Litter
        ColorProviderRegistry.BLOCK.register((state, world, pos, tintIndex) -> {
            if (world != null && pos != null) {
                try {
                    return BiomeColors.getAverageDryFoliageColor(world, pos);
                } catch (Exception | NoSuchMethodError e) {
                    return 0xAFAFAF;
                }
            }
            return 0xAFAFAF;
        }, RuralBlocks.NATURAL_LEAF_LITTER);
        
    }


}