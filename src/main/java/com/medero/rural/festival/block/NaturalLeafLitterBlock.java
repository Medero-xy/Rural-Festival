package com.medero.rural.festival.block;

import com.medero.rural.festival.season.Season;
import com.medero.rural.festival.season.SeasonManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeafLitterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class NaturalLeafLitterBlock extends LeafLitterBlock {

    public NaturalLeafLitterBlock(Properties settings) {
        super(settings);
        // Dizemos ao jogo qual é o estado "padrão" quando o bloco nasce (1 camada
    }


    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    // Quando o bloco nasce no mundo, nós mandamos o jogo criar um alarme agendado pra ele
    @Override
    public void onPlace(BlockState state, net.minecraft.world.level.Level world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onPlace(state, world, pos, oldState, notify);
        // Agenda um tick forçado para daqui a um tempo (ex: de 1 a 2 minutos)
        world.scheduleTick(pos, this, world.getRandom().nextIntBetweenInclusive(600, 2400));
    }

    // Em vez de usar apenas randomTick, usamos o scheduledTick também para garantir a rapidez!
    @Override
    public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        super.tick(state, world, pos, random);
        Season currentSeason = SeasonManager.getCurrentSeason(world);

        if (currentSeason == Season.SPRING) {
            int camadasAtuais = state.getValue(BlockStateProperties.SEGMENT_AMOUNT);

            if (camadasAtuais > 1) {
                // Tira 1 camada e agenda o próximo sumiço rapidinho (5 a 10 segundos) pra ver o efeito
                world.setBlock(pos, state.setValue(BlockStateProperties.SEGMENT_AMOUNT, camadasAtuais - 1), 3);
                world.scheduleTick(pos, this, random.nextIntBetweenInclusive(100, 200));
            } else {
                world.removeBlock(pos, false);
            }
        } else {
            // Se não é primavera, dorme de novo até ser chamado pelo outono
            world.scheduleTick(pos, this, random.nextIntBetweenInclusive(12000, 24000));
        }
    }

    @Override
    public void randomTick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        super.randomTick(state, world, pos, random);

        Season currentSeason = SeasonManager.getCurrentSeason(world);

        if (currentSeason == Season.SPRING) {
            int camadasAtuais = state.getValue(BlockStateProperties.SEGMENT_AMOUNT);

            if (camadasAtuais > 1) {
                world.setBlock(pos, state.setValue(BlockStateProperties.SEGMENT_AMOUNT, camadasAtuais - 1), 2);
            } else {
                world.removeBlock(pos, false);
            }
        }
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        if (super.canBeReplaced(state, context)) {
            return true;
        }

        if (context.getItemInHand().is(Blocks.SNOW.asItem())) {
            return true;
        }

        return false;
    }

    @Override
    public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
        if (!world.isClientSide() && !player.isCreative()) {
            int amount = state.getValue(BlockStateProperties.SEGMENT_AMOUNT);
            popResource(world, pos, new ItemStack(Items.LEAF_LITTER, amount));
        }

        return super.playerWillDestroy(world, pos, state, player);
    }

}
