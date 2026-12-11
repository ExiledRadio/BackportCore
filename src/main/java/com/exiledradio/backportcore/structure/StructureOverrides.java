package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.worldgen.ModernTemples;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeMesa;
import net.minecraft.world.gen.MapGenBase;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;

/**
 * Vanilla structures a data pack replaces or removes (Phase W1): a pack's {@code minecraft:stronghold},
 * {@code minecraft:pillager_outpost}, {@code minecraft:village_plains}, ... made with today's jigsaw replaces the
 * generator that builds that id today, 1.12.2's or a backport's, as it does on later versions. A pack's vanilla
 * structure set that leaves a member out removes it.
 *
 * <h2>Turning the old generator off</h2>
 * Patch P160 wraps every {@code MapGenStructure}'s {@code canSpawnStructureAtCoords} and
 * {@code getNearestStructurePos}, whoever wrote it: a start the old generator would begin is asked
 * {@link #canSpawn}, which says no where the start is of an overridden id and its chunk was generated under the
 * override ({@link ChunkMarks}). Which id a generator's start is comes from its structure name
 * ({@link #name}: 1.12.2's own and Village &amp; Pillage's are built in), or for a {@link ScatteredStructure} from
 * the ids its kind registered with {@link StructureLocate#scattered}. A generator Core cannot name keeps working.
 *
 * <p>{@code getNearestStructurePos} (eyes of ender, {@code /locate Stronghold}) answers with the pack's structure
 * where the generator's ids are overridden, or the nearer of the two where only some are.
 */
public final class StructureOverrides {

    /** What a generator's start in a chunk is, by today's id. */
    @FunctionalInterface
    public interface IdRule {
        /** Asked only of chunks the generator starts one in. Must not generate anything. @return today's id, or null */
        @Nullable
        String idAt(World world, MapGenStructure generator, int chunkX, int chunkZ);
    }

    private static final class Named {
        final Set<String> ids;
        final IdRule rule;

        Named(Set<String> ids, IdRule rule) {
            this.ids = ids;
            this.rule = rule;
        }
    }

    private static final Map<String, Named> NAMES = new LinkedHashMap<String, Named>();
    private static final Set<String> REPLACED = new TreeSet<String>();
    private static final Set<String> REMOVED = new TreeSet<String>();
    private static volatile String[] current = new String[0];
    private static volatile boolean active;
    /** Each generator's rule, or {@link #FREE} for one none of whose ids are overridden. */
    private static final Map<MapGenStructure, Named> RULES = Collections.synchronizedMap(new WeakHashMap<MapGenStructure, Named>());
    private static final Named FREE = new Named(Collections.<String>emptySet(), (w, g, x, z) -> null);
    private static final ThreadLocal<Boolean> ASKING = new ThreadLocal<Boolean>();
    private static final Field WORLD = ReflectionHelper.findField(MapGenBase.class, "world", "field_75039_c");

    static {
        constant("Stronghold", "minecraft:stronghold");
        constant("Monument", "minecraft:monument");
        constant("Mansion", "minecraft:mansion");
        constant("EndCity", "minecraft:end_city");
        constant("Fortress", "minecraft:fortress");
        constant("Pillager_Outpost", "minecraft:pillager_outpost");
        name("Mineshaft", (world, g, x, z) -> biome(world, x, z) instanceof BiomeMesa ? "minecraft:mineshaft_mesa" : "minecraft:mineshaft",
                "minecraft:mineshaft", "minecraft:mineshaft_mesa");
        name("Temple", (world, g, x, z) -> ModernTemples.templeId(biome(world, x, z)),
                "minecraft:desert_pyramid", "minecraft:jungle_pyramid", "minecraft:swamp_hut", "minecraft:igloo");
        name("Village", (world, g, x, z) -> villageOf(biome(world, x, z)), "minecraft:village_plains", "minecraft:village_desert",
                "minecraft:village_savanna", "minecraft:village_snowy", "minecraft:village_taiga");
    }

    private StructureOverrides() {
    }

    // ---- registering

    /**
     * Names the ids a generator's starts can be, by its {@code getStructureName()}, so a pack can replace them. Init.
     * 1.12.2's generators and Village &amp; Pillage's outposts are built in; a {@link ScatteredStructure} needs none.
     */
    public static synchronized void name(String structureName, IdRule rule, String... ids) {
        Set<String> set = new LinkedHashSet<String>();
        for (String id : ids) {
            set.add(StructureLocate.normalize(id));
        }
        NAMES.put(structureName, new Named(set, rule));
        RULES.clear();
    }

    private static void constant(String structureName, String id) {
        name(structureName, (w, g, x, z) -> id, id);
    }

    /** A pack's jigsaw structure replaces this id. Load complete, by {@link DataStructures}. */
    static synchronized void replace(String id) {
        // One set can leave an id out while another places the pack's own: then it is replaced.
        REMOVED.remove(StructureLocate.normalize(id));
        REPLACED.add(StructureLocate.normalize(id));
        changed();
    }

    /** A pack's set leaves this vanilla id out. Load complete, by {@link DataStructures}. */
    static synchronized void remove(String id) {
        if (REPLACED.contains(StructureLocate.normalize(id))) {
            return;
        }
        REMOVED.add(StructureLocate.normalize(id));
        changed();
    }

    /** Forgets every override (a reload, the tests). */
    static synchronized void clear() {
        REPLACED.clear();
        REMOVED.clear();
        changed();
    }

    private static void changed() {
        Set<String> all = new TreeSet<String>(REPLACED);
        all.addAll(REMOVED);
        current = all.toArray(new String[0]);
        active = !all.isEmpty();
        RULES.clear();
    }

    // ---- asking

    /** @return every id overridden now, sorted (what a new chunk's mark holds) */
    public static String[] current() {
        return current.clone();
    }

    /** @return true if a pack replaces or removes this id */
    public static boolean overridden(String id) {
        return Arrays.binarySearch(current, StructureLocate.normalize(id)) >= 0;
    }

    /** @return the ids a pack's jigsaw structure replaces */
    public static synchronized Set<String> replaced() {
        return new TreeSet<String>(REPLACED);
    }

    /** @return the vanilla ids a pack's set leaves out */
    public static synchronized Set<String> removed() {
        return new TreeSet<String>(REMOVED);
    }

    /**
     * Whether the old generator may begin a start of this id in this chunk: not where the chunk was generated (or
     * is about to be) while a pack overrides the id.
     */
    public static boolean oldMayStart(World world, String id, int chunkX, int chunkZ) {
        return !overridden(id) || !ChunkMarks.generatedUnder(world, chunkX, chunkZ, StructureLocate.normalize(id));
    }

    /** @return the id a generator's start in this chunk is, or null where Core cannot tell */
    @Nullable
    public static String idAt(MapGenStructure generator, World world, int chunkX, int chunkZ) {
        Named n = known(generator);
        return n == null ? null : n.rule.idAt(world, generator, chunkX, chunkZ);
    }

    /** @return the ids a generator's starts can be (empty where Core cannot tell) */
    public static Set<String> idsOf(MapGenStructure generator) {
        Named n = known(generator);
        return n == null ? Collections.<String>emptySet() : Collections.unmodifiableSet(n.ids);
    }

    @Nullable
    private static Named known(MapGenStructure generator) {
        if (generator instanceof ScatteredStructure) {
            String kind = ((ScatteredStructure) generator).kind();
            if (kind == null) {
                return null;
            }
            List<String> registered = StructureLocate.kindIds(kind);
            final List<String> ids = registered.isEmpty() ? Collections.singletonList(StructureLocate.normalize(kind)) : registered;
            final String only = ids.get(0);
            return new Named(new LinkedHashSet<String>(ids), (world, g, x, z) -> {
                if (ids.size() == 1) {
                    return only;
                }
                String id = StructureLocate.kindIdAt(kind, world, (ScatteredStructure) g, x, z);
                return id == null ? null : StructureLocate.normalize(id);
            });
        }
        String name;
        try {
            name = generator.getStructureName();
        } catch (RuntimeException e) {
            return null;
        }
        synchronized (StructureOverrides.class) {
            return name == null ? null : NAMES.get(name);
        }
    }

    /** The generator's rule, or {@link #FREE} where none of its ids are overridden. Cached per generator. */
    private static Named rule(MapGenStructure generator) {
        Named r = RULES.get(generator);
        if (r == null) {
            Named n = known(generator);
            r = FREE;
            if (n != null) {
                for (String id : n.ids) {
                    if (overridden(id)) {
                        r = n;
                        break;
                    }
                }
            }
            RULES.put(generator, r);
        }
        return r;
    }

    @Nullable
    private static World worldOf(MapGenStructure generator) {
        try {
            return (World) WORLD.get(generator);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    @Nullable
    private static Biome biome(World world, int chunkX, int chunkZ) {
        try {
            return world.getBiomeProvider().getBiome(new BlockPos((chunkX << 4) + 8, 0, (chunkZ << 4) + 8));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 1.14's village type for a 1.12.2 biome, by today's biome name. */
    static String villageOf(@Nullable Biome biome) {
        String id = biome == null ? "" : String.valueOf(BiomeLocate.id(biome)).toLowerCase(Locale.ROOT);
        if (id.contains("desert")) {
            return "minecraft:village_desert";
        }
        if (id.contains("savanna")) {
            return "minecraft:village_savanna";
        }
        if (id.contains("snowy_plains") || id.contains("snowy_tundra") || id.contains("ice_spikes") || id.contains("ice_plains")) {
            return "minecraft:village_snowy";
        }
        if (id.contains("taiga")) {
            return "minecraft:village_taiga";
        }
        return "minecraft:village_plains";
    }

    // ---- the hooks (P160)

    /**
     * P160: every {@code canSpawnStructureAtCoords} returns through here. A start of an overridden id is refused in a
     * chunk generated under the override; everything else is the generator's answer.
     */
    public static boolean canSpawn(boolean result, Object generator, int chunkX, int chunkZ) {
        if (!result || !active || !(generator instanceof MapGenStructure) || generator instanceof DataStructures.Generator
                || ASKING.get() != null) {
            return result;
        }
        MapGenStructure g = (MapGenStructure) generator;
        Named r = rule(g);
        if (r == FREE) {
            return true;
        }
        World world = worldOf(g);
        if (world == null || world.isRemote) {
            return true;
        }
        ASKING.set(Boolean.TRUE);
        try {
            String id = r.rule.idAt(world, g, chunkX, chunkZ);
            return id == null || oldMayStart(world, id, chunkX, chunkZ);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("Structure overrides: could not name a {} start.", g.getStructureName(), e);
            return true;
        } finally {
            ASKING.remove();
        }
    }

    /**
     * P160: every {@code getNearestStructurePos} returns through here. Where a pack replaces the generator's ids, the
     * nearest of the pack's structures (and the generator's own answer, where that start may still be its) wins.
     */
    @Nullable
    public static BlockPos nearest(@Nullable BlockPos result, Object generator, World world, BlockPos from) {
        if (!active || !(generator instanceof MapGenStructure) || generator instanceof DataStructures.Generator
                || !(world instanceof WorldServer) || from == null || ASKING.get() != null) {
            return result;
        }
        MapGenStructure g = (MapGenStructure) generator;
        Named r = rule(g);
        if (r == FREE) {
            return result;
        }
        ASKING.set(Boolean.TRUE);
        try {
            List<BlockPos> options = new ArrayList<BlockPos>();
            if (result != null) {
                String id = r.rule.idAt(world, g, result.getX() >> 4, result.getZ() >> 4);
                if (id == null || oldMayStart(world, id, result.getX() >> 4, result.getZ() >> 4)) {
                    options.add(result);
                }
            }
            Set<String> replaced = replaced();
            for (String id : r.ids) {
                if (!replaced.contains(id)) {
                    continue;
                }
                try {
                    StructureLocate.Found f = StructureLocate.nearest((WorldServer) world, from, id);
                    if (f != null) {
                        options.add(f.pos);
                    }
                } catch (StructureLocate.Unavailable e) {
                    // Nothing of it in this world.
                }
            }
            BlockPos best = null;
            double bestDistance = Double.MAX_VALUE;
            for (BlockPos p : options) {
                double d = p.distanceSq(from.getX(), p.getY(), from.getZ());
                if (d < bestDistance) {
                    best = p;
                    bestDistance = d;
                }
            }
            return best;
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Structure overrides: looking for the nearest {} failed.", g.getStructureName(), e);
            return result;
        } finally {
            ASKING.remove();
        }
    }

    /** For the self-tests and the log: what is overridden, by kind. */
    public static synchronized String describe() {
        return "replaced " + REPLACED + ", removed " + REMOVED;
    }
}
