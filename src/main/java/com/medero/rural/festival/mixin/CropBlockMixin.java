package com.medero.rural.festival.mixin;

import com.medero.rural.festival.RuralFestival;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CropBlock.class)
public abstract class CropBlockMixin {

    // Com a regra ligada, a planta só cresce na virada do dia (DailyFarmingManager)
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void ruralfestival$disableRandomGrowth(BlockState state, ServerLevel world, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (world.getGameRules().get(RuralFestival.RURAL_WATERING_ONLY)) {
            ci.cancel();
        }
    }
}
