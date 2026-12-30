package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.waterlog.WaterloggingEvent;

import net.minecraft.block.BlockDispenser;
import net.minecraft.block.state.IBlockState;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.util.EnumFacing;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;

/**
 * Buckets and kept liquids. For water, as 1.13 and later: an empty bucket on a block holding water takes it (not from a block that
 * needs its water, kelp or seagrass; a bubble column goes with its water), a water bucket on a dry block
 * that can hold water gives it a source (each fires a cancellable WaterloggingEvent first), and on one already holding
 * water empties and changes nothing. In a world where water vaporizes, the bucket keeps vanilla's behavior. A
 * bucket of any other liquid the settings let blocks keep works the same way, and an empty one takes any source.
 */
public final class WaterBuckets {

    @SubscribeEvent(priority = EventPriority.LOW)
    public void bucket(FillBucketEvent event) {
        if (!BuiltinWater.active(event.getWorld()) || event.getResult() != Event.Result.DEFAULT || event.isCanceled()) {
            return;
        }
        RayTraceResult hit = event.getTarget();
        World world = event.getWorld();
        ItemStack stack = event.getEmptyBucket();
        if (stack.isEmpty()) {
            return;
        }
        EntityPlayer player = event.getEntityPlayer();
        IBlockState poured = LiquidContainers.pouredBy(stack);
        if (stack.getItem() != Items.BUCKET && (poured == null || LiquidStates.vaporizes(world, poured))
                || !LiquidSettings.bucketReaches(world, player)) {
            return;
        }
        BlockPos keptOnRay = poured == null ? keptOnRay(world, event.getEntityPlayer(), hit) : null;
        if (keptOnRay != null) {
            // The water in a block's open part (above a closed trapdoor): 1.12.2's ray passes through to the block
            // behind, where 26.3's bucket stops at the water itself.
            EnumFacing side = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK ? hit.sideHit : EnumFacing.UP;
            hit = new RayTraceResult(new Vec3d(keptOnRay), side, keptOnRay);
        }
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        IBlockState state = world.getBlockState(pos);
        if (poured != null && !Holders.holds(state.getBlock()) && !state.getBlock().isReplaceable(world, pos)) {
            // Where vanilla's bucket would put its liquid: the space in front of the face it hit.
            pos = pos.offset(hit.sideHit);
            state = world.getBlockState(pos);
        }
        if (player != null && (!world.isBlockModifiable(player, pos) || !player.canPlayerEdit(pos, hit.sideHit, stack))) {
            return;
        }
        if (!Holders.holds(state.getBlock())) {
            return;
        }
        IBlockState kept = BuiltinWater.liquid(world, pos);
        if (poured == null) {
            ItemStack filled = kept == null || !LiquidStates.isSource(kept) ? ItemStack.EMPTY : LiquidContainers.bucketOf(kept);
            if (filled.isEmpty()) {
                return;
            }
            if (!bucketable(state)) {
                // 26.3: kelp and seagrass are no bucket pickup, so the bucket takes nothing.
                event.setCanceled(true);
                return;
            }
            if (!WaterloggingEvent.drain(world, pos, state, WaterloggingEvent.Cause.BUCKET, player, kept)) {
                event.setCanceled(true);
                return;
            }
            // A bubble column goes with its water and leaves air, as 26.3's bucket pickup.
            if (!world.isRemote) {
                Backend.INSTANCE.setLiquid(world, pos, null, 11);
            }
            LiquidContainers.playSound(world, player, pos, kept, true);
            event.setFilledBucket(filled);
            event.setResult(Event.Result.ALLOW);
        } else if (kept == poured) {
            // 26.3: a water bucket on a block already holding water empties and changes nothing.
            LiquidContainers.playSound(world, player, pos, poured, false);
            event.setFilledBucket(new ItemStack(Items.BUCKET));
            event.setResult(Event.Result.ALLOW);
        } else if ((kept == null || LiquidStates.isSameLiquid(poured.getBlock(), kept)) && Backend.INSTANCE.canHoldLiquid(state, poured, world, pos)
                && !(Holders.required(state) && !LiquidStates.isWater(poured))) {
            if (!WaterloggingEvent.fill(world, pos, state, WaterloggingEvent.Cause.BUCKET, player, poured)) {
                event.setCanceled(true);
                return;
            }
            if (!world.isRemote) {
                Backend.INSTANCE.setLiquid(world, pos, poured, 11);
            }
            LiquidContainers.playSound(world, player, pos, poured, false);
            event.setFilledBucket(new ItemStack(Items.BUCKET));
            event.setResult(Event.Result.ALLOW);
        }
    }

    /**
     * The first block along the empty bucket's ray (as {@code Item.rayTrace} aims it) that keeps a source, before
     * whatever vanilla's ray hit; null if none. A block keeping one counts as full of it, as 26.3's fluid shapes do.
     */
    @Nullable
    static BlockPos keptOnRay(World world, @Nullable EntityPlayer player, @Nullable RayTraceResult hit) {
        if (player == null) {
            return null;
        }
        Vec3d eyes = new Vec3d(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        float yawCos = MathHelper.cos(-player.rotationYaw * 0.017453292F - (float) Math.PI);
        float yawSin = MathHelper.sin(-player.rotationYaw * 0.017453292F - (float) Math.PI);
        float pitchCos = -MathHelper.cos(-player.rotationPitch * 0.017453292F);
        float pitchSin = MathHelper.sin(-player.rotationPitch * 0.017453292F);
        Vec3d look = new Vec3d(yawSin * pitchCos, pitchSin, yawCos * pitchCos);
        double reach = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue();
        double limit = hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK ? Math.min(reach, hit.hitVec.distanceTo(eyes) + 0.01D) : reach;
        BlockPos last = null;
        for (double d = 0.0D; d <= limit; d += 0.05D) {
            BlockPos p = new BlockPos(eyes.x + look.x * d, eyes.y + look.y * d, eyes.z + look.z * d);
            if (p.equals(last)) {
                continue;
            }
            last = p;
            IBlockState kept = Holders.holds(world.getBlockState(p).getBlock()) ? BuiltinWater.liquid(world, p) : null;
            if (kept != null && LiquidStates.isSource(kept)) {
                return p;
            }
        }
        return null;
    }

    /**
     * Dispensers, as 26.3's bucket dispense behaviors: an empty bucket takes the water of the block in front (not a
     * block needing it, bubble columns excepted), a water bucket gives a dry block that can hold water a source and
     * empties into one already holding water. A lava bucket does the same where blocks may keep lava. Anything else goes to
     * the behavior that was registered before (vanilla's, or another mod's); other mods' buckets dispense through Forge's
     * {@code FluidUtil} ({@link LiquidContainers}).
     */
    static void registerDispense() {
        final IBehaviorDispenseItem empty =
                BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.BUCKET);
        final IBehaviorDispenseItem full =
                BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.WATER_BUCKET);
        final IBehaviorDispenseItem lava =
                BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.LAVA_BUCKET);
        BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.putObject(Items.BUCKET, new Dispense(empty));
        BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.putObject(Items.WATER_BUCKET, new Dispense(full));
        BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.putObject(Items.LAVA_BUCKET, new Dispense(lava));
    }

    static final class Dispense implements IBehaviorDispenseItem {
        private final IBehaviorDispenseItem before;

        Dispense(IBehaviorDispenseItem before) {
            this.before = before;
        }

        @Override
        public ItemStack dispense(IBlockSource source, ItemStack stack) {
            World world = source.getWorld();
            BlockPos pos = source.getBlockPos().offset(source.getBlockState().getValue(BlockDispenser.FACING));
            IBlockState state = world.getBlockState(pos);
            ItemStack done = BuiltinWater.active() && Holders.holds(state.getBlock()) ? atHolder(source, stack, world, pos, state) : null;
            if (done != null) {
                return done;
            }
            return this.before.dispense(source, stack);
        }

        /** @return what is left in the slot, or null when the block and the bucket have nothing to do with each other */
        @Nullable
        private static ItemStack atHolder(IBlockSource source, ItemStack stack, World world, BlockPos pos, IBlockState state) {
            IBlockState kept = BuiltinWater.liquid(world, pos);
            IBlockState poured = LiquidContainers.pouredBy(stack);
            if (poured == null) {
                ItemStack filled = kept == null || !LiquidStates.isSource(kept) || !bucketable(state) ? ItemStack.EMPTY
                        : LiquidContainers.bucketOf(kept);
                if (filled.isEmpty()) {
                    return null;
                }
                if (!WaterloggingEvent.drain(world, pos, state, WaterloggingEvent.Cause.DISPENSER, null, kept)) {
                    return stack;
                }
                Backend.INSTANCE.setLiquid(world, pos, null, 11);
                effects(source);
                stack.shrink(1);
                if (stack.isEmpty()) {
                    return filled;
                }
                if (((TileEntityDispenser) source.getBlockTileEntity()).addItemStack(filled) < 0) {
                    new BehaviorDefaultDispenseItem().dispense(source, filled);
                }
                return stack;
            }
            if (LiquidStates.vaporizes(world, poured)) {
                return null;
            }
            if (kept != poured) {
                boolean fits = kept == null || LiquidStates.isSameLiquid(poured.getBlock(), kept);
                if (!fits || !Backend.INSTANCE.canHoldLiquid(state, poured, world, pos)) {
                    return null;
                }
                if (!WaterloggingEvent.fill(world, pos, state, WaterloggingEvent.Cause.DISPENSER, null, poured)) {
                    return stack;
                }
                Backend.INSTANCE.setLiquid(world, pos, poured, 11);
            }
            // 26.3: the bucket empties into a block already holding water too, and changes nothing.
            LiquidContainers.playSound(world, null, pos, poured, false);
            effects(source);
            return new ItemStack(Items.BUCKET);
        }

        /** The dispenser's click and smoke, as vanilla's bucket behaviors make them. */
        private static void effects(IBlockSource source) {
            source.getWorld().playEvent(1000, source.getBlockPos(), 0);
            source.getWorld().playEvent(2000, source.getBlockPos(),
                    source.getBlockState().getValue(BlockDispenser.FACING).getIndex());
        }
    }

    /**
     * @return whether a bucket may take this block's water: not from a block that needs it (kelp, seagrass: 26.3 has
     * them as no bucket pickup), except a bubble column, which 26.3's bucket takes and leaves air
     */
    static boolean bucketable(IBlockState state) {
        if (!Holders.required(state)) {
            return true;
        }
        ResourceLocation name = state.getBlock().getRegistryName();
        return name != null && "bubble_column".equals(name.getPath());
    }

    /** The one backend instance buckets use. */
    static final class Backend {
        static final BuiltinWater INSTANCE = new BuiltinWater();
    }
}
