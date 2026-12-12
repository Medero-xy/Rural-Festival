package com.medero.rural.festival.block;

import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import net.minecraft.block.Block; // Adicionado para o StateManager
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeafLitterBlock;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager; // Adicionado
import net.minecraft.state.property.Properties; // Adicionado
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;

public class NaturalLeafLitterBlock extends LeafLitterBlock {

    public NaturalLeafLitterBlock(Settings settings) {
        super(settings);
        // Dizemos ao jogo qual é o estado "padrão" quando o bloco nasce (1 camada
    }


    @Override
    protected boolean hasRandomTicks(BlockState state) {
        return true;
    }

    // Quando o bloco nasce no mundo, nós mandamos o jogo criar um alarme agendado pra ele
    @Override
    public void onBlockAdded(BlockState state, net.minecraft.world.World world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);
        // Agenda um tick forçado para daqui a um tempo (ex: de 1 a 2 minutos)
        world.scheduleBlockTick(pos, this, world.random.nextBetween(600, 2400));
    }

    // Em vez de usar apenas randomTick, usamos o scheduledTick também para garantir a rapidez!
    @Override
    public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        super.scheduledTick(state, world, pos, random);
        Season currentSeason = SeasonManager.getCurrentSeason(world);

        if (currentSeason == Season.SPRING) {
            int camadasAtuais = state.get(Properties.SEGMENT_AMOUNT);

            if (camadasAtuais > 1) {
                // Tira 1 camada e agenda o próximo sumiço rapidinho (5 a 10 segundos) pra ver o efeito
                world.setBlockState(pos, state.with(Properties.SEGMENT_AMOUNT, camadasAtuais - 1), 3);
                world.scheduleBlockTick(pos, this, random.nextBetween(100, 200));
            } else {
                world.removeBlock(pos, false);
            }
        } else {
            // Se não é primavera, dorme de novo até ser chamado pelo outono
            world.scheduleBlockTick(pos, this, random.nextBetween(12000, 24000));
        }
    }

    @Override
    public void randomTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        super.randomTick(state, world, pos, random);

        Season currentSeason = SeasonManager.getCurrentSeason(world);

        if (currentSeason == Season.SPRING) {
            int camadasAtuais = state.get(Properties.SEGMENT_AMOUNT);

            if (camadasAtuais > 1) {
                world.setBlockState(pos, state.with(Properties.SEGMENT_AMOUNT, camadasAtuais - 1), 2);
            } else {
                world.removeBlock(pos, false);
            }
        }
    }

    @Override
    public boolean canReplace(BlockState state, ItemPlacementContext context) {
        if (super.canReplace(state, context)) {
            return true;
        }

        if (context.getStack().isOf(Blocks.SNOW.asItem())) {
            return true;
        }

        return false;
    }

    @Override
    public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        if (!world.isClient() && !player.isCreative()) {
            int amount = state.get(Properties.SEGMENT_AMOUNT);
            dropStack(world, pos, new ItemStack(Items.LEAF_LITTER, amount));
        }

        return super.onBreak(world, pos, state, player);
    }

}
