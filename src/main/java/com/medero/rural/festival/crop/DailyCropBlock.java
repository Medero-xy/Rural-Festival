package com.medero.rural.festival.crop;

import com.medero.rural.festival.crop.CropDefinition;
import com.medero.rural.festival.crop.DailyGrowableCrop;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

public abstract class DailyCropBlock extends CropBlock implements DailyGrowableCrop {

    private final CropDefinition cropDefinition;

    public DailyCropBlock(Properties settings, CropDefinition cropDefinition) {
        super(settings);
        this.cropDefinition = cropDefinition;
        this.registerDefaultState(this.stateDefinition.any().setValue(AGE, 0));
    }

    @Override
    public CropDefinition getCropDefinition() {
        return cropDefinition;
    }

    @Override
    public boolean canGrowToday(ServerLevel world, BlockPos pos, BlockState state) {
        if (isMaxAge(state)) {
            return false;
        }

        BlockState soilState = world.getBlockState(pos.below());
        return soilState.hasProperty(net.minecraft.world.level.block.FarmlandBlock.MOISTURE)
                && soilState.getValue(net.minecraft.world.level.block.FarmlandBlock.MOISTURE) > 0;
    }

    @Override
    public BlockState advanceGrowth(BlockState state) {
        int currentAge = getAge(state);
        int maxAge = getMaxAge();

        if (currentAge >= maxAge) {
            return state;
        }

        return getStateForAge(currentAge + 1);
    }

    @Override
    public void randomTick(BlockState state, ServerLevel world, BlockPos pos, net.minecraft.util.RandomSource random) {
    }

    @Override
    public int getMaxAge() {
        return cropDefinition.getMaxAge();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(AGE);
    }
}