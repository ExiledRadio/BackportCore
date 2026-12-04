package com.exiledradio.backportcore.waterlog.builtin;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Buckets and kept water, as 1.13 and later: an empty bucket on a block holding water takes it (not from a block that
 * needs its water, as kelp: 26.3's {@code BucketPickup} is not theirs), a water bucket on a dry block that can hold
 * water gives it a source. In a world where water vaporizes, the bucket keeps vanilla's behavior.
 */
public final class WaterBuckets {

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void bucket(FillBucketEvent event) {
        if (!BuiltinWater.active() || event.getResult() != Event.Result.DEFAULT || event.isCanceled()) {
            return;
        }
        RayTraceResult hit = event.getTarget();
        World world = event.getWorld();
        ItemStack stack = event.getEmptyBucket();
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK || stack.isEmpty()) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        EntityPlayer player = event.getEntityPlayer();
        if (player != null && (!world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos, hit.sideHit, stack))) {
            return;
        }
        IBlockState state = world.getBlockState(pos);
        if (!Holders.holds(state.getBlock())) {
            return;
        }
        boolean kept = BuiltinWater.kept(world, pos);
        if (stack.getItem() == Items.BUCKET && kept && !Holders.required(state)) {
            if (!world.isRemote) {
                Backend.INSTANCE.setWater(world, pos, false, 11);
            }
            world.playSound(player, pos, SoundEvents.ITEM_BUCKET_FILL, SoundCategory.BLOCKS, 1.0F, 1.0F);
            event.setFilledBucket(new ItemStack(Items.WATER_BUCKET));
            event.setResult(Event.Result.ALLOW);
        } else if (stack.getItem() == Items.WATER_BUCKET && !kept && !world.provider.doesWaterVaporize()
                && Backend.INSTANCE.canHoldWater(state, world, pos)) {
            if (!world.isRemote) {
                Backend.INSTANCE.setWater(world, pos, true, 11);
            }
            world.playSound(player, pos, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 1.0F, 1.0F);
            event.setFilledBucket(new ItemStack(Items.BUCKET));
            event.setResult(Event.Result.ALLOW);
        }
    }

    /** The one backend instance buckets use. */
    static final class Backend {
        static final BuiltinWater INSTANCE = new BuiltinWater();
    }
}
