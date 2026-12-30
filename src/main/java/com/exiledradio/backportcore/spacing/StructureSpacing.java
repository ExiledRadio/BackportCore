package com.exiledradio.backportcore.spacing;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.structure.DataPlacement;
import com.exiledradio.backportcore.structure.DataTags;
import com.exiledradio.backportcore.structure.ScatteredPlacement;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Today's structure placement for other mods' 1.12.2 structures: each managed {@link SpacedSet} starts only in its
 * grid's candidate chunks, and keeps its exclusion zone clear of other sets' starts. Decided on candidates from the
 * world seed alone, never on what was built, so the same seed gives the same layout whatever order land is explored.
 *
 * <p>Sets come from code ({@link #set}) and from data ({@link #define}: the Structure Spacing mod's files), each
 * registered before load complete. Data for an id replaces code's, keeping what it leaves out; {@link #disable} drops
 * one; {@link #priority} orders them: where two sets' zones meet, the one first keeps its start.
 *
 * <p>Only chunks generated after install change, and only in worlds created with it ({@link SpawnLog#enabled}).
 *
 * @since 1.8.0
 */
public final class StructureSpacing {

    /** A start decision with its reason, for {@code /structurespacing why}. */
    public enum Result {
        START("starts here"),
        NOT_CANDIDATE("not the grid's candidate chunk"),
        FREQUENCY("candidate, but lost the frequency roll"),
        DIMENSION("not in one of the set's dimensions"),
        BIOME("candidate, but the biome is not one of the set's"),
        EXCLUDED("candidate, but another structure starts within the exclusion zone"),
        OFF("structure spacing is off in this world");

        public final String text;

        Result(String text) {
            this.text = text;
        }
    }

    public static final class Verdict {
        public final Result result;
        /** The biome, or the structure and chunk that won the zone. */
        @Nullable
        public final String detail;

        Verdict(Result result, @Nullable String detail) {
            this.result = result;
            this.detail = detail;
        }

        @Override
        public String toString() {
            return this.result.text + (this.detail == null ? "" : " (" + this.detail + ")");
        }
    }

    private static final Verdict START = new Verdict(Result.START, null);
    private static final Verdict NOT_CANDIDATE = new Verdict(Result.NOT_CANDIDATE, null);
    private static final Verdict FREQUENCY = new Verdict(Result.FREQUENCY, null);
    private static final Verdict DIMENSION = new Verdict(Result.DIMENSION, null);
    private static final Verdict OFF = new Verdict(Result.OFF, null);

    /** Managed sets in priority order. */
    private static final List<SpacedSet> SETS = new ArrayList<SpacedSet>();
    private static final Map<String, Definition> CODE_SETS = new LinkedHashMap<String, Definition>();
    private static boolean loaded;

    private StructureSpacing() {
    }

    // ---------------------------------------------------------------------------------------------
    // Registering

    /** Starts a set from code: an adapter's default, which a pack's file of the same id replaces. Call before load complete. */
    public static Definition set(String id) {
        return new Definition(StructureLocate.normalize(id));
    }

    /** A set being defined in code. */
    public static final class Definition {
        private final String id;
        private int spacing = 32, separation = 8, salt;
        private boolean triangular;
        private float frequency = 1;
        private final List<String> biomes = new ArrayList<String>();
        private final List<String> biomesExcluded = new ArrayList<String>();
        private Set<Integer> dimensions = new LinkedHashSet<Integer>(Collections.singleton(0));
        @Nullable
        private String exclusionSet = SpacedSet.ALL;
        private int exclusionChunks = 4;
        @Nullable
        private String generatorClass;
        private SpacedSet.Builder builder = SpacedSet.RUN;
        private int offsetX = 8, offsetY, offsetZ = 8;
        private boolean inAll = true, everyChunk;
        @Nullable
        private Predicate<Biome> biomeTest;
        private final List<String> features = new ArrayList<String>();

        Definition(String id) {
            this.id = id;
            this.salt = id.hashCode() & 0x7FFFFFFF;
        }

        public Definition spread(int spacing, int separation, int salt) {
            this.spacing = spacing;
            this.separation = separation;
            this.salt = salt;
            return this;
        }

        public Definition triangular() {
            this.triangular = true;
            return this;
        }

        public Definition frequency(float frequency) {
            this.frequency = frequency;
            return this;
        }

        /** Today's biome ids and {@code #tags}. None: any biome. */
        public Definition biomes(String... idsOrTags) {
            this.biomes.addAll(Arrays.asList(idsOrTags));
            return this;
        }

        /** Today's biome ids and {@code #tags} the set never starts in. */
        public Definition biomesExcluded(String... idsOrTags) {
            this.biomesExcluded.addAll(Arrays.asList(idsOrTags));
            return this;
        }

        public Definition dimensions(Integer... dims) {
            this.dimensions = new LinkedHashSet<Integer>(Arrays.asList(dims));
            return this;
        }

        /** @param other a set id, {@link SpacedSet#ALL}, or null for no zone */
        public Definition exclusion(@Nullable String other, int chunks) {
            this.exclusionSet = other;
            this.exclusionChunks = chunks;
            return this;
        }

        /** The generator this set takes over (its class name), run only in start chunks. */
        public Definition generator(String className) {
            this.generatorClass = className;
            return this;
        }

        /** What builds the structure in a start chunk; the default runs the generator. */
        public Definition builder(SpacedSet.Builder builder) {
            this.builder = builder;
            return this;
        }

        /**
         * {@code WorldGenerator} classes (exact names) that run only in this set's starts, whoever calls them: for a
         * mod whose one generator builds many structures. Each class must be named with {@link FeatureGates#target}
         * before it loads (a mod's constructor), so the patch reaches it.
         */
        public Definition features(String... classNames) {
            this.features.addAll(Arrays.asList(classNames));
            return this;
        }

        /** A biome check beside the ids: the mod's own biome rules, so the grid does not pick land it refuses. */
        public Definition biomeTest(Predicate<Biome> test) {
            this.biomeTest = test;
            return this;
        }

        /**
         * Leaves this set out of {@link SpacedSet#ALL} both ways: for structures that share land with everything
         * (underground dungeons every few chunks), which would otherwise keep every other set away.
         */
        public Definition notInAll() {
            this.inAll = false;
            return this;
        }

        /** Runs the builder in every chunk, for structures built piece by piece across chunks (see {@link SpacedSet#everyChunk}). */
        public Definition everyChunk() {
            this.everyChunk = true;
            return this;
        }

        public Definition locateOffset(int x, int y, int z) {
            this.offsetX = x;
            this.offsetY = y;
            this.offsetZ = z;
            return this;
        }

        /** Call before load complete. A set registered again replaces the earlier. */
        public void register() {
            synchronized (StructureSpacing.class) {
                CODE_SETS.put(this.id, this);
            }
        }

        /** At load complete, when biome tags can be read. */
        SpacedSet build() {
            SpacedSet s = new SpacedSet(this.id, new ScatteredPlacement(this.spacing, this.separation, this.salt, this.triangular),
                    this.frequency, tags(this.biomes), tags(this.biomesExcluded), this.dimensions, this.exclusionSet,
                    this.exclusionChunks, this.generatorClass, this.builder, this.offsetX, this.offsetY, this.offsetZ, "code");
            s.inAll = this.inAll;
            s.everyChunk = this.everyChunk;
            s.biomeTest = this.biomeTest;
            s.features = Collections.unmodifiableList(new ArrayList<String>(this.features));
            return s;
        }

        private static Set<String> tags(List<String> idsOrTags) {
            Set<String> out = new LinkedHashSet<String>();
            for (String s : idsOrTags) {
                out.addAll(DataTags.biomes(new JsonPrimitive(s)));
            }
            return out;
        }
    }

    /** Data sets by id: {json, origin}, or null for disabled. */
    private static final Map<String, Object[]> DATA = new LinkedHashMap<String, Object[]>();
    private static final List<String> PRIORITY = new ArrayList<String>();

    /**
     * A set from data, in the shape of {@link #read}: replaces a set of this id from code, keeping what the data leaves
     * out. Call before load complete; a later call for the same id replaces the earlier.
     *
     * @param origin where it came from (a file path), for the log
     */
    public static synchronized void define(String id, JsonObject json, String origin) {
        DATA.put(StructureLocate.normalize(id), new Object[]{json, origin});
    }

    /** Leaves a set out, from code or data. */
    public static synchronized void disable(String id) {
        DATA.put(StructureLocate.normalize(id), null);
    }

    /** Set ids, first first: where two sets' zones meet, the earlier keeps its start. Sets not named follow. */
    public static synchronized void priority(List<String> ids) {
        PRIORITY.clear();
        for (String id : ids) {
            PRIORITY.add(StructureLocate.normalize(id));
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Loading

    /** From Core's load complete: code sets, then files over them, in priority order; gates and /locate. */
    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!CoreConfig.structure.spacing) {
            BackportCore.LOGGER.info("Structure spacing is off in backportcore.cfg.");
            return;
        }
        Map<String, SpacedSet> all = new LinkedHashMap<String, SpacedSet>();
        for (Definition d : CODE_SETS.values()) {
            try {
                all.put(d.id, d.build());
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Structure spacing: set {} is left out. {}", d.id, ex.toString());
            }
        }
        for (Map.Entry<String, Object[]> e : DATA.entrySet()) {
            String id = e.getKey();
            if (e.getValue() == null) {
                all.remove(id);
                BackportCore.LOGGER.info("Structure spacing: {} is disabled.", id);
                continue;
            }
            try {
                all.put(id, read(id, (JsonObject) e.getValue()[0], all.get(id), (String) e.getValue()[1]));
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Structure spacing: {} from {} could not be read and is left as it was. {}",
                        id, e.getValue()[1], ex.toString());
            }
        }
        SETS.clear();
        for (String id : PRIORITY) {
            SpacedSet s = all.remove(id);
            if (s != null) {
                SETS.add(s);
            }
        }
        SETS.addAll(all.values());
        if (SETS.isEmpty()) {
            return;
        }

        // One gate for each generator class, asking every set that takes it over.
        Map<String, List<SpacedSet>> byClass = new LinkedHashMap<String, List<SpacedSet>>();
        for (SpacedSet s : SETS) {
            if (s.generatorClass != null) {
                List<SpacedSet> list = byClass.get(s.generatorClass);
                if (list == null) {
                    list = new ArrayList<SpacedSet>();
                    byClass.put(s.generatorClass, list);
                }
                list.add(s);
            }
            final SpacedSet set = s;
            StructureLocate.placement(s.id, world -> {
                if (!set.dimensions.contains(world.provider.getDimension()) || !enabled(world)) {
                    return null;
                }
                return new StructureLocate.Grid(set.grid, (x, z) -> locatable(world, set, x, z) ? set.id : null,
                        set.offsetX, set.offsetY, set.offsetZ);
            }, s.id);
            StructureLocate.tag(SpacedSet.ALL, s.id);
            BackportCore.LOGGER.info("Structure spacing: {} from {}.", s, s.origin);
        }
        Set<String> present = new HashSet<String>(WorldGenerators.classNames());
        for (Map.Entry<String, List<SpacedSet>> e : byClass.entrySet()) {
            if (!present.contains(e.getKey())) {
                BackportCore.LOGGER.info("Structure spacing: no generator {} is registered (its mod is not installed); {} left out.",
                        e.getKey(), ids(e.getValue()));
                continue;
            }
            WorldGenerators.gate(e.getKey(), new ClassGate(e.getValue()));
        }
        // The swap itself waits for the server to start (WorldGenerators.apply), after every other mod's load complete.
        FeatureGates.load(SETS);
    }

    private static String ids(List<SpacedSet> sets) {
        List<String> out = new ArrayList<String>();
        for (SpacedSet s : sets) {
            out.add(s.id);
        }
        return String.join(", ", out);
    }

    /**
     * A set file: {@code placement} as today's {@code random_spread} (with {@code exclusion_zone}), {@code biomes},
     * {@code biomes_excluded}, {@code dimensions} and {@code source}: {@code {"type": "world_generator", "class": ...}}
     * gates any generator by class name; {@code {"type": "feature", "classes": [...]}} gates {@code WorldGenerator}
     * classes (each must also be listed for the patch: {@link FeatureGates#target}). A file for a set that code defined
     * keeps the code's builder, its mode and anything the file leaves out.
     */
    private static SpacedSet read(String id, JsonObject json, @Nullable SpacedSet base, String origin) {
        JsonObject p = json.getAsJsonObject("placement");
        ScatteredPlacement grid = base != null ? base.grid : null;
        float frequency = base != null ? base.frequency : 1;
        String exclusionSet = base != null ? base.exclusionSet : SpacedSet.ALL;
        int exclusionChunks = base != null ? base.exclusionChunks : 4;
        int ox = base != null ? base.offsetX : 8, oy = base != null ? base.offsetY : 0, oz = base != null ? base.offsetZ : 8;
        if (p != null) {
            DataPlacement d = DataPlacement.read(withDefaults(p, grid, id));
            grid = d.grid();
            frequency = d.frequency();
            if (p.has("exclusion_zone")) {
                JsonObject z = p.getAsJsonObject("exclusion_zone");
                exclusionSet = z.get("other_set").getAsString();
                exclusionSet = exclusionSet.startsWith("#") ? exclusionSet : StructureLocate.normalize(exclusionSet);
                exclusionChunks = z.get("chunk_count").getAsInt();
            }
            if (p.has("locate_offset")) {
                ox = d.offsetX();
                oy = d.offsetY();
                oz = d.offsetZ();
            }
        }
        if (grid == null) {
            throw new IllegalArgumentException("no placement");
        }
        Set<String> biomes = json.has("biomes") ? DataTags.biomes(json.get("biomes"))
                : base != null ? new LinkedHashSet<String>(base.biomes) : new LinkedHashSet<String>();
        Set<String> excluded = json.has("biomes_excluded") ? DataTags.biomes(json.get("biomes_excluded"))
                : base != null ? new LinkedHashSet<String>(base.biomesExcluded) : new LinkedHashSet<String>();
        Set<Integer> dims = new LinkedHashSet<Integer>();
        if (json.has("dimensions")) {
            for (JsonElement e : json.getAsJsonArray("dimensions")) {
                dims.add(e.getAsInt());
            }
        } else if (base != null) {
            dims.addAll(base.dimensions);
        } else {
            dims.add(0);
        }
        String generator = base != null ? base.generatorClass : null;
        SpacedSet.Builder builder = base != null ? base.builder : SpacedSet.RUN;
        List<String> features = base != null ? base.features : Collections.<String>emptyList();
        if (json.has("source")) {
            JsonObject src = json.getAsJsonObject("source");
            String type = src.get("type").getAsString();
            if ("world_generator".equals(type) || "structurespacing:world_generator".equals(type)) {
                String cls = src.get("class").getAsString();
                if (!cls.equals(generator)) {
                    builder = SpacedSet.RUN;
                }
                generator = cls;
            } else if ("feature".equals(type) || "structurespacing:feature".equals(type)) {
                features = new ArrayList<String>();
                for (JsonElement e : src.getAsJsonArray("classes")) {
                    features.add(e.getAsString());
                }
                generator = null;
            } else if (!"adapter".equals(type) && !"structurespacing:adapter".equals(type)) {
                throw new IllegalArgumentException("unknown source type " + type);
            }
        }
        if (generator == null && features.isEmpty()) {
            throw new IllegalArgumentException("no source: give {\"type\": \"world_generator\", \"class\": ...}");
        }
        SpacedSet out = new SpacedSet(id, grid, frequency, biomes, excluded, dims, exclusionSet, exclusionChunks, generator,
                builder, ox, oy, oz, origin);
        out.features = Collections.unmodifiableList(new ArrayList<String>(features));
        return base != null ? out.with(base) : out;
    }

    /** Fills spacing, separation and salt a file leaves out from the code's set, and the type. */
    private static JsonObject withDefaults(JsonObject p, @Nullable ScatteredPlacement grid, String id) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            if (!"exclusion_zone".equals(e.getKey())) {
                out.add(e.getKey(), e.getValue());
            }
        }
        if (!out.has("type")) {
            out.addProperty("type", "minecraft:random_spread");
        }
        if (!out.has("spacing")) {
            out.addProperty("spacing", grid != null ? grid.spacing() : 32);
        }
        if (!out.has("separation")) {
            out.addProperty("separation", grid != null ? grid.separation() : 8);
        }
        if (!out.has("salt")) {
            out.addProperty("salt", grid != null ? grid.salt() : id.hashCode() & 0x7FFFFFFF);
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Asking

    /** @return the managed sets in priority order */
    public static synchronized List<SpacedSet> sets() {
        return new ArrayList<SpacedSet>(SETS);
    }

    @Nullable
    public static synchronized SpacedSet byId(String id) {
        String key = StructureLocate.normalize(id);
        for (SpacedSet s : SETS) {
            if (s.id.equals(key)) {
                return s;
            }
        }
        return null;
    }

    /** Whether managed sets decide where their structures go in this world: worlds made with structure spacing installed. */
    public static boolean enabled(World world) {
        return !BASELINE && SpawnLog.of(world).enabled(world);
    }

    /**
     * Whether the set starts in this chunk: the grid's verdict (cached), then, for a set in {@link SpacedSet#ALL}, no
     * other generator's structure around it ({@link Occupancy}, asked each time).
     */
    public static boolean isStart(World world, SpacedSet set, int chunkX, int chunkZ) {
        return verdict(world, set, chunkX, chunkZ, 0).result == Result.START && occupant(world, set, chunkX, chunkZ) == null;
    }

    /** The grid's verdict alone, without {@link Occupancy}: for code that claims room ahead of a start. */
    public static boolean isGridStart(World world, SpacedSet set, int chunkX, int chunkZ) {
        return verdict(world, set, chunkX, chunkZ, 0).result == Result.START;
    }

    /**
     * Structures that some other generator places on its own terms (OTG's), which a managed start keeps clear of.
     * Asked as the start would build, so its answer may change as that generator plans more of the world.
     */
    @FunctionalInterface
    public interface Occupancy {
        /** @return what stands at or around this chunk (for {@code why}), or null where it is free */
        @Nullable
        String occupant(World world, int chunkX, int chunkZ);
    }

    private static final List<Occupancy> OCCUPANCY = new CopyOnWriteArrayList<Occupancy>();

    /** Adds a source of other generators' structures. */
    public static void occupancy(Occupancy occupancy) {
        OCCUPANCY.add(occupancy);
    }

    @Nullable
    private static String occupant(World world, SpacedSet set, int chunkX, int chunkZ) {
        if (!set.inAll || OCCUPANCY.isEmpty() || !enabled(world)) {
            return null;
        }
        for (Occupancy o : OCCUPANCY) {
            String found = o.occupant(world, chunkX, chunkZ);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * The set's starts within {@code r} chunks (a square) of a chunk, in no order: for a builder of
     * {@link Definition#everyChunk} structures, which builds the part of each that reaches its chunk.
     */
    public static List<ChunkPos> startsNear(World world, SpacedSet set, int chunkX, int chunkZ, int r) {
        List<ChunkPos> out = new ArrayList<ChunkPos>();
        int spacing = set.grid.spacing();
        long seed = world.getSeed();
        for (int rx = Math.floorDiv(chunkX - r, spacing); rx <= Math.floorDiv(chunkX + r, spacing); rx++) {
            for (int rz = Math.floorDiv(chunkZ - r, spacing); rz <= Math.floorDiv(chunkZ + r, spacing); rz++) {
                ChunkPos c = set.grid.candidate(seed, rx * spacing, rz * spacing);
                if (Math.abs(c.x - chunkX) <= r && Math.abs(c.z - chunkZ) <= r && isStart(world, set, c.x, c.z)) {
                    out.add(c);
                }
            }
        }
        return out;
    }

    /**
     * Runs code that may build a start and tells whether it changed any block around the chunk, for gates that run a
     * mod's generator themselves and {@link #record} the outcome.
     */
    public static boolean watched(IChunkProvider chunkProvider, int chunkX, int chunkZ, Runnable run) {
        Watch watch = Watch.begin(chunkProvider, chunkX, chunkZ);
        try {
            run.run();
        } catch (RuntimeException | Error e) {
            watch.end();
            throw e;
        }
        return watch.end();
    }

    /** Logs a start's outcome, for builders that build outside {@link SpacedSet.Builder} (every-chunk sets). */
    public static void record(World world, SpacedSet set, int chunkX, int chunkZ, boolean built) {
        SpawnLog.of(world).record(set.id, chunkX, chunkZ, built);
    }

    /** Why the set does or does not start in this chunk. */
    public static Verdict verdict(World world, SpacedSet set, int chunkX, int chunkZ) {
        if (!enabled(world)) {
            return OFF;
        }
        Verdict v = verdict(world, set, chunkX, chunkZ, 0);
        if (v.result == Result.START) {
            String other = occupant(world, set, chunkX, chunkZ);
            if (other != null) {
                return new Verdict(Result.EXCLUDED, other);
            }
        }
        return v;
    }

    /** /locate: a logged start answers for itself; beyond, the grid's start. */
    static boolean locatable(World world, SpacedSet set, int chunkX, int chunkZ) {
        Boolean built = SpawnLog.of(world).built(set.id, chunkX, chunkZ);
        return built != null ? built : isStart(world, set, chunkX, chunkZ);
    }

    /**
     * {@code -Dbackportcore.spacing.baseline=true}: every set is loaded but none decides anything, and gated features
     * still log where they built: the mods' own layout, to compare against.
     */
    static final boolean BASELINE = Boolean.getBoolean("backportcore.spacing.baseline");

    private static final int MAX_DEPTH = 8;
    private static final int CACHE_SIZE = 4096;
    /** World -> set id -> chunk -> verdict. */
    private static final Map<World, Map<String, Map<Long, Verdict>>> CACHE = new WeakHashMap<World, Map<String, Map<Long, Verdict>>>();

    private static synchronized Map<Long, Verdict> cache(World world, String set) {
        Map<String, Map<Long, Verdict>> bySet = CACHE.get(world);
        if (bySet == null) {
            bySet = new LinkedHashMap<String, Map<Long, Verdict>>();
            CACHE.put(world, bySet);
        }
        Map<Long, Verdict> m = bySet.get(set);
        if (m == null) {
            m = Collections.synchronizedMap(new LinkedHashMap<Long, Verdict>(256, 0.75F, true) {
                private static final long serialVersionUID = 1L;

                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, Verdict> eldest) {
                    return size() > CACHE_SIZE;
                }
            });
            bySet.put(set, m);
        }
        return m;
    }

    private static Verdict verdict(World world, SpacedSet set, int chunkX, int chunkZ, int depth) {
        if (!set.grid.isCandidate(world.getSeed(), chunkX, chunkZ)) {
            return NOT_CANDIDATE;
        }
        Map<Long, Verdict> cache = cache(world, set.id);
        long key = ChunkPos.asLong(chunkX, chunkZ);
        Verdict v = cache.get(key);
        if (v == null) {
            v = decide(world, set, chunkX, chunkZ, depth);
            cache.put(key, v);
        }
        return v;
    }

    /** For a candidate chunk: frequency, dimension, biome, then the exclusion zones. */
    private static Verdict decide(World world, SpacedSet set, int chunkX, int chunkZ, int depth) {
        long seed = world.getSeed();
        if (set.frequency < 1 && !DataPlacement.FrequencyReduction.DEFAULT.shouldGenerate(seed, set.grid.salt(), chunkX, chunkZ, set.frequency)) {
            return FREQUENCY;
        }
        if (!set.dimensions.contains(world.provider.getDimension())) {
            return DIMENSION;
        }
        if (!set.biomes.isEmpty() || !set.biomesExcluded.isEmpty() || set.biomeTest != null) {
            Biome b = world.getBiomeProvider().getBiome(new BlockPos((chunkX << 4) + 8, 64, (chunkZ << 4) + 8), null);
            String id = b == null ? null : BiomeLocate.id(b);
            if (id == null || !set.biomes.isEmpty() && !set.biomes.contains(id) || set.biomesExcluded.contains(id)
                    || set.biomeTest != null && !set.biomeTest.test(b)) {
                return new Verdict(Result.BIOME, id);
            }
        }
        if (depth >= MAX_DEPTH) {
            return START;
        }
        List<SpacedSet> sets;
        synchronized (StructureSpacing.class) {
            sets = new ArrayList<SpacedSet>(SETS);
        }
        int mine = sets.indexOf(set);
        for (int i = 0; i < sets.size(); i++) {
            SpacedSet other = sets.get(i);
            if (other == set || !other.dimensions.contains(world.provider.getDimension())) {
                continue;
            }
            boolean iCover = set.covers(other);
            boolean theyCover = other.covers(set);
            // The other set's start keeps this one out when this one's zone covers it, unless both zones cover each
            // other and this set comes first.
            if (!iCover || theyCover && mine < i) {
                continue;
            }
            int r = Math.max(set.exclusionChunks, theyCover ? other.exclusionChunks : 0);
            ChunkPos hit = startNear(world, other, chunkX, chunkZ, r, depth);
            if (hit != null) {
                return new Verdict(Result.EXCLUDED, other.id + " at chunk " + hit.x + ", " + hit.z);
            }
        }
        if (set.coversAll() && world instanceof WorldServer) {
            String hit = familyStartNear((WorldServer) world, chunkX, chunkZ, set.exclusionChunks);
            if (hit != null) {
                return new Verdict(Result.EXCLUDED, hit);
            }
        }
        return START;
    }

    /** The other set's start within {@code r} chunks (a square, as today's {@code hasStructureChunkInRange}), or null. */
    @Nullable
    private static ChunkPos startNear(World world, SpacedSet other, int chunkX, int chunkZ, int r, int depth) {
        int spacing = other.grid.spacing();
        long seed = world.getSeed();
        for (int rx = Math.floorDiv(chunkX - r, spacing); rx <= Math.floorDiv(chunkX + r, spacing); rx++) {
            for (int rz = Math.floorDiv(chunkZ - r, spacing); rz <= Math.floorDiv(chunkZ + r, spacing); rz++) {
                ChunkPos c = other.grid.candidate(seed, rx * spacing, rz * spacing);
                if (Math.abs(c.x - chunkX) <= r && Math.abs(c.z - chunkZ) <= r
                        && verdict(world, other, c.x, c.z, depth + 1).result == Result.START) {
                    return c;
                }
            }
        }
        return null;
    }

    // ---- the family's and vanilla's grid sets, which always generate

    private static final Map<World, List<Object[]>> FAMILY_PLACEMENTS = new WeakHashMap<World, List<Object[]>>();

    private static synchronized List<Object[]> familyPlacements(WorldServer world) {
        List<Object[]> list = FAMILY_PLACEMENTS.get(world);
        if (list == null) {
            list = new ArrayList<Object[]>();
            Set<String> mine = new HashSet<String>();
            for (SpacedSet s : SETS) {
                mine.add(s.id);
            }
            for (Map.Entry<String, StructureLocate.PlacementFactory> e : StructureLocate.placements().entrySet()) {
                if (mine.contains(e.getKey())) {
                    continue;
                }
                try {
                    StructureLocate.Placement p = e.getValue().in(world);
                    if (p != null) {
                        list.add(new Object[]{e.getKey(), p});
                    }
                } catch (StructureLocate.Unavailable | RuntimeException ignored) {
                    // No such structure in this world.
                }
            }
            FAMILY_PLACEMENTS.put(world, list);
        }
        return list;
    }

    @Nullable
    private static String familyStartNear(WorldServer world, int chunkX, int chunkZ, int r) {
        long seed = world.getSeed();
        for (Object[] named : familyPlacements(world)) {
            String name = (String) named[0];
            StructureLocate.Placement p = (StructureLocate.Placement) named[1];
            ScatteredPlacement grid = p.grid();
            int spacing = grid.spacing();
            for (int rx = Math.floorDiv(chunkX - r, spacing); rx <= Math.floorDiv(chunkX + r, spacing); rx++) {
                for (int rz = Math.floorDiv(chunkZ - r, spacing); rz <= Math.floorDiv(chunkZ + r, spacing); rz++) {
                    ChunkPos c = grid.candidate(seed, rx * spacing, rz * spacing);
                    if (Math.abs(c.x - chunkX) <= r && Math.abs(c.z - chunkZ) <= r && familyStart(world, name, p, c) != null) {
                        return name + " at chunk " + c.x + ", " + c.z;
                    }
                }
            }
        }
        return null;
    }

    private static final String NONE = "";

    @Nullable
    private static String familyStart(WorldServer world, String name, StructureLocate.Placement p, ChunkPos c) {
        Map<Long, Verdict> cache = cache(world, "family/" + name);
        long key = ChunkPos.asLong(c.x, c.z);
        Verdict v = cache.get(key);
        if (v == null) {
            String id;
            try {
                id = p.startAt(c.x, c.z);
            } catch (RuntimeException ex) {
                id = null;
            }
            v = new Verdict(id == null ? Result.NOT_CANDIDATE : Result.START, id == null ? NONE : id);
            cache.put(key, v);
        }
        return v.result == Result.START ? v.detail : null;
    }

    // ---------------------------------------------------------------------------------------------
    // Building

    /** The gate of one generator class: it runs (or its set's builder runs) only in a start chunk of a set. */
    static final class ClassGate implements WorldGenerators.Gate {
        private final List<SpacedSet> sets;

        ClassGate(List<SpacedSet> sets) {
            this.sets = sets;
        }

        @Override
        public void generate(IWorldGenerator generator, IWorldGenerator registered, Random random, int chunkX,
                             int chunkZ, World world, IChunkGenerator chunkGenerator, IChunkProvider chunkProvider) {
            int dim = world.provider.getDimension();
            boolean managed = false;
            if (enabled(world)) {
                for (SpacedSet s : this.sets) {
                    if (!s.dimensions.contains(dim)) {
                        continue;
                    }
                    managed = true;
                    if (s.everyChunk) {
                        try {
                            s.builder.build(generator, random, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
                        } catch (RuntimeException | LinkageError e) {
                            BackportCore.LOGGER.error("Structure spacing: {} threw building in chunk {}, {}.", s.id, chunkX, chunkZ, e);
                        }
                        return;
                    }
                    if (isStart(world, s, chunkX, chunkZ)) {
                        build(s, generator, random, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
                        return;
                    }
                }
            }
            if (!managed) {
                // A dimension no set takes over, or a world made before: as the mod (and any wrapper) has it.
                registered.generate(random, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
            }
        }
    }

    /** Builds a start and logs whether it built anything ({@link Watch}). */
    static void build(SpacedSet set, @Nullable IWorldGenerator generator, Random random, int chunkX, int chunkZ, World world,
                      IChunkGenerator chunkGenerator, IChunkProvider chunkProvider) {
        Watch watch = Watch.begin(chunkProvider, chunkX, chunkZ);
        try {
            set.builder.build(generator, random, chunkX, chunkZ, world, chunkGenerator, chunkProvider);
        } catch (RuntimeException | LinkageError e) {
            BackportCore.LOGGER.error("Structure spacing: {} threw building at chunk {}, {}.", set.id, chunkX, chunkZ, e);
        } finally {
            SpawnLog.of(world).record(set.id, chunkX, chunkZ, watch.end());
        }
    }

    /** For tests: forget every cached decision. */
    public static synchronized void clearCaches() {
        CACHE.clear();
        FAMILY_PLACEMENTS.clear();
    }
}
