package com.medero.rural.festival.item;

import com.medero.rural.festival.world.DailyFarmingManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public class WateringCanItem extends Item {

    private final Item emptyWateringCanItem;

    public WateringCanItem(Properties settings, Item emptyWateringCanItem) {
        super(settings);
        this.emptyWateringCanItem = emptyWateringCanItem;
    }


    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level world = context.getLevel();
        BlockPos clickedPos = context.getClickedPos();
        BlockState clickedState = world.getBlockState(clickedPos);
        Player player = context.getPlayer();

        BlockPos farmlandPos = clickedPos;
        BlockState farmlandState = clickedState;

        if (!(clickedState.getBlock() instanceof FarmlandBlock)) {
            if (clickedState.getBlock() instanceof CropBlock
                    || clickedState.getBlock() instanceof StemBlock
                    || clickedState.getBlock() instanceof AttachedStemBlock) {
                BlockPos belowPos = clickedPos.below();
                BlockState belowState = world.getBlockState(belowPos);

                if (belowState.getBlock() instanceof FarmlandBlock) {
                    farmlandPos = belowPos;
                    farmlandState = belowState;
                } else {
                    return InteractionResult.PASS;
                }
            } else {
                return InteractionResult.PASS;
            }
        }

        if (!farmlandState.hasProperty(FarmlandBlock.MOISTURE)) {
            return InteractionResult.PASS;
        }

        if (farmlandState.getValue(FarmlandBlock.MOISTURE) >= 7) {
            return InteractionResult.PASS;
        }

        if (!world.isClientSide()) {
            world.setBlock(farmlandPos, farmlandState.setValue(FarmlandBlock.MOISTURE, 7), 3);
            DailyFarmingManager.trackFarmland((ServerLevel) world, farmlandPos);
            world.playSound(null, farmlandPos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1.0f, 1.0f);

            if (player != null && !player.isCreative()) {
                ItemStack stack = context.getItemInHand();

                System.out.println("ITEM = " + stack.getItem());
                System.out.println("isDamageable = " + stack.isDamageableItem());
                System.out.println("damage = " + stack.getDamageValue());
                System.out.println("maxDamage = " + stack.getMaxDamage());

                stack.hurtAndBreak(1, (ServerLevel) world, null, item -> {
                    player.setItemInHand(context.getHand(), new ItemStack(this.emptyWateringCanItem));
                });
            }
        }

        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public InteractionResult use(Level world, Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);

        BlockHitResult hitResult = getPlayerPOVHitResult(world, user, ClipContext.Fluid.SOURCE_ONLY);

        if (hitResult.getType() == HitResult.Type.BLOCK) {
            BlockPos blockPos = hitResult.getBlockPos();
            FluidState fluidState = world.getFluidState(blockPos);

            if (fluidState.is(FluidTags.WATER)) {
                world.playSound(user, user.getX(), user.getY(), user.getZ(),
                        SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 1.0f, 1.0f);

                if (!world.isClientSide() && itemStack.isDamageableItem()) {
                    itemStack.setDamageValue(0);
                }

                return InteractionResult.SUCCESS;
            }
        }

        return InteractionResult.PASS;
    }
}