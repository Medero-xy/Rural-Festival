package com.medero.rural.festival.item;

import com.medero.rural.festival.RuralItems;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

public class EmptyWateringCanItem extends Item {

    public EmptyWateringCanItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack itemStack = user.getStackInHand(hand);

        BlockHitResult hitResult = raycast(world, user, RaycastContext.FluidHandling.SOURCE_ONLY);

        if (hitResult.getType() == HitResult.Type.MISS) {
            return ActionResult.PASS;
        }

        if (hitResult.getType() != HitResult.Type.BLOCK) {
            return ActionResult.PASS;
        }

        BlockPos blockPos = hitResult.getBlockPos();
        FluidState fluidState = world.getFluidState(blockPos);

        if (!fluidState.isIn(FluidTags.WATER) || !fluidState.isStill()) {
            return ActionResult.PASS;
        }

        world.playSound(user, user.getX(), user.getY(), user.getZ(),
                SoundEvents.ITEM_BUCKET_FILL, SoundCategory.PLAYERS, 1.0f, 1.0f);

        if (!world.isClient()) {
            ItemStack filledStack = new ItemStack(RuralItems.WATERING_CAN);

            if (user.isCreative()) {
                user.setStackInHand(hand, filledStack);
            } else {
                user.setStackInHand(hand, filledStack);
            }

            return ActionResult.SUCCESS_SERVER;
        }

        return ActionResult.SUCCESS;
    }
}