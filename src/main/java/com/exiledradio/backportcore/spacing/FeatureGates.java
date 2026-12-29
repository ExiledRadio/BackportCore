package com.exiledradio.backportcore.spacing;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.asm.FeatureGateTargets;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

/**
 * Gates single {@code WorldGenerator} features of other mods, for a mod whose one world generator builds many
 * structures (Ice and Fire's roosts, caves and islands). Patch P130 wraps each target class's
 * {@code generate(World, Random, BlockPos)}: while a chunk is populated, in a managed dimension of a save with spacing
 * on, the feature builds only in its set's starts (the chunk of the position it is given), and the outcome is logged.
 * Elsewhere, and outside population (a myrmex queen founding a hive), it runs as the mod has it.
 *
 * <p>Name the classes with {@link #target} before they load: in a mod's constructor. A class already loaded is left as
 * it is, with one log line at load complete.
 *
 * @since 1.8.0
 */
public final class FeatureGates {

    private static volatile Map<String, SpacedSet> byClass = Collections.emptyMap();
    private static final ThreadLocal<ArrayDeque<Object[]>> RUNNING = ThreadLocal.withInitial(ArrayDeque::new);

    private FeatureGates() {
    }

    /** Names {@code WorldGenerator} classes to patch. Call in a mod's constructor, before the classes load. */
    public static void target(String... classNames) {
        for (String c : classNames) {
            FeatureGateTargets.add(c);
        }
    }

    /** From {@link StructureSpacing#load}: which set each class belongs to. */
    static void load(List<SpacedSet> sets) {
        Map<String, SpacedSet> map = new HashMap<String, SpacedSet>();
        for (SpacedSet s : sets) {
            for (String c : s.features) {
                map.put(c, s);
                if (!FeatureGateTargets.wasPatched(c)) {
                    BackportCore.LOGGER.warn("Structure spacing: {} of {} is not gated: not installed, not named with FeatureGates.target "
                            + "before it loaded, or not loaded yet.", c, s.id);
                }
            }
        }
        byClass = map;
    }

    /** P130, first in a gated {@code generate}: false skips the feature. */
    public static boolean begin(Object feature, World world, BlockPos pos) {
        SpacedSet set = null;
        if (!world.isRemote && populating()) {
            for (Class<?> c = feature.getClass(); c != null && set == null; c = c.getSuperclass()) {
                set = byClass.get(c.getName());
            }
        }
        if (set != null && StructureSpacing.BASELINE && set.dimensions.contains(world.provider.getDimension())) {
            // Logged where the mod builds it, at the chunk of the position it was given.
            int cx = pos.getX() >> 4;
            int cz = pos.getZ() >> 4;
            RUNNING.get().push(new Object[]{feature, set, world, cx, cz, Watch.begin(world.getChunkProvider(), cx, cz)});
            return true;
        }
        if (set != null && (!set.dimensions.contains(world.provider.getDimension()) || !StructureSpacing.enabled(world))) {
            set = null;
        }
        if (set == null) {
            RUNNING.get().push(new Object[]{feature, null});
            return true;
        }
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        if (!StructureSpacing.isStart(world, set, cx, cz)) {
            return false;
        }
        RUNNING.get().push(new Object[]{feature, set, world, cx, cz, Watch.begin(world.getChunkProvider(), cx, cz)});
        return true;
    }

    /** P130, after the original {@code generate} returns. */
    public static boolean end(boolean result, Object feature) {
        Object[] e = pop(feature);
        if (e != null && e[1] != null) {
            boolean built = ((Watch) e[5]).end();
            SpawnLog.of((World) e[2]).record(((SpacedSet) e[1]).id, (Integer) e[3], (Integer) e[4], built);
        }
        return result;
    }

    /** P130, when the original throws: the watch is closed and the throwable goes on. */
    public static Throwable fail(Throwable t, Object feature) {
        Object[] e = pop(feature);
        if (e != null && e[1] != null) {
            ((Watch) e[5]).end();
        }
        return t;
    }

    @Nullable
    private static Field populating;
    private static boolean populatingMissing;

    /** Forge's {@code Chunk.populating}, set while a chunk is populated; true when it cannot be read. */
    private static boolean populating() {
        if (populatingMissing) {
            return true;
        }
        try {
            if (populating == null) {
                Field f = Chunk.class.getDeclaredField("populating");
                f.setAccessible(true);
                populating = f;
            }
            return populating.get(null) != null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            populatingMissing = true;
            BackportCore.LOGGER.warn("Structure spacing: Chunk.populating is missing; features are gated outside population too.");
            return true;
        }
    }

    private static Object[] pop(Object feature) {
        ArrayDeque<Object[]> stack = RUNNING.get();
        while (!stack.isEmpty()) {
            Object[] e = stack.pop();
            if (e[0] == feature) {
                return e;
            }
        }
        return null;
    }
}
