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
 * Buckets and kept water, as 1.13 and later: an empty bucket on a block holding water takes it (a block that needs its
 * water goes with it, as with Fluidlogged API; kelp's and seagrass's mod cancels that), a water bucket on a dry block
 * that can hold water gives it a source (each fires a cancellable WaterloggingEvent first), and on one already holding water empties and changes nothing. In a world where water vaporizes, the bucket keeps vanilla's behavior.
 */
public final class WaterBuckets {

    @SubscribeEvent(priority = EventPriority.LOW)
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
        IBlockState state = world.getBlockState(pos);
        if (stack.getItem() == Items.WATER_BUCKET && !Holders.holds(state.getBlock()) && !state.getBlock().isReplaceable(world, pos)) {
            // Where vanilla's water bucket would put its water: the space in front of the face it hit.
            pos = pos.offset(hit.sideHit);
            state = world.getBlockState(pos);
        }
        EntityPlayer player = event.getEntityPlayer();
        if (player != null && (!world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos, hit.sideHit, stack))) {
            return;
        }
        if (!Holders.holds(state.getBlock())) {
            return;
        }
        boolean kept = BuiltinWater.kept(world, pos);
        if (stack.getItem() == Items.BUCKET && kept) {
            if (!com.exiledradio.backportcore.waterlog.WaterloggingEvent.drain(world, pos, state, com.exiledradio.backportcore.waterlog.WaterloggingEvent.Cause.BUCKET, player)) {
                event.setCanceled(true);
                return;
            }
            // As with Fluidlogged API: a block that needs its water goes with it (a bubble column leaves air). A mod
            // that keeps its block (kelp, seagrass) cancels the event first.
            if (!world.isRemote) {
                Backend.INSTANCE.setWater(world, pos, false, 11);
            }
            world.playSound(player, pos, SoundEvents.ITEM_BUCKET_FILL, SoundCategory.BLOCKS, 1.0F, 1.0F);
            event.setFilledBucket(new ItemStack(Items.WATER_BUCKET));
            event.setResult(Event.Result.ALLOW);
        } else if (stack.getItem() == Items.WATER_BUCKET && kept) {
            // 26.3: a water bucket on a block already holding water empties and changes nothing.
            world.playSound(player, pos, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 1.0F, 1.0F);
            event.setFilledBucket(new ItemStack(Items.BUCKET));
            event.setResult(Event.Result.ALLOW);
        } else if (stack.getItem() == Items.WATER_BUCKET && !world.provider.doesWaterVaporize()
                && Backend.INSTANCE.canHoldWater(state, world, pos)) {
            if (!com.exiledradio.backportcore.waterlog.WaterloggingEvent.fill(world, pos, state, com.exiledradio.backportcore.waterlog.WaterloggingEvent.Cause.BUCKET, player)) {
                event.setCanceled(true);
                return;
            }
            if (!world.isRemote) {
                Backend.INSTANCE.setWater(world, pos, true, 11);
            }
            world.playSound(player, pos, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 1.0F, 1.0F);
            event.setFilledBucket(new ItemStack(Items.BUCKET));
            event.setResult(Event.Result.ALLOW);
        }
    }

    /**
     * Dispensers, as 26.3's bucket dispense behaviors: an empty bucket takes the water of the block in front (not a
     * block needing it), a water bucket gives a dry block that can hold water a source. Anything else goes to the
     * behavior that was registered before (vanilla's, or another mod's).
     */
    static void registerDispense() {
        final net.minecraft.dispenser.IBehaviorDispenseItem empty =
                net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.BUCKET);
        final net.minecraft.dispenser.IBehaviorDispenseItem full =
                net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.WATER_BUCKET);
        net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.putObject(Items.BUCKET, new Dispense(empty, false));
        net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.putObject(Items.WATER_BUCKET, new Dispense(full, true));
    }

    static final class Dispense implements net.minecraft.dispenser.IBehaviorDispenseItem {
        private final net.minecraft.dispenser.IBehaviorDispenseItem before;
        private final boolean water;

        Dispense(net.minecraft.dispenser.IBehaviorDispenseItem before, boolean water) {
            this.before = before;
            this.water = water;
        }

        @Override
        public ItemStack dispense(net.minecraft.dispenser.IBlockSource source, ItemStack stack) {
            World world = source.getWorld();
            BlockPos pos = source.getBlockPos().offset(source.getBlockState().getValue(net.minecraft.block.BlockDispenser.FACING));
            IBlockState state = world.getBlockState(pos);
            if (BuiltinWater.active() && Holders.holds(state.getBlock())) {
                boolean kept = BuiltinWater.kept(world, pos);
                if (!this.water && kept) {
                    if (!com.exiledradio.backportcore.waterlog.WaterloggingEvent.drain(world, pos, state, com.exiledradio.backportcore.waterlog.WaterloggingEvent.Cause.DISPENSER, null)) {
                        return stack;
                    }
                    Backend.INSTANCE.setWater(world, pos, false, 11);
                    effects(source);
                    stack.shrink(1);
                    if (stack.isEmpty()) {
                        return new ItemStack(Items.WATER_BUCKET);
                    }
                    if (((net.minecraft.tileentity.TileEntityDispenser) source.getBlockTileEntity())
                            .addItemStack(new ItemStack(Items.WATER_BUCKET)) < 0) {
                        new net.minecraft.dispenser.BehaviorDefaultDispenseItem().dispense(source, new ItemStack(Items.WATER_BUCKET));
                    }
                    return stack;
                }
                if (this.water && !kept && !world.provider.doesWaterVaporize() && Backend.INSTANCE.canHoldWater(state, world, pos)) {
                    if (!com.exiledradio.backportcore.waterlog.WaterloggingEvent.fill(world, pos, state, com.exiledradio.backportcore.waterlog.WaterloggingEvent.Cause.DISPENSER, null)) {
                        return stack;
                    }
                    Backend.INSTANCE.setWater(world, pos, true, 11);
                    effects(source);
                    return new ItemStack(Items.BUCKET);
                }
            }
            return this.before.dispense(source, stack);
        }

        /** The dispenser's click and smoke, as vanilla's bucket behaviors make them. */
        private static void effects(net.minecraft.dispenser.IBlockSource source) {
            source.getWorld().playEvent(1000, source.getBlockPos(), 0);
            source.getWorld().playEvent(2000, source.getBlockPos(),
                    source.getBlockState().getValue(net.minecraft.block.BlockDispenser.FACING).getIndex());
        }
    }

    /** The one backend instance buckets use. */
    static final class Backend {
        static final BuiltinWater INSTANCE = new BuiltinWater();
    }
}
