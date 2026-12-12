package com.medero.rural.festival.crop;

import com.medero.rural.festival.crop.CropDefinition;
import com.medero.rural.festival.crop.DailyGrowableCrop;
import net.minecraft.block.BlockState;
import net.minecraft.block.CropBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.util.math.BlockPos;

public abstract class DailyCropBlock extends CropBlock implements DailyGrowableCrop {

    private final CropDefinition cropDefinition;

    public DailyCropBlock(Settings settings, CropDefinition cropDefinition) {
        super(settings);
        this.cropDefinition = cropDefinition;
        this.setDefaultState(this.stateManager.getDefaultState().with(AGE, 0));
    }

    @Override
    public CropDefinition getCropDefinition() {
        return cropDefinition;
    }

    @Override
    public boolean canGrowToday(ServerWorld world, BlockPos pos, BlockState state) {
        if (isMature(state)) {
            return false;
        }

        BlockState soilState = world.getBlockState(pos.down());
        return soilState.contains(net.minecraft.block.FarmlandBlock.MOISTURE)
                && soilState.get(net.minecraft.block.FarmlandBlock.MOISTURE) > 0;
    }

    @Override
    public BlockState advanceGrowth(BlockState state) {
        int currentAge = getAge(state);
        int maxAge = getMaxAge();

        if (currentAge >= maxAge) {
            return state;
        }

        return withAge(currentAge + 1);
    }

    @Override
    public void randomTick(BlockState state, ServerWorld world, BlockPos pos, net.minecraft.util.math.random.Random random) {
    }

    @Override
    public int getMaxAge() {
        return cropDefinition.getMaxAge();
    }

    @Override
    protected void appendProperties(StateManager.Builder<net.minecraft.block.Block, BlockState> builder) {
        builder.add(AGE);
    }
}