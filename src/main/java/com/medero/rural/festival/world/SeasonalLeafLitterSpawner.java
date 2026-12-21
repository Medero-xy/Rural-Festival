package com.medero.rural.festival.world;

import com.medero.rural.festival.RuralBlocks;
import com.medero.rural.festival.RuralFestival;
import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeafLitterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

public class SeasonalLeafLitterSpawner {
    private static final int TICK_INTERVAL = 5;
    private static final int ATTEMPTS_PER_PLAYER = 15;
    private static final int MIN_SUMMER_DAY = 23;

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(world -> {
            if (world.getGameTime() % TICK_INTERVAL != 0) {
                return;
            }

            if (!isLeafLitterSeason(world)) {
                return;
            }

            for (ServerPlayer player : world.players()) {
                runAttemptsAroundPlayer(world, player);
            }
        });
    }

    private static boolean isLeafLitterSeason(ServerLevel world) {
        Season season = SeasonManager.getCurrentSeason(world);
        int day = SeasonManager.getDayOfSeason(world);

        return season == Season.AUTUMN || (season == Season.SUMMER && day >= MIN_SUMMER_DAY);
    }

    private static void runAttemptsAroundPlayer(ServerLevel world, ServerPlayer player) {
        RandomSource random = world.getRandom();
        int simulationDistance = world.getServer().getPlayerList().getSimulationDistance();

        ChunkPos center = player.chunkPosition();

        for (int i = 0; i < ATTEMPTS_PER_PLAYER; i++) {
            int chunkX = center.x() + random.nextIntBetweenInclusive(-simulationDistance, simulationDistance);
            int chunkZ = center.z() + random.nextIntBetweenInclusive(-simulationDistance, simulationDistance);

            if (!world.hasChunk(chunkX, chunkZ)) {
                continue;
            }

            int x = (chunkX << 4) + random.nextInt(16);
            int z = (chunkZ << 4) + random.nextInt(16);
            int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);

            BlockPos litterPos = new BlockPos(x, y, z);
            BlockPos groundPos = litterPos.below();

            if (tryPlaceLeafLitter(world, litterPos, groundPos, random)) {
                break;
            }
        }
    }

    private static boolean tryPlaceLeafLitter(ServerLevel world, BlockPos litterPos, BlockPos groundPos, RandomSource random) {
        BlockState groundState = world.getBlockState(groundPos);
        BlockState targetState = world.getBlockState(litterPos);

        if (!targetState.isAir() && !targetState.is(RuralBlocks.NATURAL_LEAF_LITTER)) {
            return false;
        }

        if (!canSupportLeafLitter(groundState)) {
            return false;
        }

        if (!hasNearbyValidLeaves(world, litterPos)) {
            return false;
        }

        int amountToAdd = random.nextFloat() < 0.25f ? 2 : 1;

        if (targetState.is(RuralBlocks.NATURAL_LEAF_LITTER)) {
            int current = targetState.getValue(BlockStateProperties.SEGMENT_AMOUNT);
            if (current >= 4) {
                return false;
            }

            int newAmount = Math.min(4, current + amountToAdd);
            world.setBlock(litterPos, targetState.setValue(BlockStateProperties.SEGMENT_AMOUNT, newAmount), 3);
            return true;
        }

        Direction randomFacing = getRandomHorizontalDirection(random);

        world.setBlock(
                litterPos,
                RuralBlocks.NATURAL_LEAF_LITTER.defaultBlockState().setValue(BlockStateProperties.SEGMENT_AMOUNT, amountToAdd).setValue(LeafLitterBlock.FACING, randomFacing),
                3
        );
        return true;
    }

    private static boolean canSupportLeafLitter(BlockState groundState) {
        return groundState.is(BlockTags.DIRT)
                || groundState.is(Blocks.GRASS_BLOCK)
                || groundState.is(Blocks.MYCELIUM)
                || groundState.is(Blocks.PODZOL)
                || groundState.is(Blocks.COARSE_DIRT)
                || groundState.is(Blocks.ROOTED_DIRT)
                || groundState.is(Blocks.MOSS_BLOCK)
                || groundState.is(Blocks.PALE_MOSS_BLOCK);
    }

    private static boolean hasNearbyValidLeaves(ServerLevel world, BlockPos center) {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();

        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    mutable.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BlockState state = world.getBlockState(mutable);

                    if (!state.is(BlockTags.LEAVES)) {
                        continue;
                    }

                    if (state.is(Blocks.CHERRY_LEAVES)) {
                        continue;
                    }

                    return true;
                }
            }
        }

        return false;
    }
    private static Direction getRandomHorizontalDirection(RandomSource random) {
        Direction[] directions = Direction.Plane.HORIZONTAL.stream().toArray(Direction[]::new);
        return directions[random.nextInt(directions.length)];
    }
}