package com.medero.rural.festival.block;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.FarmlandBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.WorldView;

public class CustomFarmlandBlock extends FarmlandBlock {

    public CustomFarmlandBlock(Settings settings) {
        super(settings);
    }

    // Sobrescrevemos o RandomTick (O batimento do coração da terra).
    // Na 1.21.1+, se não fizermos nada sobre chuva/água aqui, ela NUNCA vai umedecer sozinha!
    @Override
    public void randomTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        int moisture = state.get(MOISTURE);

        // Se a terra estiver completamente seca E não tiver planta, vira terra normal.
        if (!hasCrop(world, pos) && moisture == 0) {
            setToDirt(null, state, world, pos);
        }

        // Não chamamos o super.randomTick() para que a lógica vanilla de água não rode!
    }

    private boolean hasCrop(WorldView world, BlockPos pos) {
        Block block = world.getBlockState(pos.up()).getBlock();
        // Em breve adicionaremos a nossa RuralCropBlock aqui
        return block instanceof net.minecraft.block.CropBlock || block instanceof net.minecraft.block.StemBlock || block instanceof net.minecraft.block.AttachedStemBlock;
    }
}