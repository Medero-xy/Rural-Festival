package com.medero.rural.festival.mixin;

import com.medero.rural.festival.world.SeasonClimateManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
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
    @Inject(method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void injectCustomIceLogic(LevelReader world, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {

        // Se não for World, deixa o Vanilla agir
        if (!(world instanceof Level realWorld)) return;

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
        if (realWorld.isOutsideBuildHeight(pos.getY()) || realWorld.getBrightness(LightLayer.BLOCK, pos) >= 10) {
            cir.setReturnValue(false);
            return;
        }

        // 3. REGRA DAS MARGENS
        boolean isNearShoreOrIce = false;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockState neighborState = realWorld.getBlockState(pos.relative(dir));
            if (neighborState.is(Blocks.ICE) || (!neighborState.is(Blocks.WATER) && !neighborState.isAir() && !neighborState.is(Blocks.KELP_PLANT) && !neighborState.is(Blocks.SEAGRASS) && !neighborState.is(Blocks.TALL_SEAGRASS))) {
                isNearShoreOrIce = true;
                break;
            }
        }

        if (!isNearShoreOrIce) {
            cir.setReturnValue(false);
            return;
        }

        // Se for uma FONTE de água e chegou até aqui, CONGELA!
        // Água correndo não congela (como no Minecraft): quando a fonte vira gelo, ela para de correr
        BlockState blockState = realWorld.getBlockState(pos);
        FluidState fluidState = realWorld.getFluidState(pos);
        cir.setReturnValue(blockState.is(Blocks.WATER) && fluidState.is(FluidTags.WATER) && fluidState.isSource());
    }


    // ------------------ LÓGICA DA NEVE ------------------
    @Inject(method = "shouldSnow", at = @At("HEAD"), cancellable = true)
    private void injectSeasonSnow(LevelReader worldView, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (worldView instanceof Level world) {
            // Se está frio o suficiente para nevar...
            if (SeasonClimateManager.isColdEnoughToSnow(world, pos)) {

                // Regras Vanilla de altura e luz
                if (!world.isOutsideBuildHeight(pos.getY()) && world.getBrightness(LightLayer.BLOCK, pos) < 10) {

                    BlockState blockState = world.getBlockState(pos);

                    boolean isAir = blockState.isAir();
                    // O leaf litter deixa de existir e vira neve
                    boolean isLeafLitter = blockState.getBlock().getDescriptionId().contains("leaf_litter");

                    // Se for ar ou leaf litter, e a neve puder ser colocada em cima do bloco de baixo
                    if ((isAir || isLeafLitter) && Blocks.SNOW.defaultBlockState().canSurvive(world, pos)) {
                        cir.setReturnValue(true);
                        return;
                    }
                }
            }
            cir.setReturnValue(false);
        }
    }
}