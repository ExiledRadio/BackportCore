package com.exiledradio.backportcore.locate;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.RegistryMark;
import com.exiledradio.backportcore.structure.ScatteredPlacement;
import com.exiledradio.backportcore.structure.ScatteredStructure;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.FlatWorlds;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The family's {@code /locate structure}: every backport registers the structures it builds, under today's ids
 * ({@code minecraft:shipwreck}, {@code minecraft:village_plains}), and Core's {@code /locate} finds them the way
 * today's game does ({@code ChunkGenerator.findNearestMapStructure}).
 *
 * <h2>Registering</h2>
 * Most structures sit on a grid ({@link ScatteredPlacement}): one candidate chunk per region, and a rule that says
 * which structure (if any) starts there. Register the grid once per structure set, with every id it can start, in
 * init:
 * <pre>
 * StructureLocate.placement("minecraft:shipwrecks", world -&gt; ..., "minecraft:shipwreck", "minecraft:shipwreck_beached");
 * StructureLocate.tag("minecraft:shipwreck", "minecraft:shipwreck", "minecraft:shipwreck_beached");
 * </pre>
 * A {@link ScatteredStructure} kind has a shortcut, {@link #scattered}. Structures that are not on a grid
 * (strongholds, 1.12.2's own searches) register a {@link Finder} instead. An id can have both: the finder answers
 * in worlds where the placement has nothing (the world's generator is another mod's, say).
 *
 * <h2>Searching (today's rules)</h2>
 * Finders are asked first. Then the grids ring by ring outwards from the region holding the sender's chunk, up to
 * 100 rings: in each ring every grid is walked x outer, z inner, and its first candidate chunk that starts one of
 * the wanted structures counts. The first ring where any grid found one ends the search, with the nearest of what
 * was found (finders included). The position is the start chunk's lowest corner plus the grid's locate offset, as
 * today's {@code StructurePlacement.getLocatePos}; nothing is loaded or generated.
 */
public final class StructureLocate {

    /** Today's {@code /locate} search radius, in regions. */
    public static final int RINGS = 100;

    /** One structure set's grid in one world. */
    public interface Placement {
        ScatteredPlacement grid();

        /**
         * Asked only of the grid's candidate chunks. Must not load or generate chunks.
         *
         * @return the id of the structure that starts in this chunk, or null for none
         */
        @Nullable
        String startAt(int chunkX, int chunkZ);

        /** Today's {@code getLocatePos}: the chunk's lowest corner plus the set's {@code locate_offset}. */
        default BlockPos locatePos(int chunkX, int chunkZ) {
            return new BlockPos(chunkX << 4, 0, chunkZ << 4);
        }
    }

    /** Gives a world's {@link Placement}. */
    @FunctionalInterface
    public interface PlacementFactory {
        /**
         * @return the set's placement in this world, or null where the world has none of it
         * @throws Unavailable with the reason, where a player would otherwise wonder why nothing is found
         */
        @Nullable
        Placement in(WorldServer world) throws Unavailable;
    }

    /** Finds a structure that is not on a grid. */
    @FunctionalInterface
    public interface Finder {
        /** @return a position of the nearest one, or null for none */
        @Nullable
        BlockPos nearest(WorldServer world, BlockPos from) throws Unavailable;
    }

    /** What decides a {@link ScatteredStructure} start's id. */
    @FunctionalInterface
    public interface StartName {
        /** @return the id of what starts in this chunk (which does start one of the kind), or null */
        @Nullable
        String idAt(World world, ScatteredStructure structure, int chunkX, int chunkZ);
    }

    /** Says which structure a position is in. Since 1.9.0. */
    @FunctionalInterface
    public interface Inside {
        /**
         * @return the id of the structure with a piece at this position, "" where there is none, or null where this
         * world's structures are not this one's to answer for
         */
        @Nullable
        String idAt(World world, BlockPos pos);
    }

    /** Why a world has none of a structure, said to the player instead of "could not find". */
    public static final class Unavailable extends Exception {
        private static final long serialVersionUID = 1L;
        private final ITextComponent reason;

        public Unavailable(ITextComponent reason) {
            super(reason.getUnformattedText());
            this.reason = reason;
        }

        public Unavailable(String key, Object... args) {
            this(new TextComponentTranslation(key, args));
        }

        public ITextComponent reason() {
            return this.reason;
        }
    }

    /** A grid-placed structure set's placement made from parts. */
    public static final class Grid implements Placement {
        private final ScatteredPlacement grid;
        private final StartRule rule;
        private final int offsetX;
        private final int offsetY;
        private final int offsetZ;

        /** Which id starts in a candidate chunk. */
        @FunctionalInterface
        public interface StartRule {
            @Nullable
            String startAt(int chunkX, int chunkZ);
        }

        public Grid(ScatteredPlacement grid, StartRule rule) {
            this(grid, rule, 0, 0, 0);
        }

        /** @param offsetX today's {@code locate_offset} (buried treasure's is 9, 0, 9) */
        public Grid(ScatteredPlacement grid, StartRule rule, int offsetX, int offsetY, int offsetZ) {
            this.grid = grid;
            this.rule = rule;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.offsetZ = offsetZ;
        }

        @Override
        public ScatteredPlacement grid() {
            return this.grid;
        }

        @Nullable
        @Override
        public String startAt(int chunkX, int chunkZ) {
            return this.rule.startAt(chunkX, chunkZ);
        }

        @Override
        public BlockPos locatePos(int chunkX, int chunkZ) {
            return new BlockPos((chunkX << 4) + this.offsetX, this.offsetY, (chunkZ << 4) + this.offsetZ);
        }
    }

    /** A located structure: where, and which id (a tag search says which of its members it found). */
    public static final class Found {
        public final BlockPos pos;
        public final String id;
        /** The start chunk, for a grid's answer; null for a finder's. */
        @Nullable
        public final ChunkPos chunk;

        Found(BlockPos pos, String id) {
            this(pos, id, null);
        }

        public Found(BlockPos pos, String id, @Nullable ChunkPos chunk) {
            this.pos = pos;
            this.id = id;
            this.chunk = chunk;
        }

        @Override
        public String toString() {
            return this.id + " at " + this.pos.getX() + ", " + this.pos.getZ();
        }
    }

    private static final class SetEntry {
        final String name;
        final PlacementFactory factory;
        final Set<String> ids;

        SetEntry(String name, PlacementFactory factory, Set<String> ids) {
            this.name = name;
            this.factory = factory;
            this.ids = ids;
        }
    }

    private static final Map<String, SetEntry> SETS = new LinkedHashMap<String, SetEntry>();
    /** id -> the set that places it. */
    private static final Map<String, SetEntry> SET_OF = new LinkedHashMap<String, SetEntry>();
    /** id or "#tag" -> its finder. */
    private static final Map<String, Finder> FINDERS = new LinkedHashMap<String, Finder>();
    private static final Map<String, Set<String>> TAGS = new LinkedHashMap<String, Set<String>>();
    /** A {@link ScatteredStructure} kind's ids (first: the one it starts without a name rule) and its name rule. */
    private static final Map<String, List<String>> KIND_IDS = new LinkedHashMap<String, List<String>>();
    private static final Map<String, StartName> KIND_NAMES = new LinkedHashMap<String, StartName>();

    /** id -> who can say whether a position is in one. */
    private static final Map<String, Set<Inside>> INSIDE = new LinkedHashMap<String, Set<Inside>>();

    private StructureLocate() {
    }

    // ---- registering

    /**
     * Registers a structure set's grid. Call in init. A set registered again replaces the earlier one.
     *
     * @param set the set's name (today's {@code worldgen/structure_set}, {@code minecraft:shipwrecks}); only
     *            used to tell sets apart
     * @param ids every structure id the set can start
     */
    public static synchronized void placement(String set, PlacementFactory factory, String... ids) {
        Set<String> names = new LinkedHashSet<String>();
        for (String id : ids) {
            names.add(normalize(id));
        }
        SetEntry old = SETS.remove(set);
        if (old != null) {
            for (String id : old.ids) {
                SET_OF.remove(id);
            }
        }
        SetEntry entry = new SetEntry(set, factory, names);
        SETS.put(set, entry);
        for (String id : names) {
            SET_OF.put(id, entry);
        }
    }

    /**
     * Registers a {@link ScatteredStructure} kind's grid: a chunk starts {@code ids[0]} (or the id {@code name}
     * gives) where the kind's own {@code canStartAt} says it starts one. A start laid out and found empty is
     * skipped, as today's game skips an invalid start. The world's instance comes from
     * {@link ScatteredStructure#of}, so a world without the kind has none.
     *
     * @param name gives the id when the kind starts several (warm and cold ocean ruins); null for {@code ids[0]}
     */
    public static void scattered(String set, String kind, @Nullable StartName name, String... ids) {
        scattered(set, kind, name, 0, 0, 0, ids);
    }

    /** {@link #scattered} with today's {@code locate_offset} for the set. */
    public static void scattered(String set, final String kind, @Nullable final StartName name,
                                 final int offsetX, final int offsetY, final int offsetZ, String... ids) {
        final String only = normalize(ids[0]);
        synchronized (StructureLocate.class) {
            List<String> all = KIND_IDS.get(kind);
            if (all == null) {
                all = new ArrayList<String>();
                KIND_IDS.put(kind, all);
            }
            for (String id : ids) {
                if (!all.contains(normalize(id))) {
                    all.add(normalize(id));
                }
            }
            if (name != null) {
                KIND_NAMES.put(kind, name);
            }
        }
        insideKind(kind, ids);
        placement(set, world -> {
            final ScatteredStructure structure = ScatteredStructure.of(world, kind);
            if (structure == null) {
                return null;
            }
            return new Grid(structure.placement(), (x, z) -> {
                if (!structure.locatableAt(world, x, z)) {
                    return null;
                }
                if (name == null) {
                    return only;
                }
                String id = name.idAt(world, structure, x, z);
                return id == null ? null : normalize(id);
            }, offsetX, offsetY, offsetZ);
        }, ids);
    }

    /** For {@code structure.DataStructures}: what a load registers here from now on can be taken back. Since 1.9.0. */
    public static synchronized void mark(RegistryMark mark) {
        mark.map(SETS, StructureLocate.class);
        mark.map(SET_OF, StructureLocate.class);
        mark.map(FINDERS, StructureLocate.class);
        mark.map(KIND_NAMES, StructureLocate.class);
        mark.members(TAGS, StructureLocate.class);
        mark.members(KIND_IDS, StructureLocate.class);
        mark.members(INSIDE, StructureLocate.class);
    }

    /**
     * Registers a finder for an id, or for a tag ({@code "#minecraft:village"}). An id's finder answers in worlds
     * where its grid gives no placement; a tag's finder answers in worlds where none of its members can be
     * searched (1.12.2's own villages, say).
     */
    public static synchronized void finder(String idOrTag, Finder finder) {
        FINDERS.put(normalize(idOrTag), finder);
    }

    /**
     * Registers who can say whether a position is in one of these structures, for data packs' location tests
     * ({@code "structures"}). {@link #scattered} does it for its own kind. Since 1.9.0.
     */
    public static synchronized void inside(Inside test, String... ids) {
        for (String id : ids) {
            Set<Inside> tests = INSIDE.get(normalize(id));
            if (tests == null) {
                tests = new LinkedHashSet<Inside>();
                INSIDE.put(normalize(id), tests);
            }
            tests.add(test);
        }
    }

    /** {@link #inside} for a {@link ScatteredStructure} kind. Since 1.9.0. */
    public static void insideKind(final String kind, String... ids) {
        inside((world, pos) -> {
            ScatteredStructure structure = ScatteredStructure.of(world, kind);
            return structure == null ? null : structure.idInside(world, pos);
        }, ids);
    }

    /** Adds members to a tag ({@code "minecraft:village"} or {@code "#minecraft:village"}); a tag can be built up by several mods. */
    public static synchronized void tag(String tag, String... members) {
        String name = normalize(tag.startsWith("#") ? tag.substring(1) : tag);
        Set<String> set = TAGS.get(name);
        if (set == null) {
            set = new LinkedHashSet<String>();
            TAGS.put(name, set);
        }
        for (String member : members) {
            set.add(normalize(member));
        }
    }

    // ---- asking

    /** @return the ids a {@link ScatteredStructure} kind registered with {@link #scattered}, empty for none */
    public static synchronized List<String> kindIds(String kind) {
        List<String> ids = KIND_IDS.get(kind);
        return ids == null ? Collections.<String>emptyList() : new ArrayList<String>(ids);
    }

    /**
     * @return the id of a kind's start in a chunk that starts one, by the name rule it registered (or its only id),
     * or null
     */
    @Nullable
    public static String kindIdAt(String kind, World world, ScatteredStructure structure, int chunkX, int chunkZ) {
        StartName name;
        List<String> ids;
        synchronized (StructureLocate.class) {
            name = KIND_NAMES.get(kind);
            ids = KIND_IDS.get(kind);
        }
        if (name == null) {
            return ids == null || ids.isEmpty() ? null : ids.get(0);
        }
        return name.idAt(world, structure, chunkX, chunkZ);
    }

    /** @return true if something registered can tell whether a position is in this structure. Since 1.9.0. */
    public static synchronized boolean canTellInside(String id) {
        return INSIDE.containsKey(normalize(id));
    }

    /**
     * @return whether a piece of this structure is at the position, or null if nothing here can tell (1.12.2's own
     * structures are then asked by their old names). Since 1.9.0.
     */
    @Nullable
    public static Boolean isInside(World world, String id, BlockPos pos) {
        String want = normalize(id);
        List<Inside> tests;
        synchronized (StructureLocate.class) {
            Set<Inside> known = INSIDE.get(want);
            if (known == null) {
                return null;
            }
            tests = new ArrayList<Inside>(known);
        }
        Boolean answer = null;
        for (Inside test : tests) {
            String here = test.idAt(world, pos);
            if (here != null) {
                if (!here.isEmpty() && normalize(here).equals(want)) {
                    return Boolean.TRUE;
                }
                answer = Boolean.FALSE;
            }
        }
        return answer;
    }

    /** @return true if a grid set of this name is registered */
    public static synchronized boolean hasSet(String set) {
        return SETS.containsKey(set);
    }

    /** @return today's id form: lower case, {@code minecraft:} where no namespace is given; a leading '#' is kept */
    public static String normalize(String id) {
        boolean tag = id.startsWith("#");
        String bare = (tag ? id.substring(1) : id).toLowerCase(Locale.ROOT);
        String full = ResourceIds.full(bare);
        return tag ? "#" + full : full;
    }

    /** @return every registered structure id, sorted */
    public static synchronized List<String> ids() {
        Set<String> all = new TreeSet<String>(SET_OF.keySet());
        for (String key : FINDERS.keySet()) {
            if (!key.startsWith("#")) {
                all.add(key);
            }
        }
        all.addAll(built());
        return new ArrayList<String>(all);
    }

    /** The game's structures data packs' dimensions build themselves. */
    private static Set<String> built() {
        Set<String> out = new LinkedHashSet<String>();
        for (WorldServer world : DimensionManager.getWorlds()) {
            out.addAll(PackWorlds.built(world));
        }
        return out;
    }

    /** @return every tag with at least one member, as {@code #namespace:path}, sorted */
    public static synchronized List<String> tags() {
        Set<String> all = new TreeSet<String>();
        for (Map.Entry<String, Set<String>> e : TAGS.entrySet()) {
            if (!e.getValue().isEmpty()) {
                all.add("#" + e.getKey());
            }
        }
        for (String id : PackWorlds.ids("tags/worldgen/structure")) {
            all.add("#" + id);
        }
        return new ArrayList<String>(all);
    }

    /** @return a tag's members (without '#'), empty for an unknown tag */
    public static synchronized Set<String> members(String tag) {
        String id = normalize(tag.startsWith("#") ? tag.substring(1) : tag);
        Set<String> out = new LinkedHashSet<String>(PackWorlds.tag("worldgen/structure", id));
        Set<String> set = TAGS.get(id);
        if (set != null) {
            out.addAll(set);
        }
        return out;
    }

    /** @return true if this id or tag names anything that can be searched for */
    public static synchronized boolean known(String idOrTag) {
        String key = normalize(idOrTag);
        if (key.startsWith("#")) {
            return !members(key).isEmpty() || FINDERS.containsKey(key);
        }
        return SET_OF.containsKey(key) || FINDERS.containsKey(key) || built().contains(key)
                // a pack's that no set starts is a structure all the same
                || !key.startsWith("minecraft:") && PackWorlds.knows("worldgen/structure", key);
    }

    /**
     * The nearest of an id or a tag's members, by today's search.
     *
     * @return what was found, or null for none
     * @throws Unavailable when nothing was found and a placement or finder said why
     */
    @Nullable
    public static Found nearest(WorldServer world, BlockPos from, String idOrTag) throws Unavailable {
        return nearest(world, from, idOrTag, RINGS, false);
    }

    /**
     * The nearest of an id or a tag's members within so many rings, as today's {@code findNearestMapStructure} with
     * a search radius and {@code skipKnownStructures} (the {@code exploration_map} function's {@code search_radius}
     * and {@code skip_existing_chunks}). With {@code skipClaimed}, a grid start some map already claimed is passed
     * over, and the start found is claimed for this world ({@link StructureClaims}); a finder's answer is never
     * skipped or claimed (finders search 1.12.2's way and know no starts).
     *
     * @param rings regions out from the sender's, 0 to {@link #RINGS}
     */
    @Nullable
    public static Found nearest(WorldServer world, BlockPos from, String idOrTag, int rings, boolean skipClaimed) throws Unavailable {
        return nearest(world, from, idOrTag, rings, skipClaimed, skipClaimed);
    }

    /**
     * As {@link #nearest(WorldServer, BlockPos, String, int, boolean)}, choosing whether the start found is claimed:
     * a caller comparing several searches (one per member of its own list) passes false and claims the one it keeps
     * with {@link StructureClaims#claim}.
     */
    @Nullable
    public static Found nearest(WorldServer world, BlockPos from, String idOrTag, int rings, boolean skipClaimed, boolean claim) throws Unavailable {
        rings = Math.max(0, Math.min(RINGS, rings));
        String key = normalize(idOrTag);
        Collection<String> wanted = key.startsWith("#") ? members(key) : Collections.singleton(key);
        if (FlatWorlds.isFlat(world)) {
            // A superflat world has only the structures its preset lists: none newer than 1.12.
            if (!FlatWorlds.structureId(world, key)) {
                return null;
            }
            wanted = inPreset(world, wanted);
        }

        // What a data pack's dimension builds itself is where its generator says.
        List<Placement> placements = new ArrayList<Placement>();
        List<Set<String>> placementIds = new ArrayList<Set<String>>();
        Set<String> own = new LinkedHashSet<String>(wanted);
        own.retainAll(PackWorlds.built(world));
        Found inRings = null;
        if (!own.isEmpty()) {
            inRings = PackWorlds.locate(world, from, own, placements, placementIds);
            wanted = new ArrayList<String>(wanted);
            wanted.removeAll(own);
        }

        Map<SetEntry, Set<String>> bySet = new LinkedHashMap<SetEntry, Set<String>>();
        List<String> byFinder = new ArrayList<String>();
        bySetOrFinder(wanted, bySet, byFinder);

        Unavailable why = null;
        for (Map.Entry<SetEntry, Set<String>> e : bySet.entrySet()) {
            Placement p = null;
            try {
                p = e.getKey().factory.in(world);
            } catch (Unavailable u) {
                why = why == null ? u : why;
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Locate: the {} placement failed in {}.", e.getKey().name, world.provider.getDimensionType().getName(), ex);
            }
            if (p != null) {
                placements.add(p);
                placementIds.add(e.getValue());
            } else {
                // The world's generator has no grid for these: an id's own finder answers, if it has one.
                for (String id : e.getValue()) {
                    if (finder(id) != null) {
                        byFinder.add(id);
                    }
                }
            }
        }

        Found best = inRings;
        double bestDistance = inRings == null ? Double.MAX_VALUE : from.distanceSq(inRings.pos);
        for (String id : byFinder) {
            BlockPos pos;
            try {
                pos = ask(finder(id), world, from);
            } catch (Unavailable u) {
                why = why == null ? u : why;
                continue;
            }
            if (pos != null) {
                double d = from.distanceSq(pos);
                if (d < bestDistance) {
                    best = new Found(pos, id);
                    bestDistance = d;
                }
            }
        }

        if (!placements.isEmpty()) {
            Found ring = inGrids(world, from, placements, placementIds, best, bestDistance, rings, skipClaimed, claim);
            if (ring != null) {
                return ring;
            }
        }
        if (best != null) {
            return best;
        }

        // A tag whose members this world cannot search: the tag's own finder (1.12.2's search).
        if (key.startsWith("#") && placements.isEmpty() && byFinder.isEmpty()) {
            Finder tagFinder = finder(key);
            if (tagFinder != null) {
                try {
                    BlockPos pos = ask(tagFinder, world, from);
                    if (pos != null) {
                        return new Found(pos, key);
                    }
                } catch (Unavailable u) {
                    why = why == null ? u : why;
                }
            }
        }
        if (why != null) {
            throw why;
        }
        return null;
    }

    /** The nearest start of the grids that beats the best so far, claimed if asked. */
    @Nullable
    private static Found inGrids(WorldServer world, BlockPos from, List<Placement> placements, List<Set<String>> placementIds,
            @Nullable Found best, double bestDistance, int rings, boolean skipClaimed, boolean claim) {
        StructureClaims claims = skipClaimed ? StructureClaims.of(world) : null;
        Found ring = searchGrids(world.getSeed(), from, placements, placementIds, best, bestDistance, rings, claims);
        if (ring != null && claims != null && claim && ring.chunk != null) {
            claims.claim(ring.id, ring.chunk.x, ring.chunk.z);
        }
        return ring;
    }

    /** Sorts ids by how they are found: with the grid of their set, or by a finder of their own. */
    private static synchronized void bySetOrFinder(Collection<String> wanted, Map<SetEntry, Set<String>> bySet, List<String> byFinder) {
        for (String id : wanted) {
            SetEntry set = SET_OF.get(id);
            if (set != null) {
                Set<String> ids = bySet.get(set);
                if (ids == null) {
                    ids = new LinkedHashSet<String>();
                    bySet.put(set, ids);
                }
                ids.add(id);
            } else if (FINDERS.containsKey(id)) {
                byFinder.add(id);
            }
        }
    }

    /** The ids a superflat world's preset lists. */
    private static Collection<String> inPreset(WorldServer world, Collection<String> wanted) {
        List<String> allowed = new ArrayList<String>();
        for (String id : wanted) {
            if (FlatWorlds.structureId(world, id)) {
                allowed.add(id);
            }
        }
        return allowed;
    }

    @Nullable
    private static synchronized Finder finder(String key) {
        return FINDERS.get(key);
    }

    @Nullable
    private static BlockPos ask(@Nullable Finder finder, WorldServer world, BlockPos from) throws Unavailable {
        if (finder == null) {
            return null;
        }
        try {
            return finder.nearest(world, from);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Locate: a structure finder failed.", e);
            return null;
        }
    }

    /** Today's ring walk over the random-spread sets ({@code findNearestMapStructure}). */
    @Nullable
    static Found searchGrids(long seed, BlockPos from, List<Placement> placements, List<Set<String>> ids,
                             @Nullable Found best, double bestDistance) {
        return searchGrids(seed, from, placements, ids, best, bestDistance, RINGS, null);
    }

    @Nullable
    static Found searchGrids(long seed, BlockPos from, List<Placement> placements, List<Set<String>> ids,
                             @Nullable Found best, double bestDistance, int rings, @Nullable StructureClaims claims) {
        int originX = from.getX() >> 4;
        int originZ = from.getZ() >> 4;
        for (int radius = 0; radius <= rings; radius++) {
            boolean foundSomething = false;
            for (int i = 0; i < placements.size(); i++) {
                Found found = firstInRing(seed, originX, originZ, radius, placements.get(i), ids.get(i), claims);
                if (found != null) {
                    foundSomething = true;
                    double d = from.distanceSq(found.pos);
                    if (d < bestDistance) {
                        bestDistance = d;
                        best = found;
                    }
                }
            }
            if (foundSomething) {
                return best;
            }
        }
        return best;
    }

    /** Today's {@code getNearestGeneratedStructure} for one ring of one grid: the first start, x outer, z inner. */
    @Nullable
    private static Found firstInRing(long seed, int originX, int originZ, int radius, Placement placement, Set<String> ids,
                                     @Nullable StructureClaims claims) {
        ScatteredPlacement grid = placement.grid();
        int spacing = grid.spacing();
        for (int x = -radius; x <= radius; x++) {
            boolean xEdge = x == -radius || x == radius;
            for (int z = -radius; z <= radius; z++) {
                boolean zEdge = z == -radius || z == radius;
                if (!xEdge && !zEdge) {
                    continue;
                }
                ChunkPos target = grid.candidate(seed, originX + spacing * x, originZ + spacing * z);
                String id;
                try {
                    id = placement.startAt(target.x, target.z);
                } catch (RuntimeException e) {
                    BackportCore.LOGGER.error("Locate: a start check failed at chunk {}, {}.", target.x, target.z, e);
                    id = null;
                }
                if (id != null && ids.contains(id) && (claims == null || !claims.claimed(id, target.x, target.z))) {
                    return new Found(placement.locatePos(target.x, target.z), id, target);
                }
            }
        }
        return null;
    }

    /** @return true if the string reads as a resource location (letters, digits, {@code _-./:}) */
    static boolean isIdLike(String s) {
        String body = s.startsWith("#") ? s.substring(1) : s;
        if (body.isEmpty()) {
            return false;
        }
        try {
            new ResourceLocation(body);
        } catch (RuntimeException e) {
            return false;
        }
        return body.matches("[a-zA-Z0-9_.\\-]+(:[a-zA-Z0-9_./\\-]+)?");
    }

    /** @return the grid sets placing any of these ids, by set name */
    static synchronized Map<String, PlacementFactory> factoriesFor(Collection<String> ids) {
        Map<String, PlacementFactory> out = new LinkedHashMap<String, PlacementFactory>();
        for (String id : ids) {
            SetEntry set = SET_OF.get(id);
            if (set != null) {
                out.put(set.name, set.factory);
            }
        }
        return out;
    }

    /** @return every grid set's factory, by set name (Structure Spacing keeps its sets away from these) */
    public static synchronized Map<String, PlacementFactory> placements() {
        Map<String, PlacementFactory> out = new LinkedHashMap<String, PlacementFactory>();
        for (SetEntry set : SETS.values()) {
            out.put(set.name, set.factory);
        }
        return out;
    }

    /** @return every grid set name, for the self-tests and the log */
    public static synchronized List<String> sets() {
        return new ArrayList<String>(SETS.keySet());
    }
}
