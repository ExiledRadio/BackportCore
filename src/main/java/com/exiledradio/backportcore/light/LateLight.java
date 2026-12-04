package com.exiledradio.backportcore.light;

import net.minecraft.util.math.BlockPos;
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
 */
public final class LateLight {

    private static final Map<World, LinkedHashSet<BlockPos>> WAITING = new WeakHashMap<World, LinkedHashSet<BlockPos>>();
    private static final int PER_TICK = 256;
    private static final int MAX = 65536;

    private LateLight() {
    }

    /** Server: check the light at the position once its area is loaded. */
    public static void later(World world, BlockPos pos) {
        if (world.isRemote) {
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
        if (!world.isRemote && !world.isAreaLoaded(pos, 17, false)) {
            later(world, pos);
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
