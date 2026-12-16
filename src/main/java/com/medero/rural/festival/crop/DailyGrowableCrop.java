package com.medero.rural.festival.crop;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

public interface DailyGrowableCrop {

    CropDefinition getCropDefinition();

    boolean canGrowToday(ServerLevel world, BlockPos pos, BlockState state);

    BlockState advanceGrowth(BlockState state);
}