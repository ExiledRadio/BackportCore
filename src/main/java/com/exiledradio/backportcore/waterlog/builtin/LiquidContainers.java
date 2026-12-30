package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.waterlog.WaterloggingEvent;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidActionResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.UniversalBucket;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import javax.annotation.Nullable;

/**
 * Kept liquids and whatever carries liquids: which liquid a bucket holds and which bucket holds a liquid, and Forge's
 * {@code FluidUtil} (patch P479), through which other mods' tanks, pumps and dispensers take a liquid from the world and
 * put it there.
 */
public final class LiquidContainers {

    private static final BuiltinWater BACKEND = new BuiltinWater();

    private LiquidContainers() {
    }

    /** @return the liquid a full bucket pours out, as a source; null for an empty bucket, milk and anything else */
    @Nullable
    static IBlockState pouredBy(ItemStack bucket) {
        if (bucket.getItem() == Items.WATER_BUCKET) {
            return LiquidStates.WATER;
        }
        FluidStack fluid = bucket.getItem() == Items.LAVA_BUCKET || bucket.getItem() instanceof UniversalBucket
                ? FluidUtil.getFluidContained(bucket) : null;
        return fluid == null || fluid.amount < Fluid.BUCKET_VOLUME ? null : LiquidStates.source(fluid.getFluid());
    }

    /** @return a bucket of this liquid, or an empty stack when there is no bucket for it */
    static ItemStack bucketOf(IBlockState liquid) {
        if (liquid == LiquidStates.WATER) {
            return new ItemStack(Items.WATER_BUCKET);
        }
        Fluid fluid = LiquidStates.fluid(liquid);
        return fluid == null ? ItemStack.EMPTY : FluidUtil.getFilledBucket(new FluidStack(fluid, Fluid.BUCKET_VOLUME));
    }

    /** The bucket's sound for filling or emptying, as the fluid gives it. */
    static void playSound(World world, @Nullable EntityPlayer player, BlockPos pos, IBlockState liquid, boolean filled) {
        Fluid fluid = LiquidStates.fluid(liquid);
        if (fluid != null) {
            world.playSound(player, pos, filled ? fluid.getFillSound() : fluid.getEmptySound(), SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
    }

    /** @return the source a block keeps that a bucket or pump may take, or null */
    @Nullable
    private static IBlockState takeable(World world, BlockPos pos) {
        IBlockState holder = world.getBlockState(pos);
        if (!BuiltinWater.active(world) || holder.getMaterial().isLiquid() || !Holders.holds(holder.getBlock())) {
            return null;
        }
        IBlockState kept = BuiltinWater.liquid(world, pos);
        return kept != null && LiquidStates.isSource(kept) && WaterBuckets.bucketable(holder) ? kept : null;
    }

    // ---- P479: FluidUtil ----

    /** {@code FluidUtil.getFluidHandler(world, pos, side)}, where the block itself has none: the liquid it keeps, to be drained. */
    @Nullable
    public static IFluidHandler handler(@Nullable IFluidHandler own, World world, BlockPos pos) {
        return own == null && takeable(world, pos) != null ? new Kept(world, pos.toImmutable()) : own;
    }

    /**
     * Head of {@code FluidUtil.tryPickUpFluid}: a container in a hand or a dispenser at a block that keeps a liquid.
     *
     * @return the result, or null to go on as Forge does
     */
    @Nullable
    public static FluidActionResult pickUp(ItemStack container, @Nullable EntityPlayer player, @Nullable World world, @Nullable BlockPos pos) {
        if (container.isEmpty() || world == null || pos == null || takeable(world, pos) == null) {
            return null;
        }
        FluidActionResult result = FluidUtil.tryFillContainer(container, new Kept(world, pos.toImmutable()), Integer.MAX_VALUE, player, true);
        return result.isSuccess() ? result : null;
    }

    /**
     * Head of {@code FluidUtil.tryPlaceFluid}: a container emptied at a dry block that can hold the liquid.
     *
     * @return true when the block took it, or null to go on as Forge does
     */
    @Nullable
    public static Boolean place(@Nullable EntityPlayer player, @Nullable World world, @Nullable BlockPos pos, IFluidHandler from,
            @Nullable FluidStack resource) {
        if (world == null || pos == null || resource == null || resource.amount < Fluid.BUCKET_VOLUME || !BuiltinWater.active(world)
                || !LiquidSettings.bucketReaches(world, player)) {
            return null;
        }
        IBlockState holder = world.getBlockState(pos);
        IBlockState liquid = Holders.holds(holder.getBlock()) && !holder.getMaterial().isLiquid() ? LiquidStates.source(resource.getFluid()) : null;
        if (liquid == null || BuiltinWater.liquid(world, pos) != null || LiquidStates.vaporizes(world, liquid)
                || !BACKEND.canHoldLiquid(holder, liquid, world, pos)) {
            return null;
        }
        FluidStack bucket = new FluidStack(resource, Fluid.BUCKET_VOLUME);
        FluidStack given = from.drain(bucket, false);
        WaterloggingEvent.Cause cause = player == null ? WaterloggingEvent.Cause.DISPENSER : WaterloggingEvent.Cause.BUCKET;
        if (given == null || given.amount < Fluid.BUCKET_VOLUME || !WaterloggingEvent.fill(world, pos, holder, cause, player, liquid)) {
            return null;
        }
        from.drain(bucket, true);
        if (!world.isRemote) {
            BACKEND.setLiquid(world, pos, liquid, 11);
        }
        playSound(world, player, pos, liquid, false);
        return Boolean.TRUE;
    }

    /** The one bucket of liquid a block keeps, for a pump or a container to drain. */
    private static final class Kept implements IFluidHandler {
        private final World world;
        private final BlockPos pos;

        Kept(World world, BlockPos pos) {
            this.world = world;
            this.pos = pos;
        }

        @Nullable
        private FluidStack content() {
            IBlockState kept = takeable(this.world, this.pos);
            Fluid fluid = kept == null ? null : LiquidStates.fluid(kept);
            return fluid == null ? null : new FluidStack(fluid, Fluid.BUCKET_VOLUME);
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return FluidTankProperties.convert(new FluidTankInfo[] {new FluidTankInfo(content(), Fluid.BUCKET_VOLUME)});
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return 0;
        }

        @Override
        @Nullable
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            FluidStack content = content();
            return resource != null && resource.isFluidEqual(content) ? drain(resource.amount, doDrain) : null;
        }

        @Override
        @Nullable
        public FluidStack drain(int maxDrain, boolean doDrain) {
            FluidStack content = maxDrain < Fluid.BUCKET_VOLUME ? null : content();
            if (content == null || !doDrain) {
                return content;
            }
            IBlockState kept = takeable(this.world, this.pos);
            if (!WaterloggingEvent.drain(this.world, this.pos, this.world.getBlockState(this.pos), WaterloggingEvent.Cause.CONTAINER, null, kept)) {
                return null;
            }
            if (!this.world.isRemote) {
                BACKEND.setLiquid(this.world, this.pos, null, 11);
            }
            return content;
        }
    }
}
