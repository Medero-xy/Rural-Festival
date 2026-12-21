package com.medero.rural.festival.world;

import com.medero.rural.festival.RuralFestival;
import com.medero.rural.festival.climate.ClimateMap;
import com.medero.rural.festival.crop.DailyGrowableCrop;
import com.medero.rural.festival.season.SeasonManager;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Base diária das plantações.
 *
 * Todo chunk com terra arada guarda até que dia já foi contado. Na virada do dia, as plantas
 * sobre terra molhada crescem um estágio e a terra seca. Se o chunk estava descarregado
 * (jogador longe), os dias perdidos são contados quando ele volta: a rega vale por uma noite,
 * e cada dia em que choveu ali vale por mais uma.
 */
public class DailyFarmingManager {

    private static final int CHECK_INTERVAL = 20; // confere uma vez por segundo
    private static final int MAX_DAYS = SeasonManager.DAYS_PER_SEASON * 4; // nunca conta mais de um ano

    // Último dia já contado neste chunk. Fica salvo junto com ele
    private static final AttachmentType<Long> LAST_DAY =
            AttachmentRegistry.createPersistent(RuralFestival.id("watered_day"), Codec.LONG);

    // Chunks carregados que têm terra arada
    private static final Set<LevelChunk> FARM_CHUNKS = new HashSet<>();
    // Os que acabaram de carregar: o jogador estava longe
    private static final Set<LevelChunk> JUST_LOADED = new HashSet<>();

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(DailyFarmingManager::onEndLevelTick);

        ServerChunkEvents.CHUNK_LOAD.register((world, chunk, generated) -> {
            if (chunk.hasAttached(LAST_DAY)) {
                FARM_CHUNKS.add(chunk);
                JUST_LOADED.add(chunk);
            }
        });
        ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
            FARM_CHUNKS.remove(chunk);
            JUST_LOADED.remove(chunk);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            FARM_CHUNKS.clear();
            JUST_LOADED.clear();
        });
    }

    /** Avisa que existe terra arada aqui, para o chunk entrar na conta diária. */
    public static void trackFarmland(ServerLevel world, BlockPos farmlandPos) {
        LevelChunk chunk = world.getChunkAt(farmlandPos);
        if (!chunk.hasAttached(LAST_DAY)) {
            chunk.setAttached(LAST_DAY, SeasonManager.getCurrentDay(world));
        }
        FARM_CHUNKS.add(chunk);
    }

    private static void onEndLevelTick(ServerLevel world) {
        if (FARM_CHUNKS.isEmpty() || world.getGameTime() % CHECK_INTERVAL != 0) {
            return;
        }
        // Com a regra desligada, a plantação segue o jeito normal do Minecraft
        if (!world.getGameRules().get(RuralFestival.RURAL_WATERING_ONLY)) {
            return;
        }

        long today = SeasonManager.getCurrentDay(world);

        for (LevelChunk chunk : List.copyOf(FARM_CHUNKS)) {
            if (chunk.getLevel() != world) {
                continue;
            }

            boolean wasAway = JUST_LOADED.remove(chunk);
            long lastDay = chunk.getAttachedOrElse(LAST_DAY, today);
            if (today == lastDay) {
                continue;
            }

            // Se o tempo voltou por comando, só recomeça a contar a partir de hoje
            boolean hasFarmland = today < lastDay || processNights(world, chunk, lastDay, today, wasAway);
            if (hasFarmland) {
                chunk.setAttached(LAST_DAY, today);
            } else {
                chunk.removeAttached(LAST_DAY);
                FARM_CHUNKS.remove(chunk);
            }
        }
    }

    /** Conta as noites entre lastDay e today. Devolve false se o chunk não tem mais terra arada. */
    private static boolean processNights(ServerLevel world, LevelChunk chunk, long lastDay, long today, boolean wasAway) {
        // Primeiro anota as terras e só depois altera os blocos
        List<BlockPos> farmland = new ArrayList<>();
        chunk.findBlocks(state -> state.getBlock() instanceof FarmlandBlock, (pos, state) -> farmland.add(pos.immutable()));
        if (farmland.isEmpty()) {
            return false;
        }

        int rainyNights = countRainyNights(world, farmland.getFirst(), lastDay, today, wasAway);
        int grown = 0;

        for (BlockPos pos : farmland) {
            boolean watered = world.getBlockState(pos).getValue(FarmlandBlock.MOISTURE) > 0;
            int nights = isUnderOpenSky(world, pos.above()) ? rainyNights : 0;
            // Se já choveu no primeiro dia, a rega desse mesmo dia não conta de novo
            if (watered && !(wasAway && nights > 0 && rainedOn(world, pos, lastDay))) {
                nights++;
            }
            if (nights == 0) {
                continue;
            }

            setMoisture(world, pos, 7); // as plantas do mod conferem se a terra está molhada
            for (int i = 0; i < nights && growCrop(world, pos.above()); i++) {
                grown++;
            }
            setMoisture(world, pos, 0);
        }

        if (grown > 0) {
            RuralFestival.LOGGER.info("Plantação: {} estágio(s) cresceram no chunk {}", grown, chunk.getPos());
        }
        return true;
    }

    private static int countRainyNights(ServerLevel world, BlockPos pos, long lastDay, long today, boolean wasAway) {
        // Com o jogador perto, a chuva do primeiro dia já molhou a terra de verdade
        long firstDay = Math.max(wasAway ? lastDay : lastDay + 1, today - MAX_DAYS);
        int nights = 0;
        for (long day = firstDay; day < today; day++) {
            if (rainedOn(world, pos, day)) {
                nights++;
            }
        }
        return nights;
    }

    private static boolean rainedOn(ServerLevel world, BlockPos pos, long day) {
        return ClimateMap.isActive(world)
                && ClimateMap.isWetDay(world, pos.getX(), pos.getZ(), day)
                && world.getBiome(pos).value().hasPrecipitation()
                && !SeasonClimateManager.isColdEnoughToSnow(world, pos, day); // neve não rega
    }

    private static boolean isUnderOpenSky(ServerLevel world, BlockPos pos) {
        return world.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY();
    }

    private static void setMoisture(ServerLevel world, BlockPos pos, int moisture) {
        world.setBlock(pos, world.getBlockState(pos).setValue(FarmlandBlock.MOISTURE, moisture), 2);
    }

    private static boolean growCrop(ServerLevel world, BlockPos cropPos) {
        BlockState state = world.getBlockState(cropPos);
        BlockState next;

        if (state.getBlock() instanceof DailyGrowableCrop crop) {
            // Plantas do mod decidem a própria regra (estação, dias por estágio etc.)
            if (!crop.canGrowToday(world, cropPos, state)) {
                return false;
            }
            next = crop.advanceGrowth(state);
        } else if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
            next = crop.getStateForAge(crop.getAge(state) + 1);
        } else {
            return false;
        }

        world.setBlock(cropPos, next, 2);
        return true;
    }
}
