package com.medero.rural.festival.item;

import net.minecraft.block.BlockState;
import net.minecraft.block.CropBlock;
import net.minecraft.block.FarmlandBlock;
import net.minecraft.block.StemBlock;
import net.minecraft.block.AttachedStemBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import net.minecraft.entity.EquipmentSlot;

public class WateringCanItem extends Item {

    private final Item emptyWateringCanItem;

    public WateringCanItem(Settings settings, Item emptyWateringCanItem) {
        super(settings);
        this.emptyWateringCanItem = emptyWateringCanItem;
    }


    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos clickedPos = context.getBlockPos();
        BlockState clickedState = world.getBlockState(clickedPos);
        PlayerEntity player = context.getPlayer();

        BlockPos farmlandPos = clickedPos;
        BlockState farmlandState = clickedState;

        if (!(clickedState.getBlock() instanceof FarmlandBlock)) {
            if (clickedState.getBlock() instanceof CropBlock
                    || clickedState.getBlock() instanceof StemBlock
                    || clickedState.getBlock() instanceof AttachedStemBlock) {
                BlockPos belowPos = clickedPos.down();
                BlockState belowState = world.getBlockState(belowPos);

                if (belowState.getBlock() instanceof FarmlandBlock) {
                    farmlandPos = belowPos;
                    farmlandState = belowState;
                } else {
                    return ActionResult.PASS;
                }
            } else {
                return ActionResult.PASS;
            }
        }

        if (!farmlandState.contains(FarmlandBlock.MOISTURE)) {
            return ActionResult.PASS;
        }

        if (farmlandState.get(FarmlandBlock.MOISTURE) >= 7) {
            return ActionResult.PASS;
        }

        if (!world.isClient()) {
            world.setBlockState(farmlandPos, farmlandState.with(FarmlandBlock.MOISTURE, 7), 3);
            world.playSound(null, farmlandPos, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 1.0f, 1.0f);

            if (player != null && !player.isCreative()) {
                ItemStack stack = context.getStack();

                System.out.println("ITEM = " + stack.getItem());
                System.out.println("isDamageable = " + stack.isDamageable());
                System.out.println("damage = " + stack.getDamage());
                System.out.println("maxDamage = " + stack.getMaxDamage());

                stack.damage(1, (ServerWorld) world, null, item -> {
                    player.setStackInHand(context.getHand(), new ItemStack(this.emptyWateringCanItem));
                });
            }
        }

        return ActionResult.SUCCESS_SERVER;
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack itemStack = user.getStackInHand(hand);

        BlockHitResult hitResult = raycast(world, user, RaycastContext.FluidHandling.SOURCE_ONLY);

        if (hitResult.getType() == HitResult.Type.BLOCK) {
            BlockPos blockPos = hitResult.getBlockPos();
            FluidState fluidState = world.getFluidState(blockPos);

            if (fluidState.isIn(FluidTags.WATER)) {
                world.playSound(user, user.getX(), user.getY(), user.getZ(),
                        SoundEvents.ITEM_BUCKET_FILL, SoundCategory.PLAYERS, 1.0f, 1.0f);

                if (!world.isClient() && itemStack.isDamageable()) {
                    itemStack.setDamage(0);
                }

                return ActionResult.SUCCESS;
            }
        }

        return ActionResult.PASS;
    }
}