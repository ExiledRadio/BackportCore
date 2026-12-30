package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidBase;

import java.util.Map;

import javax.annotation.Nullable;

/**
 * Liquids other than a still water source, running into and out of the blocks that keep them. The liquid's own block does
 * the work, so lava creeps and another mod's fluid spreads as it does anywhere else: its {@code updateTick} runs at the
 * position of the block that keeps it (the liquid is then a <i>guest</i> there), it reads the world through {@link #view},
 * and what it sets goes through {@link #set}, which changes the kept liquid and leaves the block alone.
 */
public final class LiquidFlow {

    /** What a liquid sees past a side its own block closes: nothing runs into it, over it or down it. */
    private static final IBlockState WALL = Blocks.BEDROCK.getDefaultState();
    private static final IBlockState AIR = Blocks.AIR.getDefaultState();

    /** The client event of a fizz with smoke, as lava makes when water reaches it. */
    private static final int FIZZ_EVENT = 1501;
    /** How seldom, in ticks, a block that can burn is eaten away by the lava it keeps. */
    private static final int BURN_ONE_IN = 200;
    private static final float BLOCKS_IN_SECTION = 4096.0F;

    /** The position whose kept liquid runs its own tick on this thread, or null. */
    private static final ThreadLocal<BlockPos> GUEST = new ThreadLocal<BlockPos>();

    private LiquidFlow() {
    }

    // ---- what a liquid sees ----

    /**
     * The block at a position as a liquid's own code reads it ({@code WaterHooks.view}, when more than water may be kept).
     *
     * @param liquid the liquid that looks
     */
    static IBlockState view(IBlockAccess access, BlockPos pos, IBlockState state, Block liquid) {
        BlockPos at = access instanceof World ? WaterHooks.tickingLiquid() : null;
        BlockPos guest = at == null ? null : GUEST.get();
        boolean isGuest = guest != null && guest.equals(at);
        if (isGuest && !pos.equals(at)) {
            EnumFacing side = WaterHooks.adjacent(at, pos);
            World world = (World) access;
            if (side != null && !WaterTicks.passes(world, at, world.getBlockState(at), side)) {
                return WALL;
            }
        }
        if (state.getMaterial().isLiquid() || !Holders.holds(state.getBlock())) {
            return state;
        }
        IBlockState kept = BuiltinWater.liquid(access, pos);
        if (isGuest && pos.equals(at)) {
            return kept == null ? AIR : kept;
        }
        if (kept != null) {
            boolean seen = LiquidStates.isSameLiquid(liquid, kept) && (at == null || isOpenToward((World) access, pos, state, at));
            return seen ? kept : state;
        }
        return at != null && accepts((World) access, pos, state, liquid, at) ? AIR : state;
    }

    private static boolean isOpenToward(World world, BlockPos pos, IBlockState holder, BlockPos toward) {
        EnumFacing side = WaterHooks.adjacent(pos, toward);
        return side == null || WaterTicks.passes(world, pos, holder, side);
    }

    /** @return whether a flowing liquid runs into this block, which holds none yet, and stays in it */
    private static boolean accepts(World world, BlockPos pos, IBlockState holder, Block liquid, BlockPos from) {
        if (!LiquidSettings.isFlowing(world) || Holders.required(holder)) {
            return false;
        }
        IBlockState kept = LiquidStates.of(liquid.getDefaultState());
        return kept != null && LiquidSettings.allows(world, kept) && Holders.canHold(holder, kept, world, pos)
                && isOpenToward(world, pos, holder, from);
    }

    // ---- what a liquid sets ----

    /**
     * {@code world.setBlockState}, called by a liquid's own code: at a block that keeps the liquid, or takes it in, the
     * kept liquid changes and the block stays.
     */
    public static boolean set(World world, BlockPos pos, IBlockState state, int flags, Block liquid) {
        BlockPos at = BuiltinWater.active() && !world.isRemote && LiquidSettings.isMoreThanWater() ? WaterHooks.tickingLiquid() : null;
        if (at == null) {
            return world.setBlockState(pos, state, flags);
        }
        IBlockState holder = world.getBlockState(pos);
        if (holder.getMaterial().isLiquid() || !Holders.holds(holder.getBlock())) {
            return world.setBlockState(pos, state, flags);
        }
        IBlockState next = LiquidStates.of(state);
        if (pos.equals(at) && at.equals(GUEST.get())) {
            // Whatever the liquid turns into that is no liquid (stone, ice) has no room here: the block stays, dry.
            change(world, pos, holder, next, flags);
            return true;
        }
        IBlockState kept = BuiltinWater.liquid(world, pos);
        boolean mine = kept != null ? LiquidStates.isSameLiquid(liquid, kept) : accepts(world, pos, holder, liquid, at);
        if (mine && (next != null ? LiquidStates.isSameLiquid(liquid, next) : state.getMaterial() == Material.AIR)) {
            change(world, pos, holder, next, flags);
            return true;
        }
        return world.setBlockState(pos, state, flags);
    }

    /** Puts a liquid in a block, or takes it out ({@code next} null), and tells everyone. */
    static void change(World world, BlockPos pos, IBlockState holder, @Nullable IBlockState next, int flags) {
        ChunkWater store = BuiltinWater.store(world, pos);
        IBlockState before = store == null ? null : store.get(pos);
        if (store != null && store.put(pos, next)) {
            BuiltinWater.changed(world, pos, holder, before, next, flags);
        }
    }

    // ---- ticks ----

    /** One tick of the liquid a block keeps, by the liquid's own rules. */
    static void tick(World world, BlockPos pos, IBlockState liquid) {
        if (LiquidStates.isLava(liquid) && coolsDown(world, pos)) {
            return;
        }
        Block block = liquid.getBlock();
        IBlockState ticking = liquid;
        if (block instanceof BlockLiquid) {
            block = BlockLiquid.getFlowingBlock(liquid.getMaterial());
            ticking = block.getDefaultState().withProperty(BlockLiquid.LEVEL, liquid.getValue(BlockLiquid.LEVEL));
        }
        BlockPos outer = GUEST.get();
        GUEST.set(pos);
        WaterHooks.enterLiquid(pos);
        try {
            block.updateTick(world, pos, ticking, world.rand);
        } finally {
            WaterHooks.leaveLiquid();
            GUEST.set(outer);
        }
    }

    /**
     * Water beside or above an open side of a block that keeps lava: bare lava turns to stone there, which has no room in
     * the block, so the lava goes with the same fizz.
     */
    private static boolean coolsDown(World world, BlockPos pos) {
        IBlockState holder = world.getBlockState(pos);
        for (EnumFacing side : EnumFacing.VALUES) {
            BlockPos next = pos.offset(side);
            if (side == EnumFacing.DOWN || !world.isBlockLoaded(next) || !WaterTicks.passes(world, pos, holder, side)) {
                continue;
            }
            IBlockState there = world.getBlockState(next);
            boolean water = there.getMaterial() == Material.WATER
                    || LiquidStates.isWater(BuiltinWater.liquid(world, next)) && WaterTicks.passes(world, next, there, side.getOpposite());
            if (water) {
                change(world, pos, holder, null, 3);
                world.playEvent(FIZZ_EVENT, pos, 0);
                return true;
            }
        }
        return false;
    }

    /** End of a server world's tick: what lava does at random, for the lava blocks keep. */
    static void randomTicks(World world) {
        int speed = world.getGameRules().getInt("randomTickSpeed");
        if (!ChunkWater.anyLiquidKept() || speed <= 0) {
            return;
        }
        for (ChunkWater store : WaterStore.index(world).values()) {
            if (store.liquidCount() == 0) {
                continue;
            }
            for (Map.Entry<BlockPos, IBlockState> e : store.liquids().entrySet()) {
                BlockPos pos = e.getKey();
                if (!LiquidStates.isLava(e.getValue()) || !world.isBlockLoaded(pos)) {
                    continue;
                }
                if (world.rand.nextFloat() * BLOCKS_IN_SECTION < speed) {
                    Blocks.LAVA.randomTick(world, pos, e.getValue(), world.rand);
                }
                if (CoreConfig.waterlogging.lavaBurnsBlocks && world.rand.nextInt(BURN_ONE_IN) == 0) {
                    burn(world, pos);
                }
            }
        }
    }

    /** Lava eats a block that can burn and stands there alone. */
    private static void burn(World world, BlockPos pos) {
        IBlockState holder = world.getBlockState(pos);
        if (world.getGameRules().getBoolean("doFireTick")
                && (holder.getMaterial().getCanBurn() || holder.getBlock().getFlammability(world, pos, EnumFacing.UP) > 0)) {
            world.setBlockState(pos, AIR, 3);
        }
    }

    // ---- how high it stands ----

    /** @return how much of the block the liquid fills, from the bottom, 0 to 1 */
    static float height(IBlockAccess access, BlockPos pos, IBlockState liquid) {
        Block block = liquid.getBlock();
        BlockPos above = pos.up();
        IBlockState up = access.getBlockState(above);
        IBlockState keptAbove = BuiltinWater.liquid(access, above);
        boolean water = LiquidStates.isWater(liquid) && up.getMaterial() == Material.WATER;
        if (water || LiquidStates.isSameLiquid(block, up) || keptAbove != null && LiquidStates.isSameLiquid(block, keptAbove)) {
            return 1.0F;
        }
        if (block instanceof BlockFluidBase) {
            return Math.abs(((BlockFluidBase) block).getFilledPercentage(access, pos));
        }
        return 1.0F - BlockLiquid.getLiquidHeightPercent(liquid.getValue(BlockLiquid.LEVEL));
    }
}
