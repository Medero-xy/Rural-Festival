package com.medero.rural.festival.world;

import com.medero.rural.festival.RuralBlocks;
import com.medero.rural.festival.RuralFestival;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeafLitterBlock;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.util.math.Direction;

public class SeasonalLeafLitterSpawner {
    private static final int TICK_INTERVAL = 5;
    private static final int ATTEMPTS_PER_PLAYER = 15;
    private static final int MIN_SUMMER_DAY = 23;

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getTime() % TICK_INTERVAL != 0) {
                return;
            }

            if (!isLeafLitterSeason(world)) {
                return;
            }

            for (ServerPlayerEntity player : world.getPlayers()) {
                runAttemptsAroundPlayer(world, player);
            }
        });
    }

    private static boolean isLeafLitterSeason(ServerWorld world) {
        Season season = SeasonManager.getCurrentSeason(world);
        int day = SeasonManager.getDayOfSeason(world);

        return season == Season.AUTUMN || (season == Season.SUMMER && day >= MIN_SUMMER_DAY);
    }

    private static void runAttemptsAroundPlayer(ServerWorld world, ServerPlayerEntity player) {
        Random random = world.getRandom();
        int simulationDistance = world.getServer().getPlayerManager().getSimulationDistance();

        ChunkPos center = player.getChunkPos();

        for (int i = 0; i < ATTEMPTS_PER_PLAYER; i++) {
            int chunkX = center.x + random.nextBetween(-simulationDistance, simulationDistance);
            int chunkZ = center.z + random.nextBetween(-simulationDistance, simulationDistance);

            if (!world.isChunkLoaded(chunkX, chunkZ)) {
                continue;
            }

            int x = (chunkX << 4) + random.nextInt(16);
            int z = (chunkZ << 4) + random.nextInt(16);
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);

            BlockPos litterPos = new BlockPos(x, y, z);
            BlockPos groundPos = litterPos.down();

            if (tryPlaceLeafLitter(world, litterPos, groundPos, random)) {
                break;
            }
        }
    }

    private static boolean tryPlaceLeafLitter(ServerWorld world, BlockPos litterPos, BlockPos groundPos, Random random) {
        BlockState groundState = world.getBlockState(groundPos);
        BlockState targetState = world.getBlockState(litterPos);

        if (!targetState.isAir() && !targetState.isOf(RuralBlocks.NATURAL_LEAF_LITTER)) {
            return false;
        }

        if (!canSupportLeafLitter(groundState)) {
            return false;
        }

        if (!hasNearbyValidLeaves(world, litterPos)) {
            return false;
        }

        int amountToAdd = random.nextFloat() < 0.25f ? 2 : 1;

        if (targetState.isOf(RuralBlocks.NATURAL_LEAF_LITTER)) {
            int current = targetState.get(Properties.SEGMENT_AMOUNT);
            if (current >= 4) {
                return false;
            }

            int newAmount = Math.min(4, current + amountToAdd);
            world.setBlockState(litterPos, targetState.with(Properties.SEGMENT_AMOUNT, newAmount), 3);
            return true;
        }

        Direction randomFacing = getRandomHorizontalDirection(random);

        world.setBlockState(
                litterPos,
                RuralBlocks.NATURAL_LEAF_LITTER.getDefaultState().with(Properties.SEGMENT_AMOUNT, amountToAdd).with(LeafLitterBlock.HORIZONTAL_FACING, randomFacing),
                3
        );
        return true;
    }

    private static boolean canSupportLeafLitter(BlockState groundState) {
        return groundState.isIn(BlockTags.DIRT)
                || groundState.isOf(Blocks.GRASS_BLOCK)
                || groundState.isOf(Blocks.MYCELIUM)
                || groundState.isOf(Blocks.PODZOL)
                || groundState.isOf(Blocks.COARSE_DIRT)
                || groundState.isOf(Blocks.ROOTED_DIRT)
                || groundState.isOf(Blocks.MOSS_BLOCK)
                || groundState.isOf(Blocks.PALE_MOSS_BLOCK);
    }

    private static boolean hasNearbyValidLeaves(ServerWorld world, BlockPos center) {
        BlockPos.Mutable mutable = new BlockPos.Mutable();

        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    mutable.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BlockState state = world.getBlockState(mutable);

                    if (!state.isIn(BlockTags.LEAVES)) {
                        continue;
                    }

                    if (state.isOf(Blocks.CHERRY_LEAVES)) {
                        continue;
                    }

                    return true;
                }
            }
        }

        return false;
    }
    private static Direction getRandomHorizontalDirection(Random random) {
        Direction[] directions = Direction.Type.HORIZONTAL.stream().toArray(Direction[]::new);
        return directions[random.nextInt(directions.length)];
    }
}