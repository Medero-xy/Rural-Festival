package com.medero.rural.festival.mixin;

import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biome.class)
public abstract class BiomeWeatherMixin {

    @Shadow
    public abstract boolean hasPrecipitation();

    // ------------------ LÓGICA DO GELO ------------------
    @Inject(method = "canSetIce(Lnet/minecraft/world/WorldView;Lnet/minecraft/util/math/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void injectCustomIceLogic(WorldView world, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {

        // Se não for World, deixa o Vanilla agir
        if (!(world instanceof World realWorld)) return;

        // Se não for frio o suficiente, não permite congelar (isso substitui a sua injeção antiga de gelo)
        if (SeasonClimateManager.getEffectiveTemperature(realWorld, pos) > 0.15f) {
            cir.setReturnValue(false);
            return;
        }

        // 1. DIMINUI A VELOCIDADE DO GELO (3 vezes mais lento)
        if (java.util.concurrent.ThreadLocalRandom.current().nextInt(3) != 0) {
            cir.setReturnValue(false);
            return;
        }

        // 2. CHECA LUZ E ALTURA (Regras do Vanilla)
        if (realWorld.isOutOfHeightLimit(pos.getY()) || realWorld.getLightLevel(LightType.BLOCK, pos) >= 10) {
            cir.setReturnValue(false);
            return;
        }

        // 3. REGRA DAS MARGENS
        boolean isNearShoreOrIce = false;
        for (Direction dir : Direction.Type.HORIZONTAL) {
            BlockState neighborState = realWorld.getBlockState(pos.offset(dir));
            if (neighborState.isOf(Blocks.ICE) || (!neighborState.isOf(Blocks.WATER) && !neighborState.isAir() && !neighborState.isOf(Blocks.KELP_PLANT) && !neighborState.isOf(Blocks.SEAGRASS) && !neighborState.isOf(Blocks.TALL_SEAGRASS))) {
                isNearShoreOrIce = true;
                break;
            }
        }

        if (!isNearShoreOrIce) {
            cir.setReturnValue(false);
            return;
        }

        // Se for Água e chegou até aqui, CONGELA!
        BlockState blockState = realWorld.getBlockState(pos);
        if (blockState.isOf(Blocks.WATER)) {
            cir.setReturnValue(true);
        } else {
            cir.setReturnValue(false);
        }
    }


    // ------------------ LÓGICA DA NEVE ------------------
    @Inject(method = "canSetSnow", at = @At("HEAD"), cancellable = true)
    private void injectSeasonSnow(WorldView worldView, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (worldView instanceof World world) {
            // Se está frio o suficiente para nevar...
            if (SeasonClimateManager.getEffectiveTemperature(world, pos) <= 0.15f) {

                // Regras Vanilla de altura e luz
                if (!world.isOutOfHeightLimit(pos.getY()) && world.getLightLevel(LightType.BLOCK, pos) < 10) {

                    BlockState blockState = world.getBlockState(pos);

                    boolean isAir = blockState.isAir();
                    // O leaf litter deixa de existir e vira neve
                    boolean isLeafLitter = blockState.getBlock().getTranslationKey().contains("leaf_litter");

                    // Se for ar ou leaf litter, e a neve puder ser colocada em cima do bloco de baixo
                    if ((isAir || isLeafLitter) && Blocks.SNOW.getDefaultState().canPlaceAt(world, pos)) {
                        cir.setReturnValue(true);
                        return;
                    }
                }
            }
            cir.setReturnValue(false);
        }
    }
}