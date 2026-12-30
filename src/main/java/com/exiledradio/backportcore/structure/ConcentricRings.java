package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.worldgen.FlatWorlds;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import com.google.gson.JsonObject;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;

/**
 * Today's {@code concentric_rings} structure placement (strongholds): {@code count} start chunks on rings around the
 * world's middle, worked out once per world as 26.3's {@code ChunkGeneratorStructureState.generateRingPositions}
 * does, draw for draw (the world seed's random, the angle, each ring's distance and size, a forked random for each
 * position's biome search over {@code preferred_biomes}, 112 blocks around the ring point at quart resolution, at
 * y 0). The biomes are the world's own sampler's where a backport has one (Caves &amp; Cliffs' 1.18 terrain), else
 * 1.12.2's 1:4 layer.
 *
 * <p>The positions are saved in the dimension's {@code data/backportcore_rings.dat}, so a world keeps them when its
 * biomes later change (a mod added).
 *
 * @since 1.9.0
 */
public final class ConcentricRings {

    public final int distance;
    public final int spread;
    public final int count;
    /** Today's biome ids a ring point moves to, resolved from the tag. */
    public final Set<String> preferredBiomes;
    private final String key;

    private static final Map<World, Map<String, Positions>> BY_WORLD = new WeakHashMap<World, Map<String, Positions>>();

    public ConcentricRings(int distance, int spread, int count, Set<String> preferredBiomes) {
        if (distance < 0 || distance > 1023 || spread < 0 || spread > 1023 || count < 1 || count > 4095) {
            throw new IllegalArgumentException("distance, spread or count is outside 26.3's range");
        }
        this.distance = distance;
        this.spread = spread;
        this.count = count;
        this.preferredBiomes = Collections.unmodifiableSet(new TreeSet<String>(preferredBiomes));
        this.key = distance + "," + spread + "," + count + "," + this.preferredBiomes.hashCode();
    }

    /** Not rings: today's {@code dimension_origin} placement, one start in the chunk the world's middle is in. */
    public static final ConcentricRings ORIGIN = new ConcentricRings(0, 0, 1, Collections.<String>emptySet());

    /** Where a data pack's world has its middle, as today's: what its noise settings' spawn target finds; else the spawn. */
    public static ChunkPos origin(World world) {
        ChunkPos own = PackWorlds.origin(world);
        return own != null ? own : world.provider.getDimension() == 0 && world.getWorldInfo().isInitialized() ? new ChunkPos(world.getSpawnPoint())
                : new ChunkPos(0, 0);
    }

    static ConcentricRings read(JsonObject p) {
        return new ConcentricRings(p.get("distance").getAsInt(), p.get("spread").getAsInt(), p.get("count").getAsInt(),
                p.has("preferred_biomes") ? DataTags.biomes(p.get("preferred_biomes")) : Collections.<String>emptySet());
    }

    /** A world's start chunks, in ring order. */
    public static final class Positions {
        public final List<ChunkPos> chunks;
        private final Set<Long> keys = new HashSet<Long>();

        Positions(List<ChunkPos> chunks) {
            this.chunks = Collections.unmodifiableList(chunks);
            for (ChunkPos c : chunks) {
                this.keys.add(ChunkPos.asLong(c.x, c.z));
            }
        }

        public boolean contains(int chunkX, int chunkZ) {
            return this.keys.contains(ChunkPos.asLong(chunkX, chunkZ));
        }
    }

    /** @return the world's start chunks: saved, else worked out now (once per world) */
    public Positions positions(World world) {
        synchronized (BY_WORLD) {
            Map<String, Positions> known = BY_WORLD.get(world);
            Positions p = known == null ? null : known.get(this.key);
            if (p != null) {
                return p;
            }
        }
        List<ChunkPos> told = this == ORIGIN ? Collections.singletonList(origin(world))
                : PackWorlds.rings(world, this);
        if (told == null && FlatWorlds.modern(world)) {
            told = generate(0L, null, BiomeLocate.id(world.getBiomeProvider().getBiome(BlockPos.ORIGIN)));
        }
        if (told != null) {
            Positions own = new Positions(told);
            synchronized (BY_WORLD) {
                Map<String, Positions> known = BY_WORLD.get(world);
                if (known == null) {
                    known = new HashMap<String, Positions>();
                    BY_WORLD.put(world, known);
                }
                known.put(this.key, own);
            }
            return own;
        }
        Saved saved = world instanceof WorldServer ? Saved.of(world) : null;
        String savedKey = this.key + "@" + world.getSeed();
        List<ChunkPos> chunks = saved == null ? null : saved.get(savedKey);
        if (chunks == null) {
            long start = System.nanoTime();
            chunks = generate(world.getSeed(), sampler(world));
            BackportCore.LOGGER.info("Concentric rings ({} positions, distance {}, spread {}) worked out in {} ms.", this.count,
                    this.distance, this.spread, (System.nanoTime() - start) / 1000000L);
            if (saved != null) {
                saved.put(savedKey, chunks);
            }
        }
        Positions p = new Positions(chunks);
        synchronized (BY_WORLD) {
            Map<String, Positions> known = BY_WORLD.get(world);
            if (known == null) {
                known = new HashMap<String, Positions>();
                BY_WORLD.put(world, known);
            }
            Positions was = known.get(this.key);
            if (was != null) {
                return was;
            }
            known.put(this.key, p);
        }
        return p;
    }

    /** What the biome search reads: today's biome id at a quart (4-block cell), y 0. */
    @FunctionalInterface
    public interface QuartBiomes {
        /** @return the ids of a square of quarts, row by row (z outer), {@code size} wide, from its lowest corner */
        String[] area(int quartX, int quartZ, int size);
    }

    static QuartBiomes sampler(World world) {
        BiomeLocate.Sampler own = world instanceof WorldServer ? BiomeLocate.sampler((WorldServer) world) : null;
        if (own != null) {
            return (qx, qz, size) -> {
                String[] out = new String[size * size];
                for (int dz = 0; dz < size; dz++) {
                    for (int dx = 0; dx < size; dx++) {
                        out[dz * size + dx] = own.biome((qx + dx) << 2, 0, (qz + dz) << 2);
                    }
                }
                return out;
            };
        }
        Map<Biome, String> ids = new IdentityHashMap<Biome, String>();
        return (qx, qz, size) -> {
            Biome[] biomes = world.getBiomeProvider().getBiomesForGeneration(null, qx, qz, size, size);
            String[] out = new String[size * size];
            for (int i = 0; i < out.length; i++) {
                Biome b = biomes[i];
                if (b != null) {
                    String id = ids.get(b);
                    if (id == null) {
                        id = BiomeLocate.id(b);
                        ids.put(b, id);
                    }
                    out[i] = id;
                }
            }
            return out;
        };
    }

    /** 26.3's {@code generateRingPositions}, with the biome search done on the caller's thread in order. */
    public List<ChunkPos> generate(long seed, QuartBiomes biomes) {
        return generate(seed, biomes, null);
    }

    /**
     * @param fixed the one biome of a world that has no other ({@code FixedBiomeSource}; today's superflat, whose rings
     *              always use seed 0: {@code ChunkGeneratorStructureState.createForFlat}), or null to ask {@code biomes}
     */
    public List<ChunkPos> generate(long seed, @Nullable QuartBiomes biomes, @Nullable String fixed) {
        List<ChunkPos> out = new ArrayList<ChunkPos>(this.count);
        Random random = new Random(seed);
        double angle = random.nextDouble() * Math.PI * 2.0;
        int positionInCircle = 0;
        int circle = 0;
        int spread = this.spread;
        for (int i = 0; i < this.count; i++) {
            double dist = 4 * this.distance + this.distance * circle * 6 + (random.nextDouble() - 0.5) * (this.distance * 2.5);
            int initialX = (int) Math.round(Math.cos(angle) * dist);
            int initialZ = (int) Math.round(Math.sin(angle) * dist);
            Random search = new Random(random.nextLong());
            ChunkPos found;
            if (fixed == null) {
                found = findBiomeHorizontal((initialX << 4) + 8, (initialZ << 4) + 8, search, biomes);
            } else if (this.preferredBiomes.contains(fixed)) {
                // FixedBiomeSource.findBiomeHorizontal: any block of the square.
                int x = (initialX << 4) + 8 - 112 + search.nextInt(2 * 112 + 1);
                found = new ChunkPos(x >> 4, (initialZ << 4) + 8 - 112 + search.nextInt(2 * 112 + 1) >> 4);
            } else {
                found = null;
            }
            out.add(found != null ? found : new ChunkPos(initialX, initialZ));
            angle += Math.PI * 2 / spread;
            if (++positionInCircle == spread) {
                positionInCircle = 0;
                spread += 2 * spread / (++circle + 1);
                spread = Math.min(spread, this.count - i);
                angle += random.nextDouble() * Math.PI * 2.0;
            }
        }
        return out;
    }

    /**
     * 26.3's {@code BiomeSource.findBiomeHorizontal(x, 0, z, 112, preferred, random, sampler)}: with {@code findClosest}
     * false it reads the whole square of quart radius 28, z outer, and keeps a random one of the matches (each match
     * replaces the kept one with chance 1 in the matches so far).
     */
    @Nullable
    private ChunkPos findBiomeHorizontal(int x, int z, Random random, QuartBiomes biomes) {
        if (this.preferredBiomes.isEmpty()) {
            return null;
        }
        int quartX = x >> 2;
        int quartZ = z >> 2;
        int r = 112 >> 2;
        int size = 2 * r + 1;
        String[] area = biomes.area(quartX - r, quartZ - r, size);
        BlockPos result = null;
        int found = 0;
        for (int dz = -r; dz <= r; dz++) {
            for (int dx = -r; dx <= r; dx++) {
                String id = area[(dz + r) * size + (dx + r)];
                if (id == null || !this.preferredBiomes.contains(id)) {
                    continue;
                }
                if (result == null || random.nextInt(found + 1) == 0) {
                    result = new BlockPos((quartX + dx) << 2, 0, (quartZ + dz) << 2);
                }
                found++;
            }
        }
        return result == null ? null : new ChunkPos(result.getX() >> 4, result.getZ() >> 4);
    }

    /** The positions worked out for a dimension, by placement and seed. */
    public static final class Saved extends WorldSavedData {
        public static final String NAME = "backportcore_rings";
        private final Map<String, int[]> rings = new HashMap<String, int[]>();

        public Saved(String name) {
            super(name);
        }

        static Saved of(World world) {
            MapStorage storage = world.getPerWorldStorage();
            Saved data = (Saved) storage.getOrLoadData(Saved.class, NAME);
            if (data == null) {
                data = new Saved(NAME);
                storage.setData(NAME, data);
            }
            return data;
        }

        @Nullable
        synchronized List<ChunkPos> get(String key) {
            int[] a = this.rings.get(key);
            if (a == null || a.length % 2 != 0) {
                return null;
            }
            List<ChunkPos> out = new ArrayList<ChunkPos>(a.length / 2);
            for (int i = 0; i < a.length; i += 2) {
                out.add(new ChunkPos(a[i], a[i + 1]));
            }
            return out;
        }

        synchronized void put(String key, List<ChunkPos> chunks) {
            int[] a = new int[chunks.size() * 2];
            for (int i = 0; i < chunks.size(); i++) {
                a[2 * i] = chunks.get(i).x;
                a[2 * i + 1] = chunks.get(i).z;
            }
            this.rings.put(key, a);
            markDirty();
        }

        @Override
        public synchronized void readFromNBT(NBTTagCompound nbt) {
            this.rings.clear();
            for (String k : nbt.getKeySet()) {
                this.rings.put(k, nbt.getIntArray(k));
            }
        }

        @Override
        public synchronized NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            for (Map.Entry<String, int[]> e : this.rings.entrySet()) {
                nbt.setIntArray(e.getKey(), e.getValue());
            }
            return nbt;
        }
    }
}
