package com.medero.rural.festival.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;

public class CustomFarmlandBlock extends FarmlandBlock {

    public CustomFarmlandBlock(Properties settings) {
        super(Blocks.DIRT, settings);
    }

    // Sobrescrevemos o RandomTick (O batimento do coração da terra).
    // Na 1.21.1+, se não fizermos nada sobre chuva/água aqui, ela NUNCA vai umedecer sozinha!
    @Override
    public void randomTick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        int moisture = state.getValue(MOISTURE);

        // Se a terra estiver completamente seca E não tiver planta, vira terra normal.
        if (!hasCrop(world, pos) && moisture == 0) {
            world.setBlockAndUpdate(pos,
                    Block.pushEntitiesUp(state, Blocks.DIRT.defaultBlockState(), world, pos));
        }

        // Não chamamos o super.randomTick() para que a lógica vanilla de água não rode!
    }

    private boolean hasCrop(LevelReader world, BlockPos pos) {
        Block block = world.getBlockState(pos.above()).getBlock();
        // Em breve adicionaremos a nossa RuralCropBlock aqui
        return block instanceof net.minecraft.world.level.block.CropBlock || block instanceof net.minecraft.world.level.block.StemBlock || block instanceof net.minecraft.world.level.block.AttachedStemBlock;
    }
}