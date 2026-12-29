package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.structure.ConcentricRings;
import com.exiledradio.backportcore.structure.DataPlacement;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.HeightProviders;
import com.exiledradio.backportcore.structure.ScatteredPlacement;
import com.exiledradio.backportcore.structure.StartRule;
import com.exiledradio.backportcore.structure.StructureRandoms;
import com.exiledradio.backportcore.structure.Structures;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.gen.PackData;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.exiledradio.backportcore.worldgen.pack.gen.Vanilla;
import com.exiledradio.backportcore.worldgen.pack.world.Level;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/**
 * Where the game's own structures start in a world a pack makes: today's structure sets, as the packs leave them, on
 * the pack's ground and biomes. Who builds them, and how they look, is the affair of 1.12.2 and the backports.
 */
final class Starts {
    private static final int KEPT = 8192;
    private static final String NOTHING = "";

    /** One structure of a set. */
    private final class Member {
        final String id;
        final int weight;
        final JsonObject json;
        final Set<String> biomes;
        final String type;

        Member(String id, int weight, JsonObject json) {
            this.id = id;
            this.weight = weight;
            this.json = json;
            this.biomes = new HashSet<String>(Starts.this.tags.list(json.get("biomes")));
            String t = json.get("type").getAsString();
            this.type = t.startsWith("minecraft:") ? t.substring(10) : t;
        }
    }

    /** One structure set. */
    final class Group {
        final String id;
        final DataPlacement placement;
        private final List<Member> members = new ArrayList<Member>();
        private final Map<Long, String> known = new LinkedHashMap<Long, String>(256, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, String> eldest) {
                return this.size() > KEPT;
            }
        };
        @Nullable
        private Future<List<ChunkPos>> rings;

        Group(String id, DataPlacement placement) {
            this.id = id;
            this.placement = placement;
        }

        /** The chunks of a set that lies in rings, in order. */
        List<ChunkPos> rings() {
            try {
                return this.rings.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            } catch (ExecutionException e) {
                throw new IllegalStateException(this.id, e.getCause());
            }
        }

        boolean candidate(int x, int z) {
            long seed = Starts.this.seed;
            if (this.placement.rings() == null) {
                return this.placement.isStructureChunk(seed, x, z, Starts.this::placement);
            }
            return this.placement.passesFrequency(seed, x, z) && this.rings().contains(new ChunkPos(x, z));
        }

        /** @return the id of the structure that starts in the chunk, or null */
        @Nullable
        synchronized String at(int x, int z) {
            if (this.placement.rings() == null && !this.placement.grid().isCandidate(Starts.this.seed, x, z)) {
                return null;
            }
            Long key = ChunkPos.asLong(x, z) * 0x9E3779B97F4A7C15L;
            String id = this.known.get(key);
            if (id == null) {
                id = this.candidate(x, z) ? this.choose(x, z) : NOTHING;
                this.known.put(key, id);
            }
            return id.isEmpty() ? null : id;
        }

        /** Draws by weight until one can start there. */
        private String choose(int x, int z) {
            List<Member> left = new ArrayList<Member>(this.members);
            if (left.size() == 1) {
                return Starts.this.starts(left.get(0), x, z) ? left.get(0).id : NOTHING;
            }
            int total = 0;
            for (Member m : left) {
                total += m.weight;
            }
            Random random = StructureRandoms.start(Starts.this.seed, x, z);
            while (!left.isEmpty()) {
                int pick = random.nextInt(total);
                int i = 0;
                while ((pick -= left.get(i).weight) >= 0) {
                    i++;
                }
                Member m = left.remove(i);
                if (Starts.this.starts(m, x, z)) {
                    return m.id;
                }
                total -= m.weight;
            }
            return NOTHING;
        }
    }

    private final WorldServer world;
    private final Level level;
    private final long seed;
    private final Tags tags;
    private final Set<String> possible = new HashSet<String>();
    final Map<String, Group> groups = new LinkedHashMap<String, Group>();
    private final Map<String, DataPlacement> placements = new HashMap<String, DataPlacement>();
    private final Set<String> monument;
    private final Set<String> built = new HashSet<String>();

    Starts(WorldServer world, Level level, ExecutorService workers) {
        this.world = world;
        this.level = level;
        this.seed = world.getSeed();
        PackData data = level.data;
        this.tags = new Tags(data, "worldgen/biome");
        this.monument = this.tags.get("minecraft:required_ocean_monument_surrounding");
        for (PackBiome b : level.possible()) {
            this.possible.add(b.id);
        }
        // Today's order: by path, then by namespace. Only a set that has one of the game's own is this class's affair.
        for (String id : Vanilla.get().ids("worldgen/structure_set")) {
            this.read(id, data);
        }
        for (String id : data.ids("structure_set")) {
            if (!this.placements.containsKey(id)) {
                this.read(id, data);
            }
        }
        for (final Group g : this.groups.values()) {
            final ConcentricRings rings = g.placement.rings();
            if (rings != null) {
                g.rings = workers.submit(new Callable<List<ChunkPos>>() {
                    @Override
                    public List<ChunkPos> call() {
                        if (rings == ConcentricRings.ORIGIN) {
                            int[] at = Starts.this.level.origin();
                            return Collections.singletonList(new ChunkPos(at[0], at[1]));
                        }
                        return rings.generate(Starts.this.level.flat() ? 0L : Starts.this.seed, Starts.this::area, Starts.this.level.fixed());
                    }
                });
            }
        }
    }

    private void read(String id, PackData data) {
        try {
            JsonElement json = data.json("structure_set", id);
            if (json == null || !json.isJsonObject()) {
                return;
            }
            DataPlacement placement = DataPlacement.readAny(json.getAsJsonObject().getAsJsonObject("placement"));
            this.placements.put(id, placement);
            Group g = new Group(id, placement);
            boolean own = false;
            boolean here = false;
            for (JsonElement e : json.getAsJsonObject().getAsJsonArray("structures")) {
                JsonObject o = e.getAsJsonObject();
                if (!o.get("structure").isJsonPrimitive()) {
                    continue;
                }
                String of = full(o.get("structure").getAsString());
                JsonElement file = data.json("structure", of);
                if (file == null || !file.isJsonObject()) {
                    continue;
                }
                Member m = new Member(of, o.get("weight").getAsInt(), file.getAsJsonObject());
                g.members.add(m);
                own |= of.startsWith("minecraft:");
                for (String b : m.biomes) {
                    here |= this.possible.contains(b);
                }
            }
            if (own && here && this.level.hasSet(id)) {
                this.groups.put(id, g);
            }
        } catch (UnsupportedOperationException e) {
            BackportCore.LOGGER.warn("Structure set {}: no such placement, {}.", id, e.getMessage());
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Structure set {} can't be read: {}", id, e.toString());
        }
    }

    private static String full(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }

    @Nullable
    private DataPlacement placement(ResourceLocation id) {
        return this.placements.get(id.toString());
    }

    private String[] area(int x, int z, int size) {
        String[] out = new String[size * size];
        for (int dz = 0; dz < size; dz++) {
            for (int dx = 0; dx < size; dx++) {
                out[dz * size + dx] = this.level.coarse(x + dx, 0, z + dz).id;
            }
        }
        return out;
    }

    // ---- asking

    /** @return the sets that any of these can start by */
    private List<Group> of(Collection<String> ids) {
        List<Group> out = new ArrayList<Group>();
        for (Group g : this.groups.values()) {
            for (Member m : g.members) {
                if (ids.contains(m.id)) {
                    out.add(g);
                    break;
                }
            }
        }
        return out;
    }

    Kind kind(String... ids) {
        Kind k = new Kind(ids);
        this.built.addAll(k.ids);
        return k;
    }

    /** @return whether one of the game's structures can start here: a set the dimension has, and a biome */
    boolean any(String... ids) {
        List<String> full = new ArrayList<String>();
        for (String id : ids) {
            full.add("minecraft:" + id);
        }
        for (Group g : this.of(full)) {
            for (Member m : g.members) {
                for (String b : full.contains(m.id) ? m.biomes : Collections.<String>emptySet()) {
                    if (this.possible.contains(b)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The game's structures this class's world builds itself, wherever no backport registered them. */
    Set<String> built() {
        return this.built;
    }

    /**
     * Where {@code /locate} looks for some of {@link #built}, as today: grids it walks, and first the nearest of the sets
     * that lie in rings.
     *
     * @return that one, or null
     */
    @Nullable
    StructureLocate.Found locate(BlockPos from, Set<String> wanted, List<StructureLocate.Placement> grids, List<Set<String>> ids) {
        StructureLocate.Found best = null;
        double bestAway = Double.MAX_VALUE;
        for (final Group g : this.of(wanted)) {
            if (g.placement.rings() == null) {
                grids.add(new StructureLocate.Grid(g.placement.grid(), g::at, g.placement.offsetX(), g.placement.offsetY(), g.placement.offsetZ()));
                ids.add(wanted);
                continue;
            }
            for (ChunkPos c : g.rings()) {
                double away = from.distanceSq((c.x << 4) + 8, 32, (c.z << 4) + 8);
                String id = away < bestAway ? g.at(c.x, c.z) : null;
                if (id != null && wanted.contains(id)) {
                    best = new StructureLocate.Found(new BlockPos((c.x << 4) + g.placement.offsetX(), g.placement.offsetY(), (c.z << 4) + g.placement.offsetZ()), id, c);
                    bestAway = away;
                }
            }
        }
        return best;
    }

    /** Some of the game's structures, wherever they start. */
    final class Kind {
        private final Set<String> ids = new HashSet<String>();
        final List<Group> groups;

        private Kind(String... ids) {
            for (String id : ids) {
                this.ids.add("minecraft:" + id);
            }
            this.groups = Starts.this.of(this.ids);
        }

        /** @return the id, without its namespace, of the one that starts in the chunk, or null */
        @Nullable
        String at(int x, int z) {
            for (Group g : this.groups) {
                String id = g.at(x, z);
                if (id != null && this.ids.contains(id)) {
                    return id.substring(10);
                }
            }
            return null;
        }

        /** Every chunk one starts in, within a square around a chunk. */
        List<ChunkPos> near(int x, int z, int radius) {
            List<ChunkPos> out = new ArrayList<ChunkPos>();
            for (Group g : this.groups) {
                if (g.placement.rings() != null) {
                    for (ChunkPos c : g.rings()) {
                        if (Math.abs(c.x - x) <= radius && Math.abs(c.z - z) <= radius && this.at(c.x, c.z) != null) {
                            out.add(c);
                        }
                    }
                    continue;
                }
                int s = g.placement.grid().spacing();
                for (int gx = Math.floorDiv(x - radius, s); gx <= Math.floorDiv(x + radius, s); gx++) {
                    for (int gz = Math.floorDiv(z - radius, s); gz <= Math.floorDiv(z + radius, s); gz++) {
                        ChunkPos c = g.placement.grid().candidate(Starts.this.seed, gx * s, gz * s);
                        if (Math.abs(c.x - x) <= radius && Math.abs(c.z - z) <= radius && this.at(c.x, c.z) != null) {
                            out.add(c);
                        }
                    }
                }
            }
            return out;
        }

        /** The middle of the nearest chunk one starts in, or null. */
        @Nullable
        BlockPos nearest(BlockPos from, boolean unexplored) {
            int x = from.getX() >> 4;
            int z = from.getZ() >> 4;
            ChunkPos best = null;
            long bestAway = Long.MAX_VALUE;
            for (Group g : this.groups) {
                // As far as today's /locate: a hundred cells of the grid.
                int s = g.placement.rings() != null ? 1 << 20 : Math.max(1, g.placement.grid().spacing());
                for (int r = 0; r <= (g.placement.rings() != null ? 0 : 100); r++) {
                    if (best != null && (long) (r - 1) * s * (r - 1) * s > bestAway) {
                        break;
                    }
                    List<ChunkPos> ring = g.placement.rings() != null ? g.rings() : this.ring(g, x, z, r);
                    for (ChunkPos c : ring) {
                        long away = (long) (c.x - x) * (c.x - x) + (long) (c.z - z) * (c.z - z);
                        if (away < bestAway && this.at(c.x, c.z) != null && !(unexplored && Starts.this.world.isChunkGeneratedAt(c.x, c.z))) {
                            best = c;
                            bestAway = away;
                        }
                    }
                }
            }
            return best == null ? null : new BlockPos((best.x << 4) + 8, 64, (best.z << 4) + 8);
        }

        private List<ChunkPos> ring(Group g, int x, int z, int r) {
            List<ChunkPos> out = new ArrayList<ChunkPos>();
            ScatteredPlacement grid = g.placement.grid();
            int s = grid.spacing();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz += Math.abs(dx) == r || r == 0 ? 1 : 2 * r) {
                    out.add(grid.candidate(Starts.this.seed, x + dx * s, z + dz * s));
                }
            }
            return out;
        }
    }

    /** What a backport that builds one of these goes by, or null where it goes by its own rule. */
    @Nullable
    StartRule rule(String kind) {
        final Kind k;
        switch (kind) {
            case Structures.SHIPWRECK:
                k = new Kind("shipwreck", "shipwreck_beached");
                break;
            case Structures.OCEAN_RUIN:
                k = new Kind("ocean_ruin_cold", "ocean_ruin_warm");
                break;
            case Structures.BURIED_TREASURE:
                k = new Kind("buried_treasure");
                break;
            case Structures.RUINED_PORTAL:
                k = new Kind("ruined_portal", "ruined_portal_desert", "ruined_portal_jungle", "ruined_portal_swamp", "ruined_portal_mountain",
                        "ruined_portal_ocean", "ruined_portal_nether");
                break;
            case Structures.PILLAGER_OUTPOST:
                k = new Kind("pillager_outpost");
                break;
            case Structures.VILLAGE:
                k = new Kind("village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga");
                break;
            case Structures.BASTION_REMNANT:
            case Structures.TRIAL_CHAMBERS:
            case Structures.ANCIENT_CITY:
            case Structures.TRAIL_RUINS:
            case Structures.NETHER_FOSSIL:
                k = new Kind(kind);
                break;
            case "abandoned_camp": {
                List<String> camps = new ArrayList<String>();
                for (Group g : this.groups.values()) {
                    for (Member m : g.members) {
                        if (m.id.startsWith("minecraft:abandoned_camp")) {
                            camps.add(m.id.substring(10));
                        }
                    }
                }
                k = new Kind(camps.toArray(new String[0]));
                break;
            }
            default:
                return null;
        }
        // Where the packs leave the kind no place, nothing starts; a grid is needed all the same.
        final ScatteredPlacement grid = k.groups.isEmpty() || k.groups.get(0).placement.rings() != null ? new ScatteredPlacement(32, 8, 0)
                : k.groups.get(0).placement.grid();
        return new StartRule() {
            @Override
            public ScatteredPlacement grid() {
                return grid;
            }

            @Nullable
            @Override
            public String startAt(int chunkX, int chunkZ) {
                return k.at(chunkX, chunkZ);
            }
        };
    }

    // ---- can it start there

    private boolean in(Member m, int x, int y, int z) {
        return m.biomes.contains(this.level.coarse(x >> 2, y >> 2, z >> 2).id);
    }

    /** Whether any height of the column has one of its biomes: most places are settled without asking how high the ground is. */
    private boolean column(Member m, int x, int z) {
        for (int y = this.level.minY - 1 >> 2; y <= this.level.minY + this.level.height - 1 >> 2; y++) {
            if (m.biomes.contains(this.level.coarse(x >> 2, y, z >> 2).id)) {
                return true;
            }
        }
        return false;
    }

    private int top(int x, int z, boolean floor) {
        return this.level.bare(x, z)[floor ? 1 : 0] - 1;
    }

    private int lowest(int x, int z, int dx, int dz) {
        return Math.min(Math.min(this.top(x, z, false), this.top(x, z + dz, false)), Math.min(this.top(x + dx, z, false), this.top(x + dx, z + dz, false)));
    }

    private boolean onTop(Member m, int chunkX, int chunkZ, boolean floor) {
        int x = (chunkX << 4) + 8;
        int z = (chunkZ << 4) + 8;
        return this.column(m, x, z) && this.in(m, x, this.top(x, z, floor), z);
    }

    private boolean starts(Member m, int chunkX, int chunkZ) {
        boolean any = false;
        for (String b : m.biomes) {
            any |= this.possible.contains(b);
        }
        if (!any) {
            return false;
        }
        int x = chunkX << 4;
        int z = chunkZ << 4;
        switch (m.type) {
            case "desert_pyramid":
                return this.column(m, x + 8, z + 8) && this.lowest(x, z, 21, 21) >= this.level.seaLevel() && this.onTop(m, chunkX, chunkZ, false);
            case "jungle_temple":
                return this.column(m, x + 8, z + 8) && this.lowest(x, z, 12, 15) >= this.level.seaLevel() && this.onTop(m, chunkX, chunkZ, false);
            case "igloo":
            case "swamp_hut":
                return this.onTop(m, chunkX, chunkZ, false);
            case "shipwreck":
                return this.onTop(m, chunkX, chunkZ, !(m.json.has("is_beached") && m.json.get("is_beached").getAsBoolean()));
            case "ocean_ruin":
            case "buried_treasure":
                return this.onTop(m, chunkX, chunkZ, true);
            case "ocean_monument":
                return this.sea(x + 9, z + 9) && this.onTop(m, chunkX, chunkZ, true);
            case "woodland_mansion":
            case "end_city": {
                if (!this.column(m, x + 7, z + 7)) {
                    return false;
                }
                int y = this.five(StructureRandoms.start(this.seed, chunkX, chunkZ).nextInt(4), x + 7, z + 7);
                return y >= 60 && this.in(m, x + 7, y, z + 7);
            }
            case "mineshaft":
                // Today's height comes from the finished shafts.
                return this.column(m, x + 8, z) && this.in(m, x + 8, Own.Mineshaft.lay(this.world, this.level, this.level.minY,
                        m.json.has("mineshaft_type") && m.json.get("mineshaft_type").getAsString().equals("mesa"), chunkX, chunkZ).getComponents().get(0)
                        .getBoundingBox().minY, z);
            case "stronghold":
                return this.in(m, x, 0, z);
            case "fortress":
                return this.in(m, x, 64, z);
            case "ruined_portal":
                return this.portal(m, chunkX, chunkZ);
            case "jigsaw":
                return this.jigsaw(m, chunkX, chunkZ);
            case "nether_fossil":
                return this.fossil(m, chunkX, chunkZ) != null;
            default:
                return false;
        }
    }

    /** The lowest of four corners five blocks apart, whichever way the building faces. */
    int five(int rotation, int x, int z) {
        return this.lowest(x, z, rotation == 1 || rotation == 2 ? -5 : 5, rotation == 2 || rotation == 3 ? -5 : 5);
    }

    private boolean sea(int x, int z) {
        int y = this.level.seaLevel();
        for (int qz = z - 29 >> 2; qz <= z + 29 >> 2; qz++) {
            for (int qx = x - 29 >> 2; qx <= x + 29 >> 2; qx++) {
                for (int qy = y - 29 >> 2; qy <= y + 29 >> 2; qy++) {
                    if (!this.monument.contains(this.level.coarse(qx, qy, qz).id)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** The floor a fossil lies on: the first under a random height of a random column, above the lava sea. */
    @Nullable
    private BlockPos fossil(Member m, int chunkX, int chunkZ) {
        Random random = StructureRandoms.start(this.seed, chunkX, chunkZ);
        int x = (chunkX << 4) + random.nextInt(16);
        int z = (chunkZ << 4) + random.nextInt(16);
        int sea = this.level.seaLevel();
        int y = HeightProviders.read(m.json.get("height")).sample(random, this.heights());
        byte[] column = this.level.whole(x, z);
        while (y > sea) {
            boolean air = this.block(column, y) == 0;
            y--;
            if (air && this.block(column, y) == 2) {
                break;
            }
        }
        return y > sea && this.in(m, x, y, z) ? new BlockPos(x, y, z) : null;
    }

    private HeightProviders.Context heights() {
        Numbers.Heights h = this.level.heights();
        return new HeightProviders.Context(h.minY, h.height, h.seaLevel, true);
    }

    private int block(byte[] column, int y) {
        int i = y - this.level.minY;
        return i >= 0 && i < column.length ? column[i] : 0;
    }

    /** Where the fossil of a chunk one starts in lies, or null. */
    @Nullable
    BlockPos fossil(int chunkX, int chunkZ) {
        for (Group g : this.of(Collections.singletonList("minecraft:nether_fossil"))) {
            String id = g.at(chunkX, chunkZ);
            for (Member m : g.members) {
                if (m.id.equals(id) && m.type.equals("nether_fossil")) {
                    return this.fossil(m, chunkX, chunkZ);
                }
            }
        }
        return null;
    }

    private boolean jigsaw(Member m, int chunkX, int chunkZ) {
        DataStructures.JigsawDef def = DataStructures.structure(new ResourceLocation(m.id));
        if (def != null) {
            return DataStructures.startOf(def, this.world, chunkX, chunkZ) != null;
        }
        String pool = m.json.has("start_pool") && m.json.get("start_pool").isJsonPrimitive() ? full(m.json.get("start_pool").getAsString()) : "";
        JsonElement known = pool.startsWith("minecraft:") ? Vanilla.get().json("minecraft", "starts", pool.substring(10)) : null;
        if (known == null || m.json.has("start_jigsaw_name") && known.getAsJsonArray().get(0).getAsJsonArray().size() < 7) {
            return false;
        }
        Random random = StructureRandoms.start(this.seed, chunkX, chunkZ);
        int y = !m.json.has("start_height") ? 0 : HeightProviders.read(m.json.get("start_height")).sample(random, this.heights());
        int rotation = random.nextInt(4);
        int total = 0;
        for (JsonElement e : known.getAsJsonArray()) {
            total += e.getAsJsonArray().get(0).getAsInt();
        }
        int pick = random.nextInt(total);
        JsonArray of = null;
        for (JsonElement e : known.getAsJsonArray()) {
            pick -= e.getAsJsonArray().get(0).getAsInt();
            if (pick < 0) {
                of = e.getAsJsonArray();
                break;
            }
        }
        int w = of.get(1).getAsInt() - 1;
        int d = of.get(3).getAsInt() - 1;
        int dx = rotation == 0 ? w : rotation == 1 ? -d : rotation == 2 ? -w : d;
        int dz = rotation == 0 ? d : rotation == 1 ? w : rotation == 2 ? -d : -w;
        // The middle of a box, rounded as today.
        int x = chunkX << 4;
        int z = chunkZ << 4;
        if (m.json.has("start_jigsaw_name")) {
            // The jigsaw of that name lies at the chunk's corner, not the piece's own.
            int[] a = turn(of.get(4).getAsInt(), of.get(6).getAsInt(), rotation, 0, 0);
            x -= a[0];
            z -= a[1];
        }
        x = (x * 2 + dx) / 2;
        z = (z * 2 + dz) / 2;
        if (m.json.has("project_start_to_heightmap")) {
            if (!this.column(m, x, z)) {
                return false;
            }
            y += this.level.bare(x, z)[m.json.get("project_start_to_heightmap").getAsString().startsWith("OCEAN_FLOOR") ? 1 : 0];
        }
        return this.in(m, x, y, z);
    }

    private static int between(Random random, int from, int to) {
        return from < to ? from + random.nextInt(to - from + 1) : to;
    }

    private boolean portal(Member m, int chunkX, int chunkZ) {
        Random random = StructureRandoms.start(this.seed, chunkX, chunkZ);
        JsonArray setups = m.json.getAsJsonArray("setups");
        JsonObject setup = setups.get(0).getAsJsonObject();
        if (setups.size() > 1) {
            float total = 0.0F;
            for (JsonElement e : setups) {
                total += e.getAsJsonObject().get("weight").getAsFloat();
            }
            float pick = random.nextFloat();
            for (JsonElement e : setups) {
                pick -= e.getAsJsonObject().get("weight").getAsFloat() / total;
                if (pick < 0.0F) {
                    setup = e.getAsJsonObject();
                    break;
                }
            }
        }
        float chance = setup.get("air_pocket_probability").getAsFloat();
        boolean pocket = chance != 0.0F && (chance == 1.0F || random.nextFloat() < chance);
        JsonArray size = Vanilla.get().json("minecraft", "starts", "ruined_portal").getAsJsonArray()
                .get(random.nextFloat() < 0.05F ? 10 + random.nextInt(3) : random.nextInt(10)).getAsJsonArray();
        int rotation = random.nextInt(4);
        boolean flipped = random.nextFloat() >= 0.5F;
        int x0 = chunkX << 4;
        int z0 = chunkZ << 4;
        int px = size.get(0).getAsInt() / 2;
        int pz = size.get(2).getAsInt() / 2;
        int far = flipped ? 1 - size.get(0).getAsInt() : size.get(0).getAsInt() - 1;
        int[] a = turn(0, 0, rotation, px, pz);
        int[] b = turn(far, size.get(2).getAsInt() - 1, rotation, px, pz);
        int minX = x0 + Math.min(a[0], b[0]);
        int maxX = x0 + Math.max(a[0], b[0]);
        int minZ = z0 + Math.min(a[1], b[1]);
        int maxZ = z0 + Math.max(a[1], b[1]);
        int high = size.get(1).getAsInt();
        String where = setup.get("placement").getAsString();
        boolean floor = where.equals("on_ocean_floor");
        int top = this.top(minX + (maxX - minX + 1) / 2, minZ + (maxZ - minZ + 1) / 2, floor);
        int lowest = this.level.minY + 15;
        int y;
        switch (where) {
            case "in_nether":
                y = pocket ? between(random, 32, 100) : random.nextFloat() < 0.5F ? between(random, 27, 29) : between(random, 29, 100);
                break;
            case "in_mountain":
                y = between(random, 70, top - high);
                break;
            case "underground":
                y = between(random, lowest, top - high);
                break;
            case "partly_buried":
                y = top - high + between(random, 2, 8);
                break;
            default:
                y = top;
        }
        byte[][] corners = {this.level.whole(minX, minZ), this.level.whole(maxX, minZ), this.level.whole(minX, maxZ), this.level.whole(maxX, maxZ)};
        for (; y > lowest; y--) {
            int on = 0;
            for (byte[] c : corners) {
                int i = y - this.level.minY;
                if (i >= 0 && i < c.length && c[i] > (floor ? 1 : 0)) {
                    on++;
                }
            }
            if (on >= 3) {
                break;
            }
        }
        return this.in(m, x0, y, z0);
    }

    private static int[] turn(int x, int z, int rotation, int px, int pz) {
        switch (rotation) {
            case 1:
                return new int[]{px + pz - z, pz - px + x};
            case 2:
                return new int[]{px + px - x, pz + pz - z};
            case 3:
                return new int[]{px - pz + z, px + pz - x};
            default:
                return new int[]{x, z};
        }
    }

    @Override
    public String toString() {
        return Arrays.toString(this.groups.keySet().toArray());
    }
}
