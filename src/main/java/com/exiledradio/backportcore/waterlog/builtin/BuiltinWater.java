package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.light.LateLight;
import com.exiledradio.backportcore.waterlog.WaterBackend;
import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nullable;

/**
 * {@link Waterlogging} without Fluidlogged API: Backport Core's own waterlogging (since Core 1.7.0), in every world,
 * y -64 to 319. The water is a still water source kept beside the block, in the chunk's {@link ChunkWater}; the game
 * sees it through Backport Core's patches (P106 to P118, {@code asm.BuiltinWaterTransformer}): flowing water and
 * rendering read it as water ({@link WaterHooks#view}), entities swim and drown in it, boats float on it, buckets fill
 * from it and empty into it ({@link WaterBuckets}), and it flows out of the block's open faces ({@link WaterTicks}).
 *
 * <p>With the settings {@code waterlogging.liquids} ALL and {@code flowingLiquids}, blocks keep every other liquid the
 * same way, and at any level ({@link LiquidFlow}, patches P474 to P484).
 *
 * <p>Only one waterlogging ever runs: with Fluidlogged API installed, Fluidlogged API's ({@code
 * fluidlogged.FluidloggedWater}), and none of this is active or patched in. Both save the same chunk entry in the same
 * format, so a world moves between them with its water.
 */
public final class BuiltinWater implements WaterBackend {

    private static volatile boolean active;

    /** Client: the connected server's own setting, as it said at login; null until it says (an older Core). */
    private static volatile Boolean server;

    /** Block flag: keep no water (Fluidlogged API's flag 32, {@link Waterlogging#REMOVE_WATER}). */
    static final int DRY = Waterlogging.REMOVE_WATER;

    public BuiltinWater() {
    }

    /** @return true when the built-in waterlogging runs (Fluidlogged API not installed, setting on) */
    public static boolean active() {
        return active;
    }

    /**
     * @return true when the built-in waterlogging applies on the client: running here, and the server has not said
     * its own is off
     */
    public static boolean activeClient() {
        return active && server != Boolean.FALSE;
    }

    /** @return {@link #active()} on a server world, {@link #activeClient()} on a client world */
    public static boolean active(World world) {
        return world.isRemote ? activeClient() : active;
    }

    /** Client: what the server said of its own setting (null on disconnect). */
    static void serverSaid(Boolean on) {
        server = on;
        if (Boolean.TRUE.equals(on) && !active) {
            BackportCore.LOGGER.warn("This server keeps water in blocks with Backport Core's own waterlogging, but it is "
                    + "off here (waterlogging.builtIn false, or an older backport): blocks holding water will look dry. "
                    + "Turn it on and restart to see it.");
        }
    }

    /** Called once, when {@link Waterlogging} picks this backend (before any block is made). */
    public static void start() {
        if (active) {
            return;
        }
        active = true;
        WaterStore.register();
        WaterNetwork.init();
        MinecraftForge.EVENT_BUS.register(new WaterNetwork.Events());
        MinecraftForge.EVENT_BUS.register(new WaterTicks());
        MinecraftForge.EVENT_BUS.register(new WaterBuckets());
        WaterBuckets.registerDispense();
        BackportCore.LOGGER.info("Waterlogging: Backport Core's own (Fluidlogged API is not installed).");
    }

    /** @return the chunk store holding the position, or null when its chunk is not loaded */
    static ChunkWater store(World world, BlockPos pos) {
        Chunk chunk = world.getChunkProvider().getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : WaterStore.of(chunk);
    }

    /** @return whether a block at the position keeps water beside it (never true for a water block itself) */
    public static boolean kept(IBlockAccess world, BlockPos pos) {
        if (world instanceof World) {
            ChunkWater water = store((World) world, pos);
            return water != null && water.has(pos);
        }
        return WaterStore.has(world, pos);
    }

    /** After the settings were changed in the game: every block is asked again, and the players of this server learn them. */
    public static void settingsChanged() {
        Holders.reset();
        LiquidNetwork.sendSettingsToAll();
    }

    /** @return the liquid a block at the position keeps beside it ({@link LiquidStates}), or null */
    @Nullable
    public static IBlockState liquid(IBlockAccess world, BlockPos pos) {
        ChunkWater store = world instanceof World ? store((World) world, pos) : WaterStore.of(world, pos);
        return store == null ? null : store.get(pos);
    }

    static boolean isSource(IBlockState state) {
        Block block = state.getBlock();
        return (block == Blocks.WATER || block == Blocks.FLOWING_WATER) && state.getValue(BlockLiquid.LEVEL) == 0;
    }

    @Override
    public boolean hasWater(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (state.getMaterial() == Material.WATER) {
            return true;
        }
        return Holders.holds(state.getBlock()) && LiquidStates.isWater(liquid(world, pos));
    }

    @Override
    public boolean hasWaterSource(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (state.getMaterial() == Material.WATER) {
            return !state.getPropertyKeys().contains(BlockLiquid.LEVEL) || state.getValue(BlockLiquid.LEVEL) == 0;
        }
        return Holders.holds(state.getBlock()) && kept(world, pos);
    }

    @Override
    public boolean canHoldWater(IBlockState state, World world, BlockPos pos) {
        return ChunkWater.inRange(pos.getY()) && Holders.canHold(state, world, pos);
    }

    @Override
    public boolean canHoldLiquid(IBlockState state, IBlockState liquid, World world, BlockPos pos) {
        IBlockState kept = LiquidStates.of(liquid);
        return kept != null && ChunkWater.inRange(pos.getY()) && (kept == LiquidStates.WATER || LiquidSettings.allows(world, kept))
                && Holders.canHold(state, kept, world, pos);
    }

    @Override
    @Nullable
    public IBlockState getLiquid(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        IBlockState own = LiquidStates.of(state);
        return own != null ? own : Holders.holds(state.getBlock()) ? liquid(world, pos) : null;
    }

    @Override
    public boolean setLiquid(World world, BlockPos pos, @Nullable IBlockState liquid, int flags) {
        IBlockState kept = liquid == null ? null : LiquidStates.of(liquid);
        ChunkWater store = store(world, pos);
        if (store == null || liquid != null && kept == null) {
            return false;
        }
        IBlockState before = store.get(pos);
        if (kept == LiquidStates.WATER && before == null || kept == null && (before == null || before == LiquidStates.WATER)) {
            return setWater(world, pos, kept != null, flags);
        }
        IBlockState state = world.getBlockState(pos);
        if (kept != null && (Holders.required(state) || !canHoldLiquid(state, kept, world, pos) || LiquidStates.vaporizes(world, kept))) {
            return false;
        }
        LiquidFlow.change(world, pos, state, kept, flags);
        return true;
    }

    @Override
    public boolean setWater(World world, BlockPos pos, boolean water, int flags) {
        IBlockState state = world.getBlockState(pos);
        if (state.getMaterial().isLiquid()) {
            return false;
        }
        ChunkWater store = store(world, pos);
        if (store == null) {
            return false;
        }
        IBlockState before = store.get(pos);
        boolean had = before == LiquidStates.WATER;
        if (water) {
            if (had) {
                return true;
            }
            if (!canHoldWater(state, world, pos) || world.provider.doesWaterVaporize()) {
                return false;
            }
            store.put(pos, LiquidStates.WATER);
            changed(world, pos, state, before, LiquidStates.WATER, flags);
            return true;
        }
        if (!LiquidStates.isWater(before)) {
            // Lava or another mod's fluid is not water: setLiquid takes that out.
            return true;
        }
        store.put(pos, null);
        if (Holders.required(state)) {
            // The water is already gone, so nothing is left behind: no drop, no source.
            world.setBlockState(pos, Blocks.AIR.getDefaultState(), flags | DRY);
            if (!world.isRemote) {
                WaterNetwork.sendChange(world, pos, null);
            }
            return true;
        }
        changed(world, pos, state, before, null, flags);
        return true;
    }

    /**
     * {@code world.checkLight(pos)}, or later: 1.12.2 skips a light check whose 17-block area is not all loaded, as it
     * often is while chunks generate, and kept water changes a block's light (a sea pickle glows only with water). A
     * skipped check runs again once its area is loaded ({@code light.LateLight}).
     */
    static void relight(World world, BlockPos pos) {
        if (!world.isRemote && !world.isAreaLoaded(pos, 17, false)) {
            LateLight.later(world, pos);
            return;
        }
        world.checkLight(pos);
    }

    /**
     * After the liquid a position keeps came, went or changed: clients, light, the block, neighbors, flow.
     *
     * @param before the liquid it was, or null
     * @param now    the liquid it is, or null
     */
    static void changed(World world, BlockPos pos, IBlockState state, @Nullable IBlockState before, @Nullable IBlockState now, int flags) {
        if (!world.isRemote) {
            WaterNetwork.sendChange(world, pos, now);
        } else {
            world.markBlockRangeForRenderUpdate(pos, pos);
        }
        if (before == null || now == null || before.getBlock() != now.getBlock()) {
            relight(world, pos);
        }
        tellBlock(world, pos, before, now);
        if (!world.isRemote && ((flags & 1) != 0 || LiquidSettings.isFlowing(world))) {
            if ((flags & 1) != 0) {
                world.notifyNeighborsOfStateChange(pos, state.getBlock(), false);
            }
            if (now != null) {
                WaterTicks.schedule(world, pos);
            }
        }
    }

    /** Tells a block that watches its water when water came or went; not when it only changed its level. */
    static void tellBlock(World world, BlockPos pos, @Nullable IBlockState before, @Nullable IBlockState now) {
        IBlockState state = world.getBlockState(pos);
        boolean water = LiquidStates.isWater(now);
        if (water != LiquidStates.isWater(before) && state.getBlock() instanceof Waterloggable) {
            ((Waterloggable) state.getBlock()).onWaterChanged(world, pos, state, water);
        }
    }

    @Override
    public boolean placeKeepingWater(World world, BlockPos pos, IBlockState state, int flags) {
        boolean wet = hasWaterSource(world, pos);
        if (!world.setBlockState(pos, state, flags & ~DRY) && world.getBlockState(pos) != state) {
            return false;
        }
        if (wet && !hasWaterSource(world, pos) && canHoldWater(world.getBlockState(pos), world, pos)) {
            setWater(world, pos, true, flags);
        }
        return true;
    }

    @Override
    public boolean placeWithWater(World world, BlockPos pos, IBlockState state, int flags) {
        if (!world.setBlockState(pos, state, flags & ~DRY) && world.getBlockState(pos) != state) {
            return false;
        }
        return setWater(world, pos, true, flags);
    }

    @Override
    public boolean placeDry(World world, BlockPos pos, IBlockState state, int flags) {
        boolean placed = world.setBlockState(pos, state, flags | DRY);
        IBlockState now = world.getBlockState(pos);
        if (now == state && kept(world, pos)) {
            setWater(world, pos, false, flags);
        }
        return placed || now == state;
    }

    /** Not vanilla's tick: it writes its own block back at the position, over the block that holds the water. */
    @Override
    public void flow(World world, BlockPos pos) {
        WaterTicks.spread(world, pos);
    }

    @Override
    public void setWater(ChunkPrimer primer, int x, int y, int z, boolean water) {
        // A primer has no room for it; generation sets water once the chunk exists (populate, decoration).
    }
}
