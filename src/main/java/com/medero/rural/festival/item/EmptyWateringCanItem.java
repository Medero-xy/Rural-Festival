package com.medero.rural.festival.item;

import com.medero.rural.festival.RuralItems;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public class EmptyWateringCanItem extends Item {

    public EmptyWateringCanItem(Properties settings) {
        super(settings);
    }

    @Override
    public InteractionResult use(Level world, Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);

        BlockHitResult hitResult = getPlayerPOVHitResult(world, user, ClipContext.Fluid.SOURCE_ONLY);

        if (hitResult.getType() == HitResult.Type.MISS) {
            return InteractionResult.PASS;
        }

        if (hitResult.getType() != HitResult.Type.BLOCK) {
            return InteractionResult.PASS;
        }

        BlockPos blockPos = hitResult.getBlockPos();
        FluidState fluidState = world.getFluidState(blockPos);

        if (!fluidState.is(FluidTags.WATER) || !fluidState.isSource()) {
            return InteractionResult.PASS;
        }

        world.playSound(user, user.getX(), user.getY(), user.getZ(),
                SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 1.0f, 1.0f);

        if (!world.isClientSide()) {
            ItemStack filledStack = new ItemStack(RuralItems.WATERING_CAN);

            if (user.isCreative()) {
                user.setItemInHand(hand, filledStack);
            } else {
                user.setItemInHand(hand, filledStack);
            }

            return InteractionResult.SUCCESS_SERVER;
        }

        return InteractionResult.SUCCESS;
    }
}