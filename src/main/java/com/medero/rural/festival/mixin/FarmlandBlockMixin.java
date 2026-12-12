package com.medero.rural.festival.mixin;

import com.medero.rural.festival.RuralFestival;
import net.minecraft.block.BlockState;
import net.minecraft.block.FarmlandBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.WorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FarmlandBlock.class)
public class FarmlandBlockMixin {

    @Inject(method = "isWaterNearby", at = @At("HEAD"), cancellable = true)
    private static void ruralfestival$disableNearbyWaterWhenRuleIsActive(
            WorldView world,
            BlockPos pos,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (world instanceof ServerWorld serverWorld
                && serverWorld.getGameRules().getBoolean(RuralFestival.RURAL_WATERING_ONLY)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void ruralfestival$disableVanillaFarmlandDrying(
            BlockState state,
            ServerWorld world,
            BlockPos pos,
            net.minecraft.util.math.random.Random random,
            CallbackInfo ci
    ) {
        if (!world.getGameRules().getBoolean(RuralFestival.RURAL_WATERING_ONLY)) {
            return;
        }

        if (world.hasRain(pos.up())) {
            if (state.contains(FarmlandBlock.MOISTURE) && state.get(FarmlandBlock.MOISTURE) < 7) {
                world.setBlockState(pos, state.with(FarmlandBlock.MOISTURE, 7), 2);
            }
        }

        ci.cancel();
        }
    }
