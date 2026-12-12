package com.medero.rural.festival.world;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.CropBlock;
import net.minecraft.block.FarmlandBlock;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import com.medero.rural.festival.RuralFestival;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class DailyFarmingManager {

    private static final Map<String, Long> LAST_PROCESSED_DAY = new HashMap<>();

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(DailyFarmingManager::onEndWorldTick);
    }

    private static void onEndWorldTick(ServerWorld world) {
        if (world.getRegistryKey() != World.OVERWORLD) {
            return;
        }

        long currentDay = world.getTimeOfDay() / 24000L;
        String worldKey = world.getRegistryKey().getValue().toString();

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

    private static void processDailyFarmlandAndCrops(ServerWorld world) {
        Set<BlockPos> farmlandToDry = new HashSet<>();

        int scannedPositions = 0;
        int foundCropBlocks = 0;
        int foundWateredCrops = 0;
        int grownCrops = 0;

        RuralFestival.LOGGER.info("=== Iniciando processamento diário de plantações ===");

        for (ServerPlayerEntity player : world.getPlayers()) {
            BlockPos playerPos = player.getBlockPos();
            int radius = 16;

            RuralFestival.LOGGER.info("Escaneando área ao redor do player {} em {}", player.getName().getString(), playerPos);

            BlockPos min = playerPos.add(-radius, -8, -radius);
            BlockPos max = playerPos.add(radius, 8, radius);

            for (BlockPos pos : BlockPos.iterate(min, max)) {
                scannedPositions++;

                BlockState cropState = world.getBlockState(pos);
                Block cropBlock = cropState.getBlock();

                if (!(cropBlock instanceof CropBlock crop)) {
                    continue;
                }

                foundCropBlocks++;
                RuralFestival.LOGGER.info("Crop encontrada em {} -> bloco={}", pos, cropBlock.getClass().getSimpleName());

                if (crop.isMature(cropState)) {
                    RuralFestival.LOGGER.info("Crop em {} já está madura", pos);
                    continue;
                }

                BlockPos farmlandPos = pos.down();
                BlockState farmlandState = world.getBlockState(farmlandPos);

                RuralFestival.LOGGER.info("Bloco abaixo em {} -> {}", farmlandPos, farmlandState.getBlock().getClass().getSimpleName());

                if (!(farmlandState.getBlock() instanceof FarmlandBlock)) {
                    RuralFestival.LOGGER.info("Bloco abaixo NÃO é FarmlandBlock");
                    continue;
                }

                if (!farmlandState.contains(FarmlandBlock.MOISTURE)) {
                    RuralFestival.LOGGER.info("Farmland em {} não contém propriedade MOISTURE", farmlandPos);
                    continue;
                }

                int moisture = farmlandState.get(FarmlandBlock.MOISTURE);
                RuralFestival.LOGGER.info("Farmland em {} tem moisture={}", farmlandPos, moisture);

                if (moisture <= 0) {
                    RuralFestival.LOGGER.info("Farmland em {} está seca, crop não cresce", farmlandPos);
                    continue;
                }

                foundWateredCrops++;

                int currentAge = crop.getAge(cropState);
                int nextAge = Math.min(currentAge + 1, crop.getMaxAge());

                RuralFestival.LOGGER.info("Crop em {} vai crescer de {} para {}", pos, currentAge, nextAge);

                world.setBlockState(pos, crop.withAge(nextAge), 3);
                farmlandToDry.add(farmlandPos.toImmutable());
                grownCrops++;
            }
        }

        for (BlockPos farmlandPos : farmlandToDry) {
            BlockState farmlandState = world.getBlockState(farmlandPos);

            if (farmlandState.getBlock() instanceof FarmlandBlock && farmlandState.contains(FarmlandBlock.MOISTURE)) {
                world.setBlockState(farmlandPos, farmlandState.with(FarmlandBlock.MOISTURE, 0), 3);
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