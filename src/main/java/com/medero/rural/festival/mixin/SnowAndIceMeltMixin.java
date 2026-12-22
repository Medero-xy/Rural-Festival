package com.medero.rural.festival.mixin;

import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({SnowLayerBlock.class, IceBlock.class})
public abstract class SnowAndIceMeltMixin {

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void forceSeasonalMelt(BlockState state, ServerLevel world, BlockPos pos, RandomSource random, CallbackInfo ci) {
        // Descongela na primavera, no verão e no fim do inverno, mas só onde está quente:
        // picos gelados, geleiras e o alto das montanhas continuam congelados
        if (SeasonClimateManager.shouldThaw(world, pos)) {
            // Damos 50% de chance de derreter instantaneamente quando o bloco receber um tick.
            // Isso faz o descongelamento ser muito mais perceptível e rápido!
            if (random.nextInt(2) == 0) {
                if (state.getBlock() instanceof SnowLayerBlock) {
                    world.removeBlock(pos, false); // Apaga a neve
                } else if (state.getBlock() instanceof IceBlock) {
                    world.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState()); // Vira água
                }
                ci.cancel(); // Cancela o tick vanilla original
            }
        }
    }
}