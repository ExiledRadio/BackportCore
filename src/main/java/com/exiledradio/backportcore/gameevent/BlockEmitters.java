package com.exiledradio.backportcore.gameevent;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.util.NearStates;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.BlockPistonBase;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.monster.EntitySnowman;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.event.world.NoteBlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Game events of blocks: placed and broken by players and mobs, pistons, note blocks, explosions and buckets. {@link GameEventEmitters} lists them all.
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class BlockEmitters {

    /** Per world: blocks a Forge place or break event covered this tick (a right-clicked block swapped otherwise is a block change). */
    private static final Map<World, Set<BlockPos>> HANDLED = Collections.synchronizedMap(new WeakHashMap<World, Set<BlockPos>>());
    /** Pistons that moved this tick. */
    private static final Set<BlockPos> PISTONS = new HashSet<BlockPos>();

    private BlockEmitters() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void place(BlockEvent.PlaceEvent event) {
        if (!event.isCanceled() && !changedInPlace(event)) {
            handled(event.getWorld(), event.getPos());
            if (event instanceof BlockEvent.MultiPlaceEvent) {
                for (BlockSnapshot snap : ((BlockEvent.MultiPlaceEvent) event).getReplacedBlockSnapshots()) {
                    handled(event.getWorld(), snap.getPos());
                }
            }
            GameEvents.emit(event.getWorld(), GameEvent.BLOCK_PLACE, event.getPos(), GameEventContext.of(event.getPlayer(), event.getPlacedBlock()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if (!event.isCanceled()) {
            handled(event.getWorld(), event.getPos());
            GameEvents.emit(event.getWorld(), GameEvent.BLOCK_DESTROY, event.getPos(), GameEventContext.of(event.getPlayer(), event.getState()));
        }
    }

    /**
     * Pistons (Forge 14.23.5.2847 has no piston event): a piston base whose own state change notifies its
     * neighbors with {@code extended=true} has extended; a block next to a retracted piston that faces it
     * changing (the head going) means it contracted. Each piston once per tick.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void neighborNotify(BlockEvent.NeighborNotifyEvent event) {
        World world = event.getWorld();
        if (world.isRemote || event.isCanceled()) {
            return;
        }
        BlockPos pos = event.getPos();
        IBlockState state = event.getState();
        if (GameEvents.active() && !wasHandled(world, pos)) {
            mobPlaced(world, pos, state);
        }
        if (state.getBlock() instanceof BlockPistonBase) {
            if (state.getValue(BlockPistonBase.EXTENDED) && PISTONS.add(pos.toImmutable())) {
                GameEvents.emit(world, GameEvent.PISTON_EXTEND, pos, GameEventContext.NONE);
            }
            return;
        }
        Chunk chunk = NearStates.chunk(world, pos);
        for (EnumFacing f : EnumFacing.values()) {
            BlockPos base = pos.offset(f);
            IBlockState s = NearStates.state(world, chunk, base);
            if (s.getBlock() instanceof BlockPistonBase && s.getValue(BlockDirectional.FACING) == f.getOpposite()
                    && !s.getValue(BlockPistonBase.EXTENDED) && PISTONS.add(base.toImmutable())) {
                GameEvents.emit(world, GameEvent.PISTON_CONTRACT, base, GameEventContext.NONE);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void note(NoteBlockEvent.Play event) {
        if (!event.isCanceled()) {
            GameEvents.emit(event.getWorld(), GameEvent.NOTE_BLOCK_PLAY, event.getPos(), GameEventContext.NONE);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void explode(ExplosionEvent.Detonate event) {
        Vec3d p = event.getExplosion().getPosition();
        GameEvents.emit(event.getWorld(), GameEvent.EXPLODE, p, GameEventContext.of(event.getExplosion().getExplosivePlacedBy()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void bucket(FillBucketEvent event) {
        RayTraceResult hit = event.getTarget();
        if (event.isCanceled() || hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK || event.getWorld().isRemote) {
            return;
        }
        boolean empty = event.getEmptyBucket().getItem() == Items.BUCKET;
        BlockPos pos = empty ? hit.getBlockPos() : hit.getBlockPos().offset(hit.sideHit);
        GameEvents.emit(event.getWorld(), empty ? GameEvent.FLUID_PICKUP : GameEvent.FLUID_PLACE, pos, GameEventContext.of(event.getEntityPlayer()));
    }

    /**
     * Forge fires a place event for every block an item's {@code onItemUse} sets (it captures them), so a hoe, a
     * shovel, bone meal or a disc going into a jukebox "places" the block it changed. Vanilla's items post a block
     * change or nothing there, so such an event is left to the right-click comparison: an item that is not a block,
     * whose first block replaced a solid one in place.
     */
    private static boolean changedInPlace(BlockEvent.PlaceEvent event) {
        EntityPlayer p = event.getPlayer();
        if (p == null || event.getHand() == null || p.getHeldItem(event.getHand()).getItem() instanceof ItemBlock) {
            return false;
        }
        Material replaced = event.getBlockSnapshot().getReplacedBlock().getMaterial();
        return replaced != Material.AIR && !replaced.isLiquid() && !replaced.isReplaceable();
    }

    /** A block whose game event is posted: the end-of-tick comparison of right-clicked blocks posts nothing there. */
    static void handled(World world, BlockPos pos) {
        if (world.isRemote) {
            return;
        }
        Set<BlockPos> set = HANDLED.get(world);
        if (set == null) {
            set = new HashSet<BlockPos>();
            HANDLED.put(world, set);
        }
        set.add(pos.toImmutable());
    }

    static boolean wasHandled(World world, BlockPos pos) {
        Set<BlockPos> set = HANDLED.get(world);
        return set != null && set.contains(pos);
    }

    /**
     * Blocks mobs place, seen as the block notifies its neighbors (no player placed it this tick): 1.19's
     * {@code SnowGolem.aiStep} and {@code HarvestFarmland} post block_place with the mob as the source, for a snow
     * golem's trail and a villager's planted crop.
     */
    private static void mobPlaced(World world, BlockPos pos, IBlockState state) {
        Block block = state.getBlock();
        AxisAlignedBB near = new AxisAlignedBB(pos).grow(1.0D);
        if (block == Blocks.SNOW_LAYER) {
            for (EntitySnowman golem : world.getEntitiesWithinAABB(EntitySnowman.class, near)) {
                if (trailsAt(golem, pos)) {
                    GameEvents.emit(world, GameEvent.BLOCK_PLACE, pos, GameEventContext.of(golem, state));
                    return;
                }
            }
        } else if (block instanceof BlockCrops && state == block.getDefaultState()) {
            List<EntityVillager> villagers = world.getEntitiesWithinAABB(EntityVillager.class, near);
            if (!villagers.isEmpty()) {
                GameEvents.emit(world, GameEvent.BLOCK_PLACE, pos, GameEventContext.of(villagers.get(0), state));
            }
        }
    }

    /** @return true if this is one of the four blocks 1.12.2's {@code EntitySnowman.onLivingUpdate} covers in snow */
    private static boolean trailsAt(EntitySnowman golem, BlockPos pos) {
        for (int l = 0; l < 4; ++l) {
            int x = MathHelper.floor(golem.posX + (double) ((float) (l % 2 * 2 - 1) * 0.25F));
            int y = MathHelper.floor(golem.posY);
            int z = MathHelper.floor(golem.posZ + (double) ((float) (l / 2 % 2 * 2 - 1) * 0.25F));
            if (pos.getX() == x && pos.getY() == y && pos.getZ() == z) {
                return true;
            }
        }
        return false;
    }

    /** The tick ends: a piston may move again. */
    static void forgetPistons() {
        PISTONS.clear();
    }

    /** The tick's clicks are settled: what was posted about their blocks no longer matters. */
    static void forgetHandled() {
        HANDLED.clear();
    }
}
