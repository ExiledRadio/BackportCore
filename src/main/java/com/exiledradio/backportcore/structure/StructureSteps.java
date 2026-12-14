package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;
import com.exiledradio.backportcore.terrain.WorldHeights;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCactus;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * When a data pack's structures are built: 26.4's {@code ChunkGenerator.applyBiomeDecoration}. A chunk is decorated in
 * eleven steps; each places the structures of its step ({@code "step"} in their file) and then its features, so a
 * house stands before the trees (step 9) and the snow (step 10), and the trees grow around it.
 *
 * <ul>
 * <li>A generator that runs those steps itself (Caves &amp; Cliffs Backport's) calls {@link #stamp} at the start of
 * each one: the structures go into the chunk before it is a 1.12.2 chunk, each chunk its own 16 x 16 columns, as
 * today. Their mobs come when the chunk is populated.</li>
 * <li>Any other generator has 1.12.2's one populate pass: they are built there after its lakes and before its ores,
 * plants and trees ({@link Events}); what no event announced, at the end ({@link #finish}).</li>
 * </ul>
 *
 * <p>Safe with generation and population on their own thread (Multi-Core): what is shared is concurrent maps, what
 * belongs to one chunk's decoration is its thread's, and no lock is held while a block is placed or the world is read.
 * docs/STRUCTURE_PARITY.md has the whole order.
 *
 * @since 1.9.0
 */
public final class StructureSteps {

    /** {@code GenerationStep.Decoration}, in order. */
    private static final List<String> STEPS = Collections.unmodifiableList(Arrays.asList("raw_generation", "lakes",
            "local_modifications", "underground_structures", "surface_structures", "strongholds", "underground_ores",
            "underground_decoration", "fluid_springs", "vegetal_decoration", "top_layer_modification"));
    public static final int COUNT = 11;
    public static final int UNDERGROUND_STRUCTURES = 3;
    public static final int SURFACE_STRUCTURES = 4;
    public static final int UNDERGROUND_DECORATION = 7;
    /** The trees and plants. */
    public static final int VEGETAL_DECORATION = 9;

    /** 26.4's own structures of each step that has any: they count in {@link #index}. */
    private static final List<String> UNDERGROUND = Arrays.asList("buried_treasure", "mineshaft", "mineshaft_mesa",
            "trail_ruins", "trial_chambers");
    private static final List<String> DECORATION = Arrays.asList("ancient_city", "fortress", "nether_fossil");
    private static final List<String> SURFACE = Arrays.asList("abandoned_camp_bamboo_jungle", "abandoned_camp_birch_forest",
            "abandoned_camp_cherry_grove", "abandoned_camp_dappled_forest", "abandoned_camp_flower_forest", "abandoned_camp_forest",
            "abandoned_camp_meadow", "abandoned_camp_old_growth_birch_forest", "abandoned_camp_old_growth_pine_taiga",
            "abandoned_camp_old_growth_spruce_taiga", "abandoned_camp_pale_garden", "abandoned_camp_savanna",
            "abandoned_camp_snowy_taiga", "abandoned_camp_sparse_jungle", "abandoned_camp_swamp", "abandoned_camp_taiga",
            "abandoned_camp_windswept_forest", "abandoned_camp_wooded_badlands", "bastion_remnant", "desert_pyramid", "end_city",
            "igloo", "jungle_pyramid", "mansion", "monument", "ocean_ruin_cold", "ocean_ruin_warm", "pillager_outpost",
            "ruined_portal", "ruined_portal_desert", "ruined_portal_jungle", "ruined_portal_mountain", "ruined_portal_nether",
            "ruined_portal_ocean", "ruined_portal_swamp", "shipwreck", "shipwreck_beached", "stronghold", "swamp_hut",
            "village_desert", "village_plains", "village_savanna", "village_snowy", "village_taiga");

    /** Today's {@code Identifier} order, which registries load in: the path, then the namespace. */
    private static final Comparator<ResourceLocation> REGISTRY_ORDER = Comparator.comparing(ResourceLocation::getPath)
            .thenComparing(ResourceLocation::getNamespace);

    /** Every structure's place among its step's, 26.4's own counted; made when the packs are read. */
    private static volatile Map<ResourceLocation, Integer> order = Collections.emptyMap();
    /** Per world, how many steps the chunks being populated right now have had. */
    private static final Map<World, Map<Long, Integer>> POPULATING = new ConcurrentHashMap<World, Map<Long, Integer>>();
    private static final Map<World, StampLog> LOGS = new ConcurrentHashMap<World, StampLog>();
    /** The chunk this thread is decorating. */
    private static final ThreadLocal<Plan> PLAN = new ThreadLocal<Plan>();
    /** The ground of the chunk being populated, taken before its first structure: today's {@code *_WG} heightmaps. */
    private static final ThreadLocal<Ground> GROUND = new ThreadLocal<Ground>();
    private static final ThreadLocal<Boolean> ENTITIES = new ThreadLocal<Boolean>();

    private static boolean registered;
    private static volatile boolean early = true;

    private StructureSteps() {
    }

    /** For tests: false builds everything after the chunk's trees, as before 1.9.0. */
    public static void setEarly(boolean on) {
        early = on;
    }

    /** @return a step's number ({@code "surface_structures"}: 4) */
    public static int step(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        int at = STEPS.indexOf(n.startsWith("minecraft:") ? n.substring(10) : n);
        if (at < 0) {
            throw new IllegalArgumentException("Unknown generation step " + name);
        }
        return at;
    }

    public static String name(int step) {
        return STEPS.get(step);
    }

    // ---- the order

    /** Orders the structures read. */
    static synchronized void setStructures(Collection<DataStructures.JigsawDef> structures) {
        Map<ResourceLocation, Integer> out = new HashMap<ResourceLocation, Integer>();
        Set<ResourceLocation> packs = new LinkedHashSet<ResourceLocation>();
        for (DataStructures.JigsawDef d : structures) {
            packs.add(d.id);
        }
        for (int step = 0; step < COUNT; step++) {
            TreeSet<ResourceLocation> all = new TreeSet<ResourceLocation>(REGISTRY_ORDER);
            List<String> vanilla = step == UNDERGROUND_STRUCTURES ? UNDERGROUND : step == SURFACE_STRUCTURES ? SURFACE
                    : step == UNDERGROUND_DECORATION ? DECORATION : Collections.<String>emptyList();
            for (String v : vanilla) {
                ResourceLocation id = new ResourceLocation("minecraft", v);
                if (!packs.contains(id)) {
                    all.add(id);
                }
            }
            for (DataStructures.JigsawDef d : structures) {
                if (d.step == step) {
                    all.add(d.id);
                }
            }
            int i = 0;
            for (ResourceLocation id : all) {
                out.put(id, i++);
            }
        }
        order = out;
        if (!registered && !structures.isEmpty()) {
            registered = true;
            MinecraftForge.EVENT_BUS.register(new Events());
        }
    }

    /** @return a structure's number among its step's: the {@code index} of today's {@code setFeatureSeed} */
    public static int index(ResourceLocation id) {
        Integer i = order.get(id);
        // A start saved by a world whose pack is gone: after every structure there is.
        return i == null ? order.size() : i;
    }

    /** A start and when it is built. */
    private static final class Entry {
        final StructureStart start;
        /** The generator it is of where the game or a backport lays it out, null for a data pack's. */
        @Nullable
        final MapGenStructure owner;
        final int step;
        final int index;

        Entry(DataStructures.Start start) {
            this.start = start;
            this.owner = null;
            ResourceLocation id = new ResourceLocation(start.structure());
            DataStructures.JigsawDef def = DataStructures.structure(id);
            this.step = def == null ? SURFACE_STRUCTURES : def.step;
            this.index = index(id);
        }

        Entry(StructureStart start, MapGenStructure owner, String id) {
            this.start = start;
            this.owner = owner;
            this.step = UNDERGROUND.contains(id) ? UNDERGROUND_STRUCTURES : DECORATION.contains(id) ? UNDERGROUND_DECORATION : SURFACE_STRUCTURES;
            this.index = index(new ResourceLocation("minecraft", id));
        }
    }

    // ---- the game's own structures and the backports', in a world data packs make

    /** For a generator that does something more once a start of its has been built in a chunk. Since 1.9.0. */
    public interface Finisher {
        /** @param region stands for the chunk being decorated and the ones beside it */
        void built(World region, StructureStart start, StructureBoundingBox box);
    }

    /** Generators neither {@link ScatteredStructure} nor the world's chunk generator has. */
    private static final Map<String, java.util.function.Function<World, ? extends MapGenStructure>> OTHERS =
            new java.util.LinkedHashMap<String, java.util.function.Function<World, ? extends MapGenStructure>>();

    /**
     * Has a structure a mod drives itself built in its step where {@link #placesAll}; the mod then builds none there.
     *
     * @param id today's, without its namespace
     * @param generator a world's, or null where it has none
     * @since 1.9.0
     */
    public static void register(String id, java.util.function.Function<World, ? extends MapGenStructure> generator) {
        synchronized (OTHERS) {
            OTHERS.put(id, generator);
        }
    }

    /** @return whether the world is one data packs make: every structure is built as its chunk is decorated, none when it is populated. Since 1.9.0. */
    public static boolean placesAll(World world) {
        return early && PackWorlds.makes(world);
    }

    /** The starts that reach a chunk, laid out if they are not yet. */
    private static void own(WorldServer world, int cx, int cz, List<Entry> out) {
        for (String kind : ScatteredStructure.kinds()) {
            ScatteredStructure s = ScatteredStructure.of(world, kind);
            if (s != null && !(s instanceof DataStructures.Generator)) {
                reach(world, cx, cz, s, start -> {
                    String id = s.ruledStart(world, start.getChunkPosX(), start.getChunkPosZ());
                    return id == null ? kind : id;
                }, out);
            }
        }
        synchronized (OTHERS) {
            for (Map.Entry<String, java.util.function.Function<World, ? extends MapGenStructure>> e : OTHERS.entrySet()) {
                MapGenStructure s = e.getValue().apply(world);
                if (s != null) {
                    reach(world, cx, cz, s, start -> e.getKey(), out);
                }
            }
        }
        for (Map.Entry<MapGenStructure, java.util.function.Function<StructureStart, String>> e : PackWorlds.generator(world).structures().entrySet()) {
            reach(world, cx, cz, e.getKey(), e.getValue(), out);
        }
    }

    /** The chunks each generator laid its starts out around already: it keeps them, so asking again finds nothing new. */
    private static final Map<MapGenStructure, it.unimi.dsi.fastutil.longs.LongOpenHashSet> ASKED = new java.util.WeakHashMap<MapGenStructure,
            it.unimi.dsi.fastutil.longs.LongOpenHashSet>();
    private static final int MOST_ASKED = 4096;

    private static boolean asking(MapGenStructure s, int cx, int cz) {
        synchronized (ASKED) {
            it.unimi.dsi.fastutil.longs.LongOpenHashSet asked = ASKED.get(s);
            if (asked == null) {
                asked = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
                ASKED.put(s, asked);
            } else if (asked.size() >= MOST_ASKED) {
                asked.clear();
            }
            return asked.add((long) cx << 32 | cz & 4294967295L);
        }
    }

    private static void reach(WorldServer world, int cx, int cz, MapGenStructure s, java.util.function.Function<StructureStart, String> id, List<Entry> out) {
        int x0 = cx << 4;
        int z0 = cz << 4;
        try {
            if (asking(s, cx, cz)) {
                s.generate(world, cx, cz, null);
            }
            for (StructureStart start : new ArrayList<StructureStart>(FreezeTopLayer.starts(s).values())) {
                if (start.isSizeableStructure() && start.getBoundingBox().intersectsWith(x0, z0, x0 + 15, z0 + 15)) {
                    String name = id.apply(start);
                    if (name != null) {
                        out.add(new Entry(start, s, name.startsWith("minecraft:") ? name.substring(10) : name));
                    }
                }
            }
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Could not lay out the {} near chunk {}, {}.", s.getStructureName(), cx, cz, e);
        }
    }

    private static List<Entry> ordered(List<DataStructures.Start> starts) {
        List<Entry> out = new ArrayList<Entry>(starts.size());
        for (DataStructures.Start s : starts) {
            out.add(new Entry(s));
        }
        sort(out);
        return out;
    }

    private static void sort(List<Entry> entries) {
        entries.sort(Comparator.<Entry>comparingInt(e -> e.step).thenComparingInt(e -> e.index));
    }

    /** Today's {@code StructureStart.placeInChunk}. */
    private static void place(World world, Entry e, StructureBoundingBox box, Random random) {
        if (e.owner != null) {
            DecorationRegion region = (DecorationRegion) world;
            region.building(true);
            // Today no water keeps a stronghold's rooms out.
            region.dry(e.start instanceof net.minecraft.world.gen.structure.MapGenStronghold.Start);
            List<StructureComponent> pieces = e.start.getComponents();
            List<StructureComponent> all = new ArrayList<StructureComponent>(pieces);
            try {
                e.start.generateStructure(world, random, box);
                if (pieces.size() < all.size()) {
                    // 1.12.2 gives a piece up for good where water keeps it out of one chunk, today's game only there.
                    pieces.clear();
                    pieces.addAll(all);
                }
                if (e.owner instanceof Finisher) {
                    ((Finisher) e.owner).built(world, e.start, box);
                }
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Could not build the {} at {}, {}.", e.owner.getStructureName(), box.minX, box.minZ, ex);
            } finally {
                region.dry(false);
                region.building(false);
            }
            return;
        }
        DataStructures.Start data = (DataStructures.Start) e.start;
        for (StructureComponent c : data.pieces()) {
            if (!c.getBoundingBox().intersectsWith(box)) {
                continue;
            }
            try {
                c.addComponentParts(world, random, box);
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Could not build a piece of {} at {}, {}: {}", data.structure(), box.minX, box.minZ, c, ex);
            }
        }
    }

    // ---- a generator that decorates in today's steps

    private static final class Plan {
        final World world;
        final int cx;
        final int cz;
        final List<Entry> entries;
        final DecorationRegion.Target target;
        @Nullable
        DecorationRegion region;

        Plan(World world, int cx, int cz, List<Entry> entries, DecorationRegion.Target target) {
            this.world = world;
            this.cx = cx;
            this.cz = cz;
            this.entries = entries;
            this.target = target;
        }
    }

    private static List<DataStructures.Start> startsIn(WorldServer world, int cx, int cz) {
        int x0 = cx << 4;
        int z0 = cz << 4;
        List<DataStructures.Start> starts = new ArrayList<DataStructures.Start>();
        for (DataStructures.Generator g : DataStructures.generators(world)) {
            g.startsNear(world, cx, cz, s -> {
                if (s instanceof DataStructures.Start && s.getBoundingBox().intersectsWith(x0, z0, x0 + 15, z0 + 15)) {
                    starts.add((DataStructures.Start) s);
                }
            });
        }
        return starts;
    }

    /** Today's {@code getWritableArea}: the chunk's own columns, without the world's lowest layer. */
    private static StructureBoundingBox writable(int cx, int cz, int minY, int maxYExclusive) {
        return new StructureBoundingBox(cx << 4, minY + 1, cz << 4, (cx << 4) + 15, maxYExclusive - 1, (cz << 4) + 15);
    }

    /**
     * Places the structures of one decoration step in a chunk being decorated, before that step's features: each
     * structure in registry order, each start's pieces in their order, clipped to the chunk. Call for every step, 0 to
     * {@link #COUNT} - 1, on the thread that decorates the chunk.
     *
     * @param target the chunk and the ones around it, as that generator holds them
     */
    public static void stamp(WorldServer world, int cx, int cz, int step, DecorationRegion.Target target) {
        Plan plan = PLAN.get();
        if (step == 0 || plan == null || plan.world != world || plan.cx != cx || plan.cz != cz) {
            List<Entry> entries = early ? ordered(startsIn(world, cx, cz)) : Collections.<Entry>emptyList();
            if (placesAll(world)) {
                entries = new ArrayList<Entry>(entries);
                own(world, cx, cz, entries);
                sort(entries);
            }
            plan = new Plan(world, cx, cz, entries, target);
            PLAN.set(plan);
            if (!entries.isEmpty()) {
                // Before the first block: a chunk with some of it must never get it a second time.
                log(world).add(cx, cz);
            }
        }
        boolean any = false;
        // One random for each structure, which its starts share: two of them in a chunk go on drawing from it.
        Random random = null;
        int of = -1;
        for (Entry e : plan.entries) {
            if (e.step != step) {
                continue;
            }
            if (plan.region == null) {
                plan.region = log(world).region(world, plan.target);
            }
            any = true;
            if (random == null || of != e.index) {
                random = target.random(e.index, step);
                of = e.index;
            }
            place(plan.region, e, writable(cx, cz, target.minY(), target.maxYExclusive()), random);
        }
        if (any) {
            plan.region.flush();
        }
        if (step == COUNT - 1) {
            if (plan.region != null) {
                log(world).giveBack(plan.region);
            }
            PLAN.remove();
        }
    }

    /** @return how many {@link DecorationRegion}s the world has needed: one for each thread that decorates at a time */
    public static int regionsMade(WorldServer world) {
        return log(world).regionsMade();
    }

    /** @return true if the chunk's structures went in as it was decorated ({@link #stamp}) */
    public static boolean stamped(World world, int cx, int cz) {
        return world instanceof WorldServer && log((WorldServer) world).contains(cx, cz);
    }

    /**
     * Spawns the mobs, item frames and paintings of the structures stamped in a chunk, once, as it is populated: the
     * chunk and the ones beside it are in the world.
     */
    private static void spawnEntities(WorldServer world, int cx, int cz) {
        ENTITIES.set(Boolean.TRUE);
        try {
            StructureBoundingBox box = writable(cx, cz, WorldHeights.minY(world), WorldHeights.maxYExclusive(world));
            for (Entry e : ordered(startsIn(world, cx, cz))) {
                place(world, e, box, random(world, e, cx, cz));
            }
        } finally {
            ENTITIES.remove();
        }
    }

    /** @return true while {@link #spawnEntities} runs: pieces spawn their mobs and place nothing */
    static boolean entitiesOnly() {
        return ENTITIES.get() != null;
    }

    private static Random random(WorldServer world, Entry e, int cx, int cz) {
        return StructureRandoms.start(world.getSeed() + 10000L * e.step + e.index, cx, cz);
    }

    /**
     * The tile entity of a block {@link DecorationRegion.Target#set} was given, for its place in the world. A loot
     * table with no seed gets the place's own, so a chest holds the same each time the world is made.
     */
    @Nullable
    public static TileEntity tile(World world, BlockPos pos, IBlockState state, @Nullable NBTTagCompound data) {
        if (!state.getBlock().hasTileEntity(state)) {
            return null;
        }
        TileEntity te = state.getBlock().createTileEntity(world, state);
        if (te == null) {
            return null;
        }
        if (data == null) {
            // As the block makes it: an empty chest, a red bed. Without it the client draws nothing there.
            te.setPos(pos);
            te.setWorld(world);
            return te;
        }
        NBTTagCompound tag = data.copy();
        tag.setInteger("x", pos.getX());
        tag.setInteger("y", pos.getY());
        tag.setInteger("z", pos.getZ());
        if (tag.hasKey("LootTable") && tag.getLong("LootTableSeed") == 0L) {
            tag.setLong("LootTableSeed", lootSeed(world, pos));
        }
        // Its world last, as a loaded tile gets it: a spawner with a world looks up its block, in a chunk still being made.
        te.readFromNBT(tag);
        te.setWorld(world);
        return te;
    }

    /** A place's loot seed, never 0 (1.12.2's "roll anew"). */
    static long lootSeed(World world, BlockPos pos) {
        long seed = new Random(world.getSeed() ^ ModernTemplate.positionSeed(pos)).nextLong();
        return seed == 0L ? 1L : seed;
    }

    private static StampLog log(WorldServer world) {
        StampLog log = LOGS.get(world);
        if (log == null) {
            StampLog made = new StampLog(world);
            log = LOGS.putIfAbsent(world, made);
            if (log == null) {
                log = made;
            }
        }
        return log;
    }

    // ---- 1.12.2's populate

    /** The ground of the 16 x 16 columns a populate fills, as it was before anything was built or grown there. */
    private static final class Ground {
        final World world;
        final int x0;
        final int z0;
        final int[] surface = new int[256];
        final int[] floor = new int[256];

        Ground(World world, int x0, int z0) {
            this.world = world;
            this.x0 = x0;
            this.z0 = z0;
            for (int i = 0; i < 256; i++) {
                int x = x0 + (i >> 4);
                int z = z0 + (i & 15);
                this.surface[i] = ground(world, x, z, true);
                this.floor[i] = ground(world, x, z, false);
            }
        }
    }

    /**
     * One above the ground: today's {@code WORLD_SURFACE_WG} (or, under the water, {@code OCEAN_FLOOR_WG}), which is
     * taken before anything grows, so leaves, trunks and plants are not ground.
     */
    static int ground(World world, int x, int z, boolean water) {
        Chunk chunk = world.getChunk(x >> 4, z >> 4);
        int bottom = WorldHeights.minY(world);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = WorldHeights.topOfFilledSections(world, chunk); y >= bottom; y--) {
            IBlockState state = world.getBlockState(pos.setPos(x, y, z));
            Material m = state.getMaterial();
            if (m == Material.AIR) {
                continue;
            }
            if (m.isLiquid()) {
                if (water) {
                    return y + 1;
                }
                continue;
            }
            Block b = state.getBlock();
            // Wood: logs, huge mushrooms and bamboo of any mod; no generator's terrain is made of it.
            if (!m.blocksMovement() || m == Material.LEAVES || m == Material.GOURD || m == Material.WOOD || b instanceof BlockCactus
                    || b.isLeaves(state, world, pos) || b.isFoliage(world, pos) || b.isWood(world, pos)) {
                continue;
            }
            return y + 1;
        }
        return bottom;
    }

    /**
     * @param heightmap today's name of one taken before decoration ({@code WORLD_SURFACE_WG}, {@code OCEAN_FLOOR_WG})
     * @return a column's height there, or null where no chunk is being built (a command placing a structure)
     */
    @Nullable
    static Integer groundAt(World world, String heightmap, int x, int z) {
        if (world instanceof DecorationRegion) {
            DecorationRegion.Target t = ((DecorationRegion) world).target();
            return t.readable(x, z) ? t.height(heightmap, x, z) : t.minY();
        }
        boolean water = !heightmap.startsWith("OCEAN_FLOOR");
        Ground g = GROUND.get();
        return g == null || g.world != world || x < g.x0 || x > g.x0 + 15 || z < g.z0 || z > g.z0 + 15 ? null
                : Integer.valueOf((water ? g.surface : g.floor)[(x - g.x0) << 4 | (z - g.z0)]);
    }

    /**
     * Builds the structures of every step up to {@code last} that the populate of chunk (cx, cz) has not built: its
     * 16 x 16 columns, 8 to 23, without the chunks {@link #stamp} filled.
     *
     * @param grown true after the chunk's trees and snow: a structure built now is snowed on again
     */
    private static void build(WorldServer world, int cx, int cz, int last, boolean grown) {
        Map<Long, Integer> populating = POPULATING.computeIfAbsent(world, w -> new ConcurrentHashMap<Long, Integer>());
        long key = ChunkPos.asLong(cx, cz);
        Integer known = populating.get(key);
        int from = known == null ? 0 : known;
        if (from > last) {
            return;
        }
        populating.put(key, last + 1);
        int x0 = (cx << 4) + 8;
        int z0 = (cz << 4) + 8;
        List<Entry> entries = new ArrayList<Entry>();
        List<DataStructures.Start> starts = new ArrayList<DataStructures.Start>();
        for (DataStructures.Generator g : DataStructures.generators(world)) {
            g.startsInPopulate(world, cx, cz, new StructureBoundingBox(x0, z0, x0 + 15, z0 + 15), starts);
        }
        for (Entry e : ordered(starts)) {
            if (e.step >= from && e.step <= last) {
                entries.add(e);
            }
        }
        List<StructureBoundingBox> boxes = entries.isEmpty() ? Collections.<StructureBoundingBox>emptyList() : boxes(world, cx, cz);
        if (boxes.isEmpty()) {
            return;
        }
        Set<StructureStart> built = new LinkedHashSet<StructureStart>();
        Ground outer = GROUND.get();
        GROUND.set(new Ground(world, x0, z0));
        try {
            for (Entry e : entries) {
                Random random = random(world, e, cx, cz);
                for (StructureBoundingBox box : boxes) {
                    place(world, e, box, random);
                }
                built.add(e.start);
            }
        } finally {
            if (outer == null) {
                GROUND.remove();
            } else {
                GROUND.set(outer);
            }
        }
        // Trees a neighbor's populate had grown here (or this one's, at the end) lose the leaves of what was cut.
        CutTrees.afterBuilding(world, built, cx, cz);
        if (grown) {
            FreezeTopLayer.afterBuilding(world, built, cx, cz);
        }
    }

    /** The populate's columns, less the chunks whose structures are in already. */
    private static List<StructureBoundingBox> boxes(WorldServer world, int cx, int cz) {
        int low = Math.min(1, WorldHeights.minY(world));
        int high = Math.max(512, WorldHeights.maxYExclusive(world));
        int x0 = (cx << 4) + 8;
        int z0 = (cz << 4) + 8;
        List<StructureBoundingBox> quarters = new ArrayList<StructureBoundingBox>();
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                if (!stamped(world, cx + dx, cz + dz)) {
                    quarters.add(new StructureBoundingBox(x0 + 8 * dx, low, z0 + 8 * dz, x0 + 8 * dx + 7, high, z0 + 8 * dz + 7));
                }
            }
        }
        return quarters.size() == 4
                ? Collections.singletonList(new StructureBoundingBox(x0, low, z0, x0 + 15, high, z0 + 15)) : quarters;
    }

    /** The end of a chunk's populate ({@link ScatteredStructure}'s world generator): what no event built. */
    static void finish(WorldServer world, int cx, int cz) {
        try {
            build(world, cx, cz, COUNT - 1, true);
            if (stamped(world, cx, cz)) {
                spawnEntities(world, cx, cz);
            }
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Could not build the structures of chunk {}, {}.", cx, cz, e);
        } finally {
            Map<Long, Integer> populating = POPULATING.get(world);
            if (populating != null) {
                populating.remove(ChunkPos.asLong(cx, cz));
            }
        }
    }

    /** Where 1.12.2's populate has come to today's steps. */
    public static final class Events {

        private static void upTo(World world, int cx, int cz, int last) {
            if (!early || !(world instanceof WorldServer) || DataStructures.generators((WorldServer) world).isEmpty()) {
                return;
            }
            try {
                build((WorldServer) world, cx, cz, last, false);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("Could not build the structures of chunk {}, {}.", cx, cz, e);
            }
        }

        /** The Nether and the End: their populates have no lakes, and grow their first plants right after this. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void start(PopulateChunkEvent.Pre event) {
            if (event.getWorld().provider.getDimension() != 0) {
                upTo(event.getWorld(), event.getChunkX(), event.getChunkZ(), VEGETAL_DECORATION);
            }
        }

        /**
         * After the lakes (step 1). 1.12.2's dungeons come next, then the biome's decorator, where some biomes
         * (roofed forest, taiga, savanna) plant before they announce it: this is the last moment before any tree.
         */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void dungeons(PopulateChunkEvent.Populate event) {
            if (event.getType() == PopulateChunkEvent.Populate.EventType.DUNGEON) {
                upTo(event.getWorld(), event.getChunkX(), event.getChunkZ(), VEGETAL_DECORATION);
                TreePaths.before(event.getWorld(), event.getChunkX(), event.getChunkZ());
            }
        }

        /** A generator without dungeons (a superflat, another mod's world): before the biome's decorator. */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void decorate(DecorateBiomeEvent.Pre event) {
            ChunkPos c = event.getChunkPos();
            upTo(event.getWorld(), c.x, c.z, VEGETAL_DECORATION);
            TreePaths.before(event.getWorld(), c.x, c.z);
        }

        /** The chunk's trees stand: the paths they cover become dirt. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void grown(PopulateChunkEvent.Post event) {
            TreePaths.after(event.getWorld(), event.getChunkX(), event.getChunkZ());
        }

        @SubscribeEvent
        public void unload(WorldEvent.Unload event) {
            POPULATING.remove(event.getWorld());
            TreePaths.unload(event.getWorld());
            StampLog log = LOGS.remove(event.getWorld());
            if (log != null) {
                log.close();
            }
        }
    }
}
