package com.medero.rural.festival.crop;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

public interface DailyGrowableCrop {

    CropDefinition getCropDefinition();

    boolean canGrowToday(ServerWorld world, BlockPos pos, BlockState state);

    BlockState advanceGrowth(BlockState state);
}