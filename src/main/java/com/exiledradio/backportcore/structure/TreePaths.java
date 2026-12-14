package com.exiledradio.backportcore.structure;

import net.minecraft.block.BlockHugeMushroom;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A structure's dirt paths under the trees that grew after it. Today a grown tree gives the blocks around it their shape
 * ({@code TreeFeature.place}, {@code StructureTemplate.updateShapeAtEdge}): a dirt path right under one of its leaves or
 * logs schedules a tick, which makes it dirt when the chunk starts ticking. A path under leaves that were there before
 * it, or under a building, stays; so does one under a huge mushroom, which updates nothing.
 *
 * <p>1.12.2's trees update nothing, so here the paths under leaves and logs are noted before a chunk's trees and looked
 * at again after them. A generator that grows its own trees ahead of the populate (Caves &amp; Cliffs Backport's) does
 * this itself. Only chunks being populated are looked at, and only where a structure is.
 *
 * @since 1.9.0
 */
public final class TreePaths {

    /** How far below a tree's top its lowest leaves can be. */
    private static final int DEEP = 48;

    private static final class Before {
        final World world;
        final long chunk;
        final Set<BlockPos> covered;

        Before(World world, long chunk, Set<BlockPos> covered) {
            this.world = world;
            this.chunk = chunk;
            this.covered = covered;
        }
    }

    /** The chunks this thread is populating: one's populate can run inside another's. */
    private static final ThreadLocal<Deque<Before>> POPULATING = ThreadLocal.withInitial(ArrayDeque::new);
    /** The chunks other mods' code put paths in, since the world was loaded. */
    private static final Map<World, Set<Long>> PLACED = new ConcurrentHashMap<World, Set<Long>>();

    private TreePaths() {
    }

    /** Tells Core that a structure of another mod put paths into a chunk, for the trees that grow there later. */
    public static void placed(World world, int chunkX, int chunkZ) {
        PLACED.computeIfAbsent(world, w -> Collections.newSetFromMap(new ConcurrentHashMap<Long, Boolean>()))
                .add(ChunkPos.asLong(chunkX, chunkZ));
    }

    /** @return true for a block of a tree that makes the path below it dirt */
    public static boolean tree(IBlockState state) {
        Material m = state.getMaterial();
        return m == Material.LEAVES || m == Material.WOOD && !(state.getBlock() instanceof BlockHugeMushroom)
                && state.isFullCube();
    }

    /** Makes a path dirt, with no block updates: those would turn the covered path next to it, and so on. */
    public static void turn(World world, BlockPos path) {
        if (world instanceof DecorationRegion) {
            ((DecorationRegion) world).target().treeOverPath(path.getX(), path.getY(), path.getZ());
        } else {
            world.setBlockState(path, Blocks.DIRT.getDefaultState(), 2 | 16);
        }
    }

    /** Grows a tree (or whatever else the code places) near a position; the paths it covers become dirt. */
    public static void during(World world, BlockPos pos, Runnable grow) {
        Set<BlockPos> before = near(world, pos);
        grow.run();
        Set<BlockPos> after = near(world, pos);
        after.removeAll(before);
        for (BlockPos p : after) {
            turn(world, p);
        }
    }

    private static Set<BlockPos> near(World world, BlockPos pos) {
        Set<BlockPos> out = new HashSet<BlockPos>();
        for (int x = pos.getX() - 8; x <= pos.getX() + 8; x++) {
            for (int z = pos.getZ() - 8; z <= pos.getZ() + 8; z++) {
                boolean there = world instanceof DecorationRegion ? ((DecorationRegion) world).target().readable(x, z)
                        : world.isBlockLoaded(new BlockPos(x, 0, z), false);
                if (there) {
                    column(world, x, pos.getY() + 32, z, out);
                }
            }
        }
        return out;
    }

    /** Adds the column's path if only a tree is above it, one of its blocks right on the path. */
    private static void column(World world, int x, int top, int z, Set<BlockPos> out) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, top, z);
        boolean under = false;
        for (int y = top; y > top - DEEP; y--) {
            IBlockState state = world.getBlockState(at.setPos(x, y, z));
            if (state.getBlock() == Blocks.GRASS_PATH) {
                if (under) {
                    out.add(at.toImmutable());
                }
                return;
            }
            under = tree(state);
            if (!under && state.getMaterial().blocksMovement()) {
                return;
            }
        }
    }

    // ---- 1.12.2's populate

    private static Set<BlockPos> covered(World world, int cx, int cz) {
        Set<BlockPos> out = new HashSet<BlockPos>();
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                Chunk c = world.getChunkProvider().getLoadedChunk(cx + dx, cz + dz);
                for (int i = 0; c != null && i < 256; i++) {
                    int top = c.getHeightValue(i & 15, i >> 4) - 1;
                    BlockPos at = new BlockPos(c.x << 4 | i & 15, top, c.z << 4 | i >> 4);
                    if (tree(world.getBlockState(at))) {
                        column(world, at.getX(), top, at.getZ(), out);
                    }
                }
            }
        }
        return out;
    }

    /** @return true if a structure with blocks in the populate's four chunks may have put paths there */
    private static boolean structures(WorldServer world, int cx, int cz) {
        Set<Long> placed = PLACED.get(world);
        for (int i = 0; placed != null && i < 4; i++) {
            if (placed.contains(ChunkPos.asLong(cx + (i & 1), cz + (i >> 1)))) {
                return true;
            }
        }
        List<DataStructures.Start> starts = new ArrayList<DataStructures.Start>();
        StructureBoundingBox area = new StructureBoundingBox(cx << 4, cz << 4, (cx << 4) + 31, (cz << 4) + 31);
        for (DataStructures.Generator g : DataStructures.generators(world)) {
            g.startsInPopulate(world, cx, cz, area, starts);
            if (!starts.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Before the first tree of a chunk's populate, its structures built. The first call of a populate counts. */
    static void before(World world, int cx, int cz) {
        if (!(world instanceof WorldServer)) {
            return;
        }
        Deque<Before> stack = POPULATING.get();
        long key = ChunkPos.asLong(cx, cz);
        for (Before b : stack) {
            if (b.world == world && b.chunk == key) {
                return;
            }
        }
        while (stack.size() >= 32) {
            stack.removeLast();
        }
        stack.push(new Before(world, key, structures((WorldServer) world, cx, cz) ? covered(world, cx, cz) : null));
    }

    /** After the chunk's trees. */
    static void after(World world, int cx, int cz) {
        Deque<Before> stack = POPULATING.get();
        long key = ChunkPos.asLong(cx, cz);
        for (Iterator<Before> it = stack.iterator(); it.hasNext(); ) {
            Before b = it.next();
            if (b.world == world && b.chunk == key) {
                it.remove();
                if (b.covered != null) {
                    Set<BlockPos> now = covered(world, cx, cz);
                    now.removeAll(b.covered);
                    for (BlockPos p : now) {
                        turn(world, p);
                    }
                }
                return;
            }
        }
    }

    static void unload(World world) {
        PLACED.remove(world);
        POPULATING.get().removeIf(b -> b.world == world);
    }
}
