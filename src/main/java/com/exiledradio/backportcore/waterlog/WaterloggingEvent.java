package com.exiledradio.backportcore.waterlog;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.Cancelable;
import net.minecraftforge.fml.common.eventhandler.Event;

import javax.annotation.Nullable;

/**
 * Fired on {@link MinecraftForge#EVENT_BUS} when Core's built-in waterlogging is about to give a block water
 * ({@link Fill}) or take it away ({@link Drain}) because of a player's bucket, a dispenser or (drain only) a sponge. Cancel it to
 * stop the change: the block keeps what it had, and the bucket or dispenser does nothing there; a sponge leaves that
 * block, does not search through it, and is not asked again for it in the same tick.
 * <p>
 * Fired on both sides for a player's bucket (as Forge's {@code FillBucketEvent}), on the server otherwise. Not fired
 * for calls to {@link Waterlogging}'s own methods (the caller asked for the change), for structure and terrain
 * placement, or while Fluidlogged API is installed (it handles buckets and sponges itself).
 */
public abstract class WaterloggingEvent extends Event {

    /** What is filling or draining the block. */
    public enum Cause {
        /** A player's bucket; {@link #getPlayer()} is set. */
        BUCKET,
        /** A dispenser with a bucket in front of the block. */
        DISPENSER,
        /** A sponge soaking up the water (drain only). Posted when the sponge reaches the block. */
        SPONGE
    }

    private final World world;
    private final BlockPos pos;
    private final IBlockState state;
    private final Cause cause;
    @Nullable
    private final EntityPlayer player;

    protected WaterloggingEvent(World world, BlockPos pos, IBlockState state, Cause cause, @Nullable EntityPlayer player) {
        this.world = world;
        this.pos = pos.toImmutable();
        this.state = state;
        this.cause = cause;
        this.player = player;
    }

    public World getWorld() {
        return this.world;
    }

    public BlockPos getPos() {
        return this.pos;
    }

    /** The block whose water changes. */
    public IBlockState getState() {
        return this.state;
    }

    public Cause getCause() {
        return this.cause;
    }

    /** The player using the bucket, or null for a dispenser or sponge. */
    @Nullable
    public EntityPlayer getPlayer() {
        return this.player;
    }

    /** A dry block that can hold water is about to get a water source. */
    @Cancelable
    public static class Fill extends WaterloggingEvent {
        public Fill(World world, BlockPos pos, IBlockState state, Cause cause, @Nullable EntityPlayer player) {
            super(world, pos, state, cause, player);
        }
    }

    /**
     * A block holding water is about to lose it. A block that needs its water ({@link Waterloggable.Need#REQUIRED})
     * goes with it.
     */
    @Cancelable
    public static class Drain extends WaterloggingEvent {
        public Drain(World world, BlockPos pos, IBlockState state, Cause cause, @Nullable EntityPlayer player) {
            super(world, pos, state, cause, player);
        }
    }

    /** @return true if no handler cancelled the fill */
    public static boolean fill(World world, BlockPos pos, IBlockState state, Cause cause, @Nullable EntityPlayer player) {
        return !MinecraftForge.EVENT_BUS.post(new Fill(world, pos, state, cause, player));
    }

    /** @return true if no handler cancelled the drain */
    public static boolean drain(World world, BlockPos pos, IBlockState state, Cause cause, @Nullable EntityPlayer player) {
        return !MinecraftForge.EVENT_BUS.post(new Drain(world, pos, state, cause, player));
    }
}
