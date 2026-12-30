package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.light.LateLight;
import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.exiledradio.backportcore.waterlog.WaterloggingEvent;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockStaticLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

/**
 * What Backport Core's built-in waterlogging patches call (P106 to P118, {@code asm.BuiltinWaterTransformer}, and P474,
 * {@code asm.KeptLiquidTransformer}). Every
 * hook answers as if unpatched unless the built-in waterlogging is {@linkplain BuiltinWater#active() active} and the
 * position holds kept water. Never called with Fluidlogged API installed (nothing is patched then).
 */
public final class WaterHooks {

    /** Still water, as a waterlogged block's water reads. */
    public static final IBlockState WATER = LiquidStates.WATER;

    private WaterHooks() {
    }

    // ---- P106: the fluid view (BlockLiquid, BlockDynamicLiquid, BlockFluidRenderer and a few water checks) ----

    /**
     * Replaces {@code access.getBlockState(pos)} in water's own code: a waterlogged position reads as still water, so
     * flowing water counts it as a source, does not run into it, and draws no face against it.
     */
    public static IBlockState view(IBlockAccess access, BlockPos pos) {
        IBlockState state = access.getBlockState(pos);
        if (!BuiltinWater.active() || state.getMaterial() == Material.WATER || !Holders.holds(state.getBlock())) {
            return state;
        }
        IBlockState kept = BuiltinWater.liquid(access, pos);
        return LiquidStates.isWater(kept) ? kept : state;
    }

    /** Per world: positions whose sponge drain was cancelled, and the world tick it was refused in. */
    private static final Map<World, Map<Long, Long>> SPONGE_REFUSED =
            new WeakHashMap<World, Map<Long, Long>>();

    /**
     * P113, each {@code getBlockState} of {@code BlockSponge.absorb}: as {@link #view}, but kept water reads as water
     * only once {@code WaterloggingEvent.Drain} (cause SPONGE) allows it. A cancelled block reads as its dry self for
     * the rest of that tick, so the sponge neither counts it, searches through it, nor fires again for it when its own
     * neighbor updates call {@code absorb} again (which recursed without end when the drain was refused later).
     */
    public static IBlockState spongeView(IBlockAccess access, BlockPos pos) {
        IBlockState state = access.getBlockState(pos);
        if (!BuiltinWater.active() || state.getMaterial() == Material.WATER || !Holders.holds(state.getBlock())
                || !BuiltinWater.kept(access, pos)) {
            return state;
        }
        if (access instanceof World && !((World) access).isRemote) {
            World world = (World) access;
            long now = world.getTotalWorldTime();
            synchronized (SPONGE_REFUSED) {
                Map<Long, Long> refused = SPONGE_REFUSED.get(world);
                Long at = refused == null ? null : refused.get(pos.toLong());
                if (at != null && at == now) {
                    return state;
                }
            }
            if (!WaterloggingEvent.drain(world, pos, state,
                    WaterloggingEvent.Cause.SPONGE, null)) {
                synchronized (SPONGE_REFUSED) {
                    Map<Long, Long> refused = SPONGE_REFUSED.get(world);
                    if (refused == null) {
                        refused = new HashMap<Long, Long>();
                        SPONGE_REFUSED.put(world, refused);
                    }
                    if (refused.size() > 4096) {
                        refused.values().removeIf(t -> t != now);
                    }
                    refused.put(pos.toLong(), now);
                }
                return state;
            }
        }
        return WATER;
    }

    /**
     * {@link #view} for {@code BlockFluidRenderer}'s reads while it draws {@code fluid}: each liquid sees only its own
     * kind, so lava's corner heights do not count kept water as liquid beside it.
     */
    public static IBlockState view(IBlockAccess access, BlockPos pos, IBlockState fluid) {
        return view(access, pos, fluid == null ? null : fluid.getMaterial());
    }

    /** {@link #view} for {@code BlockFluidRenderer} drawing lava, which sees the lava blocks keep. */
    private static IBlockState lavaView(IBlockAccess access, BlockPos pos) {
        IBlockState state = access.getBlockState(pos);
        if (!LiquidSettings.isMoreThanWater() || !BuiltinWater.active() || !Holders.holds(state.getBlock())) {
            return state;
        }
        IBlockState kept = BuiltinWater.liquid(access, pos);
        return LiquidStates.isLava(kept) ? kept : state;
    }

    /** {@link #view} for {@code BlockFluidRenderer.getFluidHeight}'s reads, by the material whose height it works out. */
    public static IBlockState view(IBlockAccess access, BlockPos pos, Material fluid) {
        return fluid == null || fluid == Material.WATER ? view(access, pos) : lavaView(access, pos);
    }

    /**
     * {@link #view} for {@code BlockLiquid.checkForMixing}: lava at {@code lava} looks for water beside it. Current Java
     * hardens it through a face the block closes too; the setting {@code mixThroughClosedSides} can stop that.
     */
    public static IBlockState mixView(IBlockAccess access, BlockPos pos, BlockPos lava) {
        IBlockState seen = view(access, pos);
        if (CoreConfig.waterlogging.mixThroughClosedSides || !(access instanceof World)) {
            return seen;
        }
        IBlockState real = access.getBlockState(pos);
        EnumFacing side = seen == real ? null : adjacent(pos, lava);
        return side == null || WaterTicks.passes((World) access, pos, real, side) ? seen : real;
    }

    /** {@link #view} for a liquid's own instance methods: each sees the kept liquid of its own kind (lava sees a block with water). */
    public static IBlockState view(IBlockAccess access, BlockPos pos, Block liquid) {
        IBlockState state = access.getBlockState(pos);
        if (BuiltinWater.active() && LiquidSettings.isMoreThanWater()) {
            return LiquidFlow.view(access, pos, state, liquid);
        }
        if (!BuiltinWater.active() || liquid.getDefaultState().getMaterial() != Material.WATER
                || state.getMaterial() == Material.WATER || !Holders.holds(state.getBlock())) {
            return state;
        }
        if (!BuiltinWater.kept(access, pos)) {
            return state;
        }
        BlockPos at = LIQUID_AT.get().peek();
        if (at != null && access instanceof World) {
            EnumFacing toward = adjacent(pos, at);
            if (toward != null && !WaterTicks.passes((World) access, pos, state, toward)) {
                // 26.3: water does not cross a face the block closes (canPassThroughWall), either way.
                return state;
            }
        }
        return WATER;
    }

    /** @return where the liquid ticking on this thread is, or null when none does */
    @Nullable
    static BlockPos tickingLiquid() {
        return LIQUID_AT.get().peek();
    }

    /** The liquids ticking on this thread (P118), innermost last. */
    private static final ThreadLocal<ArrayDeque<BlockPos>> LIQUID_AT =
            ThreadLocal.withInitial(ArrayDeque::new);

    /** P118, head of {@code BlockDynamicLiquid.updateTick}. */
    public static void enterLiquid(BlockPos pos) {
        LIQUID_AT.get().push(pos);
    }

    /**
     * P118, each return of {@code BlockDynamicLiquid.updateTick}, and its handler for anything thrown out of it (which
     * rethrows), so a liquid's position never outlives its tick.
     */
    public static void leaveLiquid() {
        ArrayDeque<BlockPos> stack = LIQUID_AT.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
    }

    /** @return the side of {@code from} that faces {@code to}, or null if they are not neighbors */
    @Nullable
    static EnumFacing adjacent(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dy = to.getY() - from.getY();
        int dz = to.getZ() - from.getZ();
        if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1) {
            return null;
        }
        return EnumFacing.getFacingFromVector(dx, dy, dz);
    }

    /** @return whether the position holds a kept water source beside a block (a water block itself: false) */
    public static boolean waterlogged(IBlockAccess access, BlockPos pos, IBlockState state) {
        return BuiltinWater.active() && state.getMaterial() != Material.WATER && Holders.holds(state.getBlock())
                && BuiltinWater.kept(access, pos);
    }

    // ---- P107: World.setBlockState ----

    private static final class Pending {
        final World world;
        final BlockPos pos;
        /** What was kept there before, or null. */
        @Nullable
        final IBlockState before;
        /** What is kept there now (for {@link #SNAPSHOT_DRY}: what comes back), or null. */
        @Nullable
        final IBlockState liquid;
        final int flags;

        Pending(World world, BlockPos pos, @Nullable IBlockState before, @Nullable IBlockState liquid, int flags) {
            this.world = world;
            this.pos = pos;
            this.before = before;
            this.liquid = liquid;
            this.flags = flags;
        }
    }

    private static final List<Pending> PENDING = new ArrayList<Pending>();
    private static volatile int pendingCount;

    /** Client main thread: the position the server's block packet is about to set ({@link #serverSets}), or null. */
    private static BlockPos serverSet;
    private static World serverSetWorld;

    /** P107b, head of {@code WorldClient.invalidateRegionAndSetBlock}: the next set at this position is the server's. */
    public static void serverSets(World world, BlockPos pos) {
        serverSet = pos;
        serverSetWorld = world;
    }

    private static boolean takeServerSet(World world, BlockPos pos) {
        boolean server = serverSet != null && serverSetWorld == world && serverSet.equals(pos);
        serverSet = null;
        serverSetWorld = null;
        return server;
    }

    /**
     * P107c, {@code ForgeHooks.onBlockBreakEvent}: Forge tells the breaking player the block is air before it asks
     * whether the break is allowed. A block keeping water leaves water, so it is told as that.
     */
    public static IBlockState brokenState(IBlockState air, World world, BlockPos pos) {
        IBlockState kept = keptBeside(world, pos);
        return kept == null ? air : LiquidStates.leftBehind(kept, 1);
    }

    /** P107c, after that packet: if the break is refused, the block comes back with its water (a break clears it again). */
    public static void toldBroken(World world, EntityPlayerMP player, BlockPos pos) {
        IBlockState kept = keptBeside(world, pos);
        if (kept != null) {
            WaterNetwork.tell(player, pos, kept);
        }
    }

    /** @return the liquid kept beside a block that is no liquid itself, or null */
    @Nullable
    private static IBlockState keptBeside(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        return BuiltinWater.active() && state.getMaterial() != Material.WATER && Holders.holds(state.getBlock())
                ? BuiltinWater.liquid(world, pos) : null;
    }

    /**
     * @return the liquid a block placed over {@code old} takes: a water source, for a block that needs water any water
     * (kelp goes into falling water too, which becomes a source), and the other liquids the settings allow; null for none
     */
    @Nullable
    private static IBlockState taken(World world, BlockPos pos, IBlockState old, IBlockState state) {
        IBlockState liquid = LiquidStates.of(old);
        if (liquid == null) {
            return null;
        }
        if (LiquidStates.isWater(liquid) && (Holders.required(state) || LiquidStates.isSource(liquid))) {
            liquid = WATER;
        } else if (Holders.required(state) || !LiquidSettings.allows(world, liquid)) {
            return null;
        }
        return !LiquidStates.vaporizes(world, liquid) && Holders.canHold(state, liquid, world, pos) ? liquid : null;
    }

    /**
     * Head of {@code World.setBlockState(pos, state, flags)}: keeps or drops the position's water for the new block,
     * as 1.13 and later do. A block that can hold water keeps it, and takes the water source it is placed into; any
     * other block replaces it; air leaves it behind as a water source (flowing, so it spreads, with block flag 1).
     * Block flag 32 ({@code Waterlogging.REMOVE_WATER}) places dry. While a chunk is populated, only our own blocks and
     * ground rocks ({@link Holders#wetInWorldGen}) keep or take water, and air leaves none behind: any other block a
     * generator places into the sea is dry, as in 26.3.
     *
     * <p>A client world does the same for what its own player places and breaks, so the water is there in the frame the
     * block is (kelp stood in an air gap until the server's word came). A block the server sends ({@link #serverSets})
     * takes only the water the server said it has.
     *
     * @return the state to set
     */
    public static IBlockState beforeSet(World world, BlockPos pos, IBlockState state, int flags) {
        if (!BuiltinWater.active() || state == null || !ChunkWater.inRange(pos.getY())) {
            return state;
        }
        // A client changes water itself only for its own player's blocks, and only if the server keeps water too.
        boolean local = false;
        if (world.isRemote) {
            if (takeServerSet(world, pos)) {
                ChunkWater water = WaterStore.of(world, pos);
                if (water != null && water.answered(pos)) {
                    world.markBlockRangeForRenderUpdate(pos, pos);
                }
            } else {
                local = BuiltinWater.activeClient();
            }
        }
        boolean holder = Holders.holds(state.getBlock());
        if (holder && !world.isRemote && !Holders.wetInWorldGen(state.getBlock()) && Population.active()) {
            // World generation places blocks as 26.3's features do, with their own state: a block that is not ours
            // (stairs, slabs, fences, leaves of a structure or tree built in the sea) replaces the water, as one placed
            // without waterlogged=true does. Only a player's placement works out the water from where it goes.
            holder = false;
        }
        // A loaded chunk's store, from the world's index (no chunk or capability lookup): a block that cannot hold
        // water, set where no water is kept, is all most calls are.
        ChunkWater store = WaterStore.of(world, pos);
        if (store != null && !holder && store.isDry()) {
            return state;
        }
        if (store == null) {
            store = setStore(world, pos);
            if (store == null) {
                return state;
            }
        }
        IBlockState kept = store.get(pos);
        if (kept == null && !holder) {
            return state;
        }
        if (kept != null) {
            return overLiquid(world, pos, state, flags, store, kept, holder, local);
        }
        if (world.isRemote && !local) {
            return state;
        }
        if (local) {
            IBlockState liquid = (flags & BuiltinWater.DRY) == 0 ? taken(world, pos, world.getBlockState(pos), state) : null;
            if (liquid != null) {
                store.predict(pos, liquid);
                drawsIn(liquid);
                pend(world, pos, null, liquid, flags);
            }
            return state;
        }
        if ((flags & BuiltinWater.DRY) != 0) {
            placedDry(world, pos);
            return state;
        }
        IBlockState back = snapshotCount > 0 && world.restoringBlockSnapshots ? takeSnapshot(world, pos) : null;
        if (back == null && carriedCount > 0) {
            back = takeCarried(world, pos);
        }
        IBlockState liquid = back != null && Holders.canHold(state, back, world, pos) ? back
                : taken(world, pos, world.getBlockState(pos), state);
        if (liquid != null) {
            store.put(pos, liquid);
            pend(world, pos, null, liquid, flags);
        } else {
            placedDry(world, pos);
        }
        return state;
    }

    /** A block set where a liquid is kept: it keeps the liquid, or the liquid goes and air becomes that liquid again. */
    private static IBlockState overLiquid(World world, BlockPos pos, IBlockState state, int flags, ChunkWater store, IBlockState kept,
            boolean holder, boolean local) {
        if ((flags & BuiltinWater.DRY) == 0 && holder && Holders.canHold(state, kept, world, pos)
                && (LiquidStates.isWater(kept) || !Holders.required(state))) {
            if (!world.isRemote) {
                // The holder changed state, maybe with no neighbor update (a trapdoor opens with block flag 2):
                // its water looks again for the faces it may now flow out of, as 26.3's water ticks on a shape change.
                WaterTicks.schedule(world, pos);
                if (world.getBlockState(pos) != state) {
                    recheckNeighborLiquid(world, pos, state, kept);
                }
            }
            return state;
        }
        if (local) {
            store.predict(pos, null);
        } else {
            store.put(pos, null);
        }
        pend(world, pos, kept, null, flags);
        if (world.captureBlockSnapshots && !world.isRemote) {
            // A placement Forge may undo: its BlockSnapshot carries no water, so remember it for the restore.
            synchronized (SNAPSHOT_DRY) {
                SNAPSHOT_DRY.add(new Pending(world, pos.toImmutable(), null, kept, flags));
                snapshotCount = SNAPSHOT_DRY.size();
            }
        }
        if ((local || !world.isRemote && !Population.active()) && (flags & BuiltinWater.DRY) == 0
                && state.getMaterial() == Material.AIR) {
            // Air set by world generation is air, as a feature's setBlock of air is (no destroyBlock leaving water).
            return LiquidStates.leftBehind(kept, flags);
        }
        return state;
    }

    /** Server: a block that can hold water goes into a source dry, where the placing player's client may have kept it. */
    private static void placedDry(World world, BlockPos pos) {
        if (!Population.active() && BuiltinWater.isSource(world.getBlockState(pos))) {
            WaterNetwork.sendChange(world, pos, null);
        }
    }

    /**
     * A holder's shape changes (a trapdoor closes, with block flag 2 and so no neighbor update): the flowing water
     * around it looks again for its source, as 26.3's neighbor shape updates make it, so water fed through a face the
     * block now closes dries up. Each flowing neighbor gets a tick; still flowing water is turned back to flowing, as
     * {@code BlockStaticLiquid} does on a neighbor change. Its tick runs after the new state is in place.
     */
    private static void recheckNeighborLiquid(World world, BlockPos pos, IBlockState state, IBlockState kept) {
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (EnumFacing side : EnumFacing.VALUES) {
            next.setPos(pos.getX() + side.getXOffset(), pos.getY() + side.getYOffset(), pos.getZ() + side.getZOffset());
            if (!world.isBlockLoaded(next)) {
                continue;
            }
            IBlockState there = world.getBlockState(next);
            IBlockState liquid = LiquidStates.of(there);
            if (liquid == null || !LiquidStates.isSameLiquid(kept.getBlock(), liquid) || LiquidStates.isSource(liquid)) {
                continue;
            }
            BlockPos at = next.toImmutable();
            if (there.getBlock() instanceof BlockStaticLiquid) {
                there.neighborChanged(world, at, state.getBlock(), pos);
            } else {
                world.scheduleUpdate(at, there.getBlock(), there.getBlock().tickRate(world));
            }
        }
    }

    /**
     * The store {@code World.setBlockState} will write beside: on a server, the chunk it is about to get (loading or
     * generating it, as vanilla does a few instructions later), unless vanilla refuses the position first; on a client,
     * only a loaded chunk (an unloaded one is the empty chunk, which keeps nothing).
     */
    @Nullable
    private static ChunkWater setStore(World world, BlockPos pos) {
        if (world.isRemote) {
            return BuiltinWater.store(world, pos);
        }
        if (world.isOutsideBuildHeight(pos) || world.getWorldInfo().getTerrainType() == WorldType.DEBUG_ALL_BLOCK_STATES) {
            return null;
        }
        return WaterStore.of(world.getChunk(pos));
    }

    /** Water a captured placement took from a block this tick, given back if Forge restores the block. */
    private static final List<Pending> SNAPSHOT_DRY = new ArrayList<Pending>();
    private static volatile int snapshotCount;

    @Nullable
    private static IBlockState takeSnapshot(World world, BlockPos pos) {
        synchronized (SNAPSHOT_DRY) {
            for (int i = 0; i < SNAPSHOT_DRY.size(); i++) {
                Pending p = SNAPSHOT_DRY.get(i);
                if (p.world == world && p.pos.equals(pos)) {
                    SNAPSHOT_DRY.remove(i);
                    snapshotCount = SNAPSHOT_DRY.size();
                    return p.liquid;
                }
            }
            return null;
        }
    }

    private static void pend(World world, BlockPos pos, @Nullable IBlockState before, @Nullable IBlockState liquid, int flags) {
        synchronized (PENDING) {
            PENDING.add(new Pending(world, pos.toImmutable(), before, liquid, flags));
            pendingCount = PENDING.size();
        }
    }

    /** Every return of {@code World.setBlockState}: tells clients and the block, once the block is in place. */
    public static void afterSet(World world, BlockPos pos) {
        if (pendingCount == 0) {
            return;
        }
        List<Pending> run = null;
        synchronized (PENDING) {
            for (int i = 0; i < PENDING.size(); i++) {
                Pending p = PENDING.get(i);
                if (p.world == world && p.pos.equals(pos)) {
                    if (run == null) {
                        run = new ArrayList<Pending>(1);
                    }
                    run.add(p);
                    PENDING.remove(i--);
                }
            }
            pendingCount = PENDING.size();
        }
        if (run != null) {
            for (Pending p : run) {
                done(p);
            }
        }
    }

    /** Runs whatever a failed or interrupted {@code setBlockState} left behind (end of each world tick). */
    static void flush(World world) {
        if (snapshotCount > 0) {
            synchronized (SNAPSHOT_DRY) {
                SNAPSHOT_DRY.removeIf(p -> p.world == world);
                snapshotCount = SNAPSHOT_DRY.size();
            }
        }
        if (carriedCount > 0 && !world.isRemote) {
            expireCarried(world, false);
        }
        if (pendingCount == 0) {
            return;
        }
        List<Pending> run = new ArrayList<Pending>();
        synchronized (PENDING) {
            for (int i = 0; i < PENDING.size(); i++) {
                if (PENDING.get(i).world == world) {
                    run.add(PENDING.remove(i--));
                }
            }
            pendingCount = PENDING.size();
        }
        for (Pending p : run) {
            done(p);
        }
    }

    private static void done(Pending p) {
        World world = p.world;
        if (!world.isRemote) {
            WaterNetwork.sendChange(world, p.pos, p.liquid);
            if (!world.isAreaLoaded(p.pos, 17, false)) {
                // setBlockState's own light check was skipped (area not loaded, as while chunks generate), and kept
                // water can change the block's light (a sea pickle glows only with it): check it once the area is in.
                LateLight.later(world, p.pos);
            }
        } else {
            world.markBlockRangeForRenderUpdate(p.pos, p.pos);
        }
        BuiltinWater.tellBlock(world, p.pos, p.before, p.liquid);
        if (p.liquid != null && (p.flags & 1) != 0 && !world.isRemote) {
            WaterTicks.schedule(world, p.pos);
        }
    }

    // ---- P116: flow; P117: light ----

    /** P116 head: 1 (blocked) when water flows at a block that can hold water, else -1 (vanilla decides). */
    public static int blocksFlow(Block liquid, IBlockState state) {
        return BuiltinWater.active() && liquid.getDefaultState().getMaterial() == Material.WATER && Holders.holds(state.getBlock()) ? 1 : -1;
    }

    /** Water's own light opacity (3 in 1.12.2; 1 when a backport sets today's). */
    private static int waterOpacity() {
        return WATER.getLightOpacity();
    }

    /** P117, the light engine's {@code state.getLightOpacity(world, pos)}: at least the liquid's where the block keeps one. */
    public static int lightOpacity(IBlockState state, IBlockAccess access, BlockPos pos) {
        int opacity = state.getLightOpacity(access, pos);
        if (!BuiltinWater.active() || !Holders.holds(state.getBlock())) {
            return opacity;
        }
        if (ChunkWater.anyLiquidKept()) {
            IBlockState kept = WaterStore.get(access, pos);
            return kept == null ? opacity : Math.max(opacity, kept.getLightOpacity());
        }
        int water = waterOpacity();
        return opacity < water && WaterStore.has(access, pos) ? water : opacity;
    }

    /** P117b, {@code Chunk.getBlockLightOpacity(x, y, z)} (x, z inside the chunk): as {@link #opacity}. */
    public static int chunkOpacity(int opacity, Chunk chunk, int x, int y, int z) {
        if (!BuiltinWater.active() || opacity >= waterOpacity() && !ChunkWater.anyLiquidKept()) {
            return opacity;
        }
        // The light engine walks one chunk's column at a time: the last chunk's store, without its capability lookup.
        Object[] hit = chunkWater;
        ChunkWater store;
        if (hit[0] == chunk) {
            store = (ChunkWater) hit[1];
        } else {
            store = WaterStore.of(chunk);
            chunkWater = new Object[] {chunk, store};
        }
        if (store == null || store.isDry()) {
            return opacity;
        }
        int liquid = 0;
        if (store.has((chunk.x << 4) + x, y, (chunk.z << 4) + z)) {
            liquid = waterOpacity();
        } else if (store.liquidCount() > 0) {
            IBlockState kept = store.get(new BlockPos((chunk.x << 4) + x, y, (chunk.z << 4) + z));
            liquid = kept == null ? 0 : kept.getLightOpacity();
        }
        return liquid > opacity && Holders.holds(chunk.getBlockState(x, y, z).getBlock()) ? liquid : opacity;
    }

    // ---- P115: pathfinding ----

    /**
     * P115, mob pathfinding's block reads: a block with no collision box that keeps water (kelp, seagrass, an open
     * sign) reads as water, so fish swim through it and land mobs treat it as water. A solid one (a waterlogged
     * fence or stairs) stays itself, as 26.3's evaluators also check whether the block can be passed.
     */
    public static IBlockState pathView(IBlockAccess access, BlockPos pos) {
        IBlockState state = access.getBlockState(pos);
        if (!BuiltinWater.active() || state.getMaterial() == Material.WATER || !Holders.holds(state.getBlock())) {
            return state;
        }
        IBlockState kept = pathLiquid(access, pos);
        return kept != null && state.getCollisionBoundingBox(access, pos) == Block.NULL_AABB ? kept : state;
    }

    private static final Object[] NO_PATH_WORLD = new Object[2];
    private static final Object[] NO_CHUNK_WATER = new Object[2];

    /** The last block access a path search read through and its world (a search reads one ChunkCache many times). */
    private static volatile Object[] pathWorld = NO_PATH_WORLD;

    /** The last chunk {@link #chunkOpacity} read and its store. */
    private static volatile Object[] chunkWater = NO_CHUNK_WATER;

    /** {@link WaterStore#get}, finding the access's world once per access rather than by reflection for each read. */
    @Nullable
    private static IBlockState pathLiquid(IBlockAccess access, BlockPos pos) {
        World world;
        if (access instanceof World) {
            world = (World) access;
        } else {
            Object[] hit = pathWorld;
            if (hit[0] == access) {
                world = (World) hit[1];
            } else {
                world = WaterStore.worldOf(access);
                pathWorld = new Object[] {access, world};
            }
        }
        ChunkWater water = world == null ? null : WaterStore.of(world, pos);
        return water == null ? null : water.get(pos);
    }

    // ---- P113: sponges; P114: pistons ----

    private static final BuiltinWater BACKEND = new BuiltinWater();

    /**
     * P113, {@code BlockSponge.absorb}'s {@code setBlockState(pos, air, 2)} where it found water: a block keeping water
     * loses the water and stays (26.3's {@code BucketPickup}); one that needs its water (kelp, seagrass) breaks with its
     * drops, as 26.3's sponge breaks them.
     */
    public static boolean spongeSet(World world, BlockPos pos, IBlockState state, int flags) {
        IBlockState here = world.getBlockState(pos);
        if (waterlogged(world, pos, here)) {
            if (Holders.required(here)) {
                here.getBlock().dropBlockAsItem(world, pos, here, 0);
                return world.setBlockState(pos, state, flags | BuiltinWater.DRY);
            }
            return BACKEND.setWater(world, pos, false, flags);
        }
        return world.setBlockState(pos, state, flags);
    }

    /** The liquid of the block a piston just lifted on this thread, until its moving block is placed. */
    private static final ThreadLocal<IBlockState> CARRYING = new ThreadLocal<IBlockState>();

    /** A liquid on its way with a moving block. */
    private static final class Carried {
        final IBlockState liquid;
        /** The world tick it set out. */
        final long since;

        Carried(IBlockState liquid, long since) {
            this.liquid = liquid;
            this.since = since;
        }
    }

    /** Per world: where a moving block carries a liquid to. */
    private static final Map<World, Map<BlockPos, Carried>> CARRIED =
            new WeakHashMap<World, Map<BlockPos, Carried>>();
    private static volatile int carriedCount;

    /**
     * World ticks a carried water waits for its block to land (a piston's move takes two); past that the move was
     * interrupted (the moving block broken, its chunk unloaded) and the water is gone, as the moving block's would be.
     */
    private static final long CARRY_TICKS = 3;

    /**
     * P114, each {@code setBlockState} of {@code BlockPistonBase.doMove}. A moved block's old position (air, flag 2)
     * with kept water is emptied dry, and its water goes with it: the moving block placed next marks its position, and
     * the block landing there takes the water ({@link #beforeSet}), as 26.3's pistons move a waterlogged state. A block
     * the piston destroys (flag 4) leaves its water, as 26.3's {@code destroyBlock}.
     */
    public static boolean pistonSet(World world, BlockPos pos, IBlockState state, int flags) {
        if (!BuiltinWater.active()) {
            return world.setBlockState(pos, state, flags);
        }
        IBlockState lifted = state.getMaterial() == Material.AIR && flags == 2 ? keptBeside(world, pos) : null;
        if (lifted != null) {
            CARRYING.set(lifted);
            return world.setBlockState(pos, state, flags | BuiltinWater.DRY);
        }
        IBlockState carrying = CARRYING.get();
        if (carrying != null && state.getBlock() == Blocks.PISTON_EXTENSION) {
            CARRYING.remove();
            if (!world.isRemote) {
                synchronized (CARRIED) {
                    CARRIED.computeIfAbsent(world, w -> new HashMap<BlockPos, Carried>())
                            .put(pos.toImmutable(), new Carried(carrying, world.getTotalWorldTime()));
                    carriedCount = countCarried();
                }
            }
        }
        return world.setBlockState(pos, state, flags);
    }

    @Nullable
    private static IBlockState takeCarried(World world, BlockPos pos) {
        synchronized (CARRIED) {
            Map<BlockPos, Carried> map = CARRIED.get(world);
            Carried carried = map == null ? null : map.remove(pos);
            if (carried == null) {
                return null;
            }
            carriedCount = countCarried();
            return world.getTotalWorldTime() - carried.since <= CARRY_TICKS ? carried.liquid : null;
        }
    }

    /** Drops the world's carried water older than {@link #CARRY_TICKS}, or all of it ({@code all}: the world unloads). */
    private static void expireCarried(World world, boolean all) {
        synchronized (CARRIED) {
            Map<BlockPos, Carried> map = CARRIED.get(world);
            if (map == null) {
                return;
            }
            if (all) {
                CARRIED.remove(world);
            } else {
                long now = world.getTotalWorldTime();
                map.values().removeIf(carried -> now - carried.since > CARRY_TICKS);
                if (map.isEmpty()) {
                    CARRIED.remove(world);
                }
            }
            carriedCount = countCarried();
        }
    }

    /** Held under {@code CARRIED}'s lock. */
    private static int countCarried() {
        int n = 0;
        for (Map<BlockPos, Carried> map : CARRIED.values()) {
            n += map.size();
        }
        return n;
    }

    /** The world unloads: nothing it carried or left pending lands anywhere. */
    static void unload(World world) {
        WaterNetwork.unload(world);
        if (carriedCount > 0) {
            expireCarried(world, true);
        }
        pathWorld = NO_PATH_WORLD;
        chunkWater = NO_CHUNK_WATER;
    }

    // ---- P108: Forge's Block water questions (entities, boats, the camera) ----

    /** @return the liquid a holder keeps there, or null (also for a block that holds none) */
    @Nullable
    private static IBlockState keptBy(Block self, IBlockAccess world, BlockPos pos) {
        return BuiltinWater.active() && Holders.holds(self) ? BuiltinWater.liquid(world, pos) : null;
    }

    /** Head of {@code Block.isEntityInsideMaterial}: swimming, water pushing, drowning (testingHead). */
    public static Boolean entityInside(Block self, IBlockAccess world, BlockPos pos, Material material, double y, boolean head) {
        IBlockState kept = keptBy(self, world, pos);
        if (kept == null || kept.getMaterial() != material) {
            return null;
        }
        if (head) {
            // ForgeHooks.isInsideOfMaterial for a source: eyes below the top of the block.
            return y < pos.getY() + (kept == WATER ? 1.0 : LiquidFlow.height(world, pos, kept)) ? Boolean.TRUE : Boolean.FALSE;
        }
        return y >= pos.getY() + LiquidFlow.height(world, pos, kept) ? Boolean.TRUE : Boolean.FALSE;
    }

    /** Head of {@code Block.isAABBInsideMaterial}: {@code World.isMaterialInBB}, boats. */
    public static Boolean boxInside(Block self, World world, BlockPos pos, AxisAlignedBB box, Material material) {
        IBlockState kept = keptBy(self, world, pos);
        if (kept == null || kept.getMaterial() != material) {
            return null;
        }
        // Low lava in a block burns what reaches down to it, not what stands on the block.
        return kept == WATER || box.minY < pos.getY() + LiquidFlow.height(world, pos, kept) ? Boolean.TRUE : Boolean.FALSE;
    }

    /** Head of {@code Block.isAABBInsideLiquid}: {@code World.containsAnyLiquid}. */
    public static Boolean boxInsideLiquid(Block self, World world, BlockPos pos, AxisAlignedBB box) {
        return keptBy(self, world, pos) == null ? null : Boolean.TRUE;
    }

    /** Head of {@code Block.getBlockLiquidHeight}: how high a boat floats. */
    public static Float liquidHeight(Block self, World world, BlockPos pos, Material material) {
        IBlockState kept = keptBy(self, world, pos);
        return kept == null || kept.getMaterial() != material ? null : (Float) LiquidFlow.height(world, pos, kept);
    }

    /** Head of {@code Block.modifyAcceleration}: the liquid's push, as it pushes anywhere else. */
    public static Vec3d acceleration(Block self, World world, BlockPos pos, Entity entity, Vec3d motion) {
        IBlockState kept = keptBy(self, world, pos);
        return kept == null ? null : kept.getBlock().modifyAcceleration(world, pos, entity, motion);
    }

    /** Head of {@code Block.getStateAtViewpoint}: the camera under a kept liquid's surface sees the liquid (fog, overlay). */
    public static IBlockState viewpoint(Block self, IBlockState state, IBlockAccess world, BlockPos pos, Vec3d viewpoint) {
        IBlockState kept = keptBy(self, world, pos);
        return kept != null && viewpoint.y < pos.getY() + LiquidFlow.height(world, pos, kept) ? kept : null;
    }

    // ---- P109: canRenderInLayer (client; here so the patched Block names no client class) ----

    /** Set while asking a block's own answer. */
    static final ThreadLocal<boolean[]> OWN = ThreadLocal.withInitial(() -> new boolean[1]);

    /**
     * Head of every {@code canRenderInLayer(IBlockState, BlockRenderLayer)}: a block that can hold water is also drawn
     * in the layers of the liquids it may keep, where they are drawn ({@code client.WaterRender}).
     *
     * @return 1 to answer true, -1 to ask the block itself
     */
    public static int extraLayer(Object self, IBlockState state, BlockRenderLayer layer) {
        if (layer != BlockRenderLayer.TRANSLUCENT && (liquidLayers >> layer.ordinal() & 1) == 0 || !BuiltinWater.active() || !(self instanceof Block)
                || !Holders.holds((Block) self)) {
            return -1;
        }
        boolean[] own = OWN.get();
        return own[0] ? -1 : 1;
    }

    /** Client: the layers any liquid kept so far is drawn in, a bit for each; water's translucent one is always asked for. */
    private static volatile int liquidLayers;

    /** Client: a block keeps this liquid now, so every block that can hold one is asked for in its layers too. */
    public static void drawsIn(@Nullable IBlockState liquid) {
        if (liquid == null || liquid == WATER) {
            return;
        }
        for (BlockRenderLayer layer : BlockRenderLayer.values()) {
            if (liquid.getBlock().canRenderInLayer(liquid, layer)) {
                liquidLayers |= 1 << layer.ordinal();
            }
        }
    }

    /** @return the block's own answer for this layer, without {@link #extraLayer} */
    public static boolean ownLayer(IBlockState state, BlockRenderLayer layer) {
        boolean[] own = OWN.get();
        boolean was = own[0];
        own[0] = true;
        try {
            return state.getBlock().canRenderInLayer(state, layer);
        } finally {
            own[0] = was;
        }
    }
}
