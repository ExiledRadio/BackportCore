package com.exiledradio.backportcore.light;

import com.exiledradio.backportcore.waterlog.builtin.WaterHooks;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Light checks 1.12.2 skipped. {@code World.checkLightFor} does nothing unless the 17 blocks around the position are
 * all loaded, which they often are not while chunks generate, so a block that starts to glow then (a sea pickle that
 * takes its water) lights nothing around it until something nearby changes: hard-edged bright and dark patches. A
 * skipped check waits here and runs once its area is loaded, at most 256 a tick; one whose own chunk unloads is
 * dropped (its light is worked out again when it next generates or changes).
 *
 * <p>A light source's check alone is not enough. While it waited, another check nearby (a block placed by the next
 * chunk's decoration) can have reached the source and lit it, spreading its light only as far as that check's own
 * range (15 to 17 blocks from where it started). The source's light is then right, so its own check finds nothing to
 * do, and the light stays cut off along a straight diagonal edge: under water, where 1.12.2 never rechecks a water
 * block, for good. So a waiting light source also spreads its light through every block it reaches ({@link
 * #spread}), raising any that are darker; at most 32 sources a tick.
 */
public final class LateLight {

    private static final Map<World, LinkedHashSet<BlockPos>> WAITING = new WeakHashMap<World, LinkedHashSet<BlockPos>>();
    private static final int PER_TICK = 256;
    private static final int MAX = 65536;
    private static final int SPREADS_PER_TICK = 32;

    private LateLight() {
    }

    /** Server: check the light at the position once its area is loaded. */
    public static void later(World world, BlockPos pos) {
        if (world.isRemote) {
            return;
        }
        if (LightEngine.active()) {
            // The engine keeps a check until its chunks are loaded, and its fill has no range limit.
            world.checkLight(pos);
            return;
        }
        synchronized (WAITING) {
            LinkedHashSet<BlockPos> set = WAITING.computeIfAbsent(world, w -> new LinkedHashSet<BlockPos>());
            if (set.size() < MAX) {
                set.add(pos.toImmutable());
            }
        }
    }

    /** Server: {@link #later} if a light check at the position now would be skipped. */
    public static void laterIfSkipped(World world, BlockPos pos) {
        if (!world.isRemote && !LightEngine.active() && !world.isAreaLoaded(pos, 17, false)) {
            later(world, pos);
        }
    }

    private static boolean emits(World world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        return state.getLightValue(world, pos) > 0;
    }

    /**
     * The block light of the source at the position, carried to every block it reaches as {@code World.checkLightFor}
     * would from an unlit world (each block: its brighter neighbor's light less its own opacity, at least 1; none
     * through a block of opacity 15). A block already as bright is passed through, not stopped at; a darker one is
     * raised. Never lowers light. Server, area loaded.
     */
    static void spread(World world, BlockPos src) {
        IBlockState state = world.getBlockState(src);
        int emit = state.getLightValue(world, src);
        if (emit <= 1) {
            return;
        }
        int r = emit - 1;
        int size = 2 * r + 1;
        byte[] best = new byte[size * size * size];
        IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
        int center = (r * size + r) * size + r;
        best[center] = (byte) emit;
        queue.enqueue(center);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty()) {
            int i = queue.dequeueInt();
            int v = best[i];
            int dx = i / (size * size) - r;
            int dy = i / size % size - r;
            int dz = i % size - r;
            for (EnumFacing f : EnumFacing.values()) {
                int nx = dx + f.getXOffset();
                int ny = dy + f.getYOffset();
                int nz = dz + f.getZOffset();
                if (Math.abs(nx) > r || Math.abs(ny) > r || Math.abs(nz) > r) {
                    continue;
                }
                int n = ((nx + r) * size + (ny + r)) * size + (nz + r);
                if (v - 1 <= best[n]) {
                    continue;
                }
                at.setPos(src.getX() + nx, src.getY() + ny, src.getZ() + nz);
                if (world.isOutsideBuildHeight(at) || !world.isBlockLoaded(at)) {
                    continue;
                }
                IBlockState there = world.getBlockState(at);
                int opacity = Math.max(1, WaterHooks.lightOpacity(there, world, at));
                int light = v - opacity;
                if (opacity >= 15 || light <= best[n]) {
                    continue;
                }
                best[n] = (byte) light;
                if (light > world.getLightFor(EnumSkyBlock.BLOCK, at)) {
                    world.setLightFor(EnumSkyBlock.BLOCK, at, light);
                }
                if (light > 1) {
                    queue.enqueue(n);
                }
            }
        }
    }

    public static final class Events {
        @SubscribeEvent
        public void worldTick(TickEvent.WorldTickEvent event) {
            if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
                return;
            }
            World world = event.world;
            List<BlockPos> due = null;
            int sources = 0;
            synchronized (WAITING) {
                LinkedHashSet<BlockPos> set = WAITING.get(world);
                if (set == null || set.isEmpty()) {
                    return;
                }
                for (Iterator<BlockPos> it = set.iterator(); it.hasNext(); ) {
                    BlockPos p = it.next();
                    if (!world.isBlockLoaded(p)) {
                        it.remove();
                    } else if (world.isAreaLoaded(p, 17, false)) {
                        if (emits(world, p) && ++sources > SPREADS_PER_TICK) {
                            continue;
                        }
                        if (due == null) {
                            due = new ArrayList<BlockPos>();
                        }
                        due.add(p);
                        it.remove();
                        if (due.size() >= PER_TICK) {
                            break;
                        }
                    }
                }
            }
            if (due != null) {
                for (BlockPos p : due) {
                    world.checkLight(p);
                    spread(world, p);
                }
            }
        }

        /**
         * Sky light under water reaches a cell under an overhang (sand or stone over a pocket of the sea floor) only
         * sideways. 1.12.2 spreads sky light sideways only where the heightmap steps, and water keeps the heightmap at
         * its surface, so the pocket stays dark (26.3's light engine lights it from the water beside it). Once a chunk
         * is decorated, the top water cell under each such overhang gets a sky light check, which spreads into the rest.
         */
        @SubscribeEvent
        public void populated(net.minecraftforge.event.terraingen.PopulateChunkEvent.Post event) {
            World world = event.getWorld();
            if (world.isRemote || !world.provider.hasSkyLight()) {
                return;
            }
            net.minecraft.world.chunk.Chunk chunk = world.getChunk(event.getChunkX(), event.getChunkZ());
            int baseX = chunk.x << 4;
            int baseZ = chunk.z << 4;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int y = chunk.getHeightValue(x, z) - 1;
                    if (y <= 0 || chunk.getBlockState(x, y, z).getMaterial() != net.minecraft.block.material.Material.WATER) {
                        continue;
                    }
                    while (y > 0 && chunk.getBlockState(x, y, z).getMaterial() == net.minecraft.block.material.Material.WATER) {
                        y--;
                    }
                    for (int d = 1; d <= 8 && y - d > 0; d++) {
                        if (chunk.getBlockState(x, y - d, z).getMaterial() == net.minecraft.block.material.Material.WATER) {
                            later(world, new BlockPos(baseX + x, y - d, baseZ + z));
                            break;
                        }
                    }
                }
            }
        }

        @SubscribeEvent
        public void unload(WorldEvent.Unload event) {
            synchronized (WAITING) {
                WAITING.remove(event.getWorld());
            }
        }
    }
}
