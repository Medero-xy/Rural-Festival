package com.medero.rural.festival.world;

import com.medero.rural.festival.season.TimeUtil;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import com.medero.rural.festival.RuralFestival;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class DailyFarmingManager {

    private static final Map<String, Long> LAST_PROCESSED_DAY = new HashMap<>();

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(DailyFarmingManager::onEndWorldTick);
    }

    private static void onEndWorldTick(ServerLevel world) {
        if (world.dimension() != Level.OVERWORLD) {
            return;
        }

        long currentDay = TimeUtil.getDayTime(world) / 24000L;
        String worldKey = world.dimension().identifier().toString();

        Long lastProcessedDay = LAST_PROCESSED_DAY.get(worldKey);

        if (lastProcessedDay == null) {
            LAST_PROCESSED_DAY.put(worldKey, currentDay);
            return;
        }

        if (currentDay > lastProcessedDay) {
            LAST_PROCESSED_DAY.put(worldKey, currentDay);
            processDailyFarmlandAndCrops(world);
        }
    }

    private static void processDailyFarmlandAndCrops(ServerLevel world) {
        Set<BlockPos> farmlandToDry = new HashSet<>();

        int scannedPositions = 0;
        int foundCropBlocks = 0;
        int foundWateredCrops = 0;
        int grownCrops = 0;

        RuralFestival.LOGGER.info("=== Iniciando processamento diário de plantações ===");

        for (ServerPlayer player : world.players()) {
            BlockPos playerPos = player.blockPosition();
            int radius = 16;

            RuralFestival.LOGGER.info("Escaneando área ao redor do player {} em {}", player.getName().getString(), playerPos);

            BlockPos min = playerPos.offset(-radius, -8, -radius);
            BlockPos max = playerPos.offset(radius, 8, radius);

            for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
                scannedPositions++;

                BlockState cropState = world.getBlockState(pos);
                Block cropBlock = cropState.getBlock();

                if (!(cropBlock instanceof CropBlock crop)) {
                    continue;
                }

                foundCropBlocks++;
                RuralFestival.LOGGER.info("Crop encontrada em {} -> bloco={}", pos, cropBlock.getClass().getSimpleName());

                if (crop.isMaxAge(cropState)) {
                    RuralFestival.LOGGER.info("Crop em {} já está madura", pos);
                    continue;
                }

                BlockPos farmlandPos = pos.below();
                BlockState farmlandState = world.getBlockState(farmlandPos);

                RuralFestival.LOGGER.info("Bloco abaixo em {} -> {}", farmlandPos, farmlandState.getBlock().getClass().getSimpleName());

                if (!(farmlandState.getBlock() instanceof FarmlandBlock)) {
                    RuralFestival.LOGGER.info("Bloco abaixo NÃO é FarmlandBlock");
                    continue;
                }

                if (!farmlandState.hasProperty(FarmlandBlock.MOISTURE)) {
                    RuralFestival.LOGGER.info("Farmland em {} não contém propriedade MOISTURE", farmlandPos);
                    continue;
                }

                int moisture = farmlandState.getValue(FarmlandBlock.MOISTURE);
                RuralFestival.LOGGER.info("Farmland em {} tem moisture={}", farmlandPos, moisture);

                if (moisture <= 0) {
                    RuralFestival.LOGGER.info("Farmland em {} está seca, crop não cresce", farmlandPos);
                    continue;
                }

                foundWateredCrops++;

                int currentAge = crop.getAge(cropState);
                int nextAge = Math.min(currentAge + 1, crop.getMaxAge());

                RuralFestival.LOGGER.info("Crop em {} vai crescer de {} para {}", pos, currentAge, nextAge);

                world.setBlock(pos, crop.getStateForAge(nextAge), 3);
                farmlandToDry.add(farmlandPos.immutable());
                grownCrops++;
            }
        }

        for (BlockPos farmlandPos : farmlandToDry) {
            BlockState farmlandState = world.getBlockState(farmlandPos);

            if (farmlandState.getBlock() instanceof FarmlandBlock && farmlandState.hasProperty(FarmlandBlock.MOISTURE)) {
                world.setBlock(farmlandPos, farmlandState.setValue(FarmlandBlock.MOISTURE, 0), 3);
                RuralFestival.LOGGER.info("Farmland em {} foi secada após processamento", farmlandPos);
            }
        }

        RuralFestival.LOGGER.info(
                "Resumo do processamento: scannedPositions={}, foundCropBlocks={}, foundWateredCrops={}, grownCrops={}, driedFarmlands={}",
                scannedPositions, foundCropBlocks, foundWateredCrops, grownCrops, farmlandToDry.size()
        );
        RuralFestival.LOGGER.info("=== Fim do processamento diário ===");
    }
}