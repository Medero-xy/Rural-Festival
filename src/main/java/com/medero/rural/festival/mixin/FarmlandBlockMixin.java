package com.medero.rural.festival.mixin;

import com.medero.rural.festival.RuralFestival;
import com.medero.rural.festival.world.DailyFarmingManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FarmlandBlock.class)
public class FarmlandBlockMixin {

    @Inject(method = "isNearWater", at = @At("HEAD"), cancellable = true)
    private static void ruralfestival$disableNearbyWaterWhenRuleIsActive(
            LevelReader world,
            BlockPos pos,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (world instanceof ServerLevel serverWorld
                && serverWorld.getGameRules().get(RuralFestival.RURAL_WATERING_ONLY)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void ruralfestival$disableVanillaFarmlandDrying(
            BlockState state,
            ServerLevel world,
            BlockPos pos,
            net.minecraft.util.RandomSource random,
            CallbackInfo ci
    ) {
        if (!world.getGameRules().get(RuralFestival.RURAL_WATERING_ONLY)) {
            return;
        }

        if (world.isRainingAt(pos.above())) {
            if (state.hasProperty(FarmlandBlock.MOISTURE) && state.getValue(FarmlandBlock.MOISTURE) < 7) {
                world.setBlock(pos, state.setValue(FarmlandBlock.MOISTURE, 7), 2);
            }
        }

        // Toda terra arada entra na conta da virada do dia
        DailyFarmingManager.trackFarmland(world, pos);

        ci.cancel();
        }
    }
