package com.medero.rural.festival;

import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonHudOverlay;
import com.medero.rural.festival.season.SeasonManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.PackType;
import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class RuralFestivalClient implements ClientModInitializer {

    private static final int PARTICLE_INTERVAL = 2;
    private int tickCounter = 0;


    @Override
    public void onInitializeClient() {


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
                        client.levelRenderer.invalidateCompiledGeometry(
                                client.level,
                                client.options,
                                client.gameRenderer.mainCamera(),
                                client.getBlockColors());
                    }
                }
            } else {
                com.medero.rural.festival.season.SeasonManager.clientSeason = null;
            }
        });

        // Cor das Folhas da Bétula (Pega do seu Colormap)
        BlockColorRegistry.register(List.of(new BlockTintSource() {
            @Override
            public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
                Minecraft client = Minecraft.getInstance();
                if (client.level == null || pos == null) return 0x80a755;

                Season currentSeason = SeasonManager.getCurrentSeason(client.level);
                String seasonName = currentSeason.name().toLowerCase();
                double temperature = client.level.getBiome(pos).value().getBaseTemperature();
                boolean hasRain = client.level.getBiome(pos).value().hasPrecipitation();
                double humidity = hasRain ? Math.max(0.4, 1.0 - (temperature * 0.5)) : 0.0;

                int color = SeasonColormapLoader.getSeasonalColor("birch", seasonName, temperature, humidity);
                return color != -1 ? color : 0x80a755;
            }

            @Override
            public int color(BlockState state) {
                return 0x80a755;
            }
        }), Blocks.BIRCH_LEAVES);

        HudElementRegistry.addLast(RuralFestival.id("season_hud"), new SeasonHudOverlay());

        // Cor Seca (Dry Foliage) para a nossa Leaf Litter
        BlockColorRegistry.register(List.of(new BlockTintSource() {
            @Override
            public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
                return BiomeColors.getAverageDryFoliageColor(level, pos);
            }

            @Override
            public int color(BlockState state) {
                return 0xAFAFAF;
            }
        }), RuralBlocks.NATURAL_LEAF_LITTER);
        
    }


}