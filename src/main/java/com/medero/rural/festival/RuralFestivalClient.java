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
import com.medero.rural.festival.client.ClientClimate;
import com.medero.rural.festival.client.ambiente.Ambiente;
import com.medero.rural.festival.client.ambiente.MoverScan;
import com.medero.rural.festival.client.ambiente.Movers;
import com.medero.rural.festival.client.ambiente.PixelAtlas;
import com.medero.rural.festival.client.ambiente.PixelTexture;
import com.medero.rural.festival.client.colormap.SeasonColormapLoader;
import com.medero.rural.festival.client.sky.WeatherEffects;
import com.medero.rural.festival.client.sky.WeatherSky;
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

        // Opções dos efeitos visuais: primeiro, porque os efeitos abaixo leem elas
        Ambiente.init();
        // Quem anda perto do jogador (para folhas no chão, pegadas e pó)
        Movers.setScanner(client -> MoverScan.scan(client.level, client.player, Ambiente.mobsInteract()));
        PixelAtlas.setUploader(new PixelTexture());

        ClientClimate.register();
        WeatherSky.register();
        WeatherEffects.register();

        // Verifica a cada tick se a estação mudou
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null) {
                SeasonManager.clientSeason = null;
                return;
            }

            Season currentRealSeason = SeasonManager.getCurrentSeason(client.level);
            if (SeasonManager.clientSeason == currentRealSeason) return;

            boolean primeiraVez = SeasonManager.clientSeason == null;
            SeasonManager.clientSeason = currentRealSeason;

            if (!primeiraVez) {
                client.level.clearTintCaches();       // esquece as cores da estação anterior
                client.levelExtractor.allChanged();   // redesenha todos os chunks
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