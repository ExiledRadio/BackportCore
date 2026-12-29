package com.exiledradio.backportcore.worldgen.pack.biome;

import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Biomes block by block: the steps of four blocks with their borders shaken, as today's {@code BiomeManager} does it.
 * Keeps the chunks asked for last. Not for two threads at once.
 */
public final class ChunkBiomes {
    private static final int KEPT = 1024;

    private final Source source;
    private final Climate climate;
    private final Source.Scratch scratch = new Source.Scratch();
    private final long zoom;
    private final int minQuartY;
    private final int quarts;
    private final Map<Long, PackBiome[]> chunks = new LinkedHashMap<Long, PackBiome[]>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, PackBiome[]> eldest) {
            return this.size() > KEPT;
        }
    };
    private long lastKey = Long.MIN_VALUE;
    private PackBiome[] last;
    /** The chunk asked for last at each place of eight by eight: asking goes from one to the next and back. */
    private final long[] nearKeys = new long[64];
    private final PackBiome[][] near = new PackBiome[64][];
    private final Shared shared;

    /** Chunks one thread worked out, for the others of the same world. An array is never changed once it is in here. */
    public static final class Shared {
        private static final class Entry {
            final long key;
            final PackBiome[] biomes;

            Entry(long key, PackBiome[] biomes) {
                this.key = key;
                this.biomes = biomes;
            }
        }

        private final AtomicReferenceArray<Entry> entries = new AtomicReferenceArray<Entry>(64 * 64);

        private static int slot(int cx, int cz) {
            return (cx & 63) << 6 | cz & 63;
        }

        PackBiome[] get(long key, int cx, int cz) {
            Entry e = this.entries.get(slot(cx, cz));
            return e != null && e.key == key ? e.biomes : null;
        }

        void put(long key, int cx, int cz, PackBiome[] biomes) {
            this.entries.set(slot(cx, cz), new Entry(key, biomes));
        }

        /** About what the chunks take in memory. */
        public long bytes() {
            long n = 0;
            for (int i = 0; i < this.entries.length(); i++) {
                Entry e = this.entries.get(i);
                n += e == null ? 0 : 60L + 4L * e.biomes.length;
            }
            return n;
        }

        public void clear() {
            for (int i = 0; i < this.entries.length(); i++) {
                this.entries.lazySet(i, null);
            }
        }
    }

    public ChunkBiomes(Source source, Climate climate, long seed, int minY, int height) {
        this(source, climate, seed, minY, height, new Shared());
    }

    public ChunkBiomes(Source source, Climate climate, long seed, int minY, int height, Shared shared) {
        this.shared = shared;
        this.source = source;
        this.climate = climate;
        this.zoom = zoomSeed(seed);
        this.minQuartY = minY >> 2;
        this.quarts = height >> 2;
    }

    public static long zoomSeed(long seed) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(seed).array());
            return ByteBuffer.wrap(hash).order(ByteOrder.LITTLE_ENDIAN).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private PackBiome[] chunk(int cx, int cz) {
        // Mixed: a Long's own hash is its halves' xor, the same for most chunks near each other.
        long key = ((long) cx << 32 | (long) cz & 4294967295L) * 0x9E3779B97F4A7C15L;
        if (key == this.lastKey && this.last != null) {
            return this.last;
        }
        int slot = (cx & 7) << 3 | cz & 7;
        PackBiome[] out = this.nearKeys[slot] == key ? this.near[slot] : null;
        if (out == null) {
            out = this.chunks.get(key);
            if (out == null) {
                out = this.shared.get(key, cx, cz);
                if (out == null) {
                    out = this.source.chunk(this.climate, this.scratch, cx, cz, this.minQuartY, this.quarts);
                    this.scratch.ctx.clear();
                    this.shared.put(key, cx, cz, out);
                }
                this.chunks.put(key, out);
            }
            this.nearKeys[slot] = key;
            this.near[slot] = out;
        }
        this.lastKey = key;
        this.last = out;
        return out;
    }

    /** The biome of a step of four blocks; above and below the world, the nearest one's. */
    public PackBiome coarse(int x, int y, int z) {
        PackBiome[] chunk = this.chunk(x >> 2, z >> 2);
        return chunk[((x & 3) * 4 + (z & 3)) * this.quarts + PackBiome.clampQuart(y, this.minQuartY, this.quarts)];
    }

    /** The biome of a step of four blocks straight from the source. */
    public PackBiome spot(int x, int y, int z) {
        return this.source.at(this.climate, this.scratch, x, PackBiome.clampQuart(y, this.minQuartY, this.quarts) + this.minQuartY, z);
    }

    /** The biome a carver starting in a chunk goes by: at y 0, whatever the world's heights. */
    public PackBiome carver(int chunkX, int chunkZ) {
        return this.source.at(this.climate, this.scratch, chunkX << 2, 0, chunkZ << 2);
    }

    /** Marks the biomes a chunk's blocks can have. */
    public void mark(int chunkX, int chunkZ, Collection<PackBiome> seen) {
        for (int x = -1; x <= 4; x++) {
            for (int z = -1; z <= 4; z++) {
                PackBiome[] chunk = this.chunk((chunkX << 2) + x >> 2, (chunkZ << 2) + z >> 2);
                int from = ((x & 3) * 4 + (z & 3)) * this.quarts;
                for (int y = 0; y < this.quarts; y++) {
                    if (y == 0 || chunk[from + y] != chunk[from + y - 1]) {
                        seen.add(chunk[from + y]);
                    }
                }
            }
        }
    }

    /** What {@link #at} says of a column's blocks, from {@code y} up. */
    public void column(int x, int z, int y, PackBiome[] out) {
        int px = x - 2 >> 2;
        int pz = z - 2 >> 2;
        PackBiome[][] chunks = new PackBiome[4][];
        int[] from = new int[4];
        for (int i = 0; i < 4; i++) {
            int qx = px + (i >> 1);
            int qz = pz + (i & 1);
            chunks[i] = this.chunk(qx >> 2, qz >> 2);
            from[i] = ((qx & 3) * 4 + (qz & 3)) * this.quarts;
        }
        int known = Integer.MIN_VALUE;
        PackBiome same = null;
        for (int i = 0; i < out.length; i++) {
            int at = ModernMath.clamp(y + i, this.minQuartY << 2, (this.minQuartY + this.quarts << 2) - 1);
            int py = at - 2 >> 2;
            if (py != known) {
                known = py;
                int a = PackBiome.clampQuart(py, this.minQuartY, this.quarts);
                int b = PackBiome.clampQuart(py + 1, this.minQuartY, this.quarts);
                same = chunks[0][from[0] + a];
                for (int c = 0; c < 4 && same != null; c++) {
                    if (chunks[c][from[c] + a] != same || chunks[c][from[c] + b] != same) {
                        same = null;
                    }
                }
            }
            out[i] = same != null ? same : this.at(x, at, z);
        }
    }

    public PackBiome at(int x, int y, int z) {
        y = ModernMath.clamp(y, this.minQuartY << 2, (this.minQuartY + this.quarts << 2) - 1);
        int ax = x - 2;
        int ay = y - 2;
        int az = z - 2;
        int px = ax >> 2;
        int py = ay >> 2;
        int pz = az >> 2;
        PackBiome first = this.coarse(px, py, pz);
        if (first == this.coarse(px, py, pz + 1) && first == this.coarse(px, py + 1, pz) && first == this.coarse(px, py + 1, pz + 1)
                && first == this.coarse(px + 1, py, pz) && first == this.coarse(px + 1, py, pz + 1) && first == this.coarse(px + 1, py + 1, pz)
                && first == this.coarse(px + 1, py + 1, pz + 1)) {
            return first;
        }
        double fx = (double) (ax & 3) / 4.0D;
        double fy = (double) (ay & 3) / 4.0D;
        double fz = (double) (az & 3) / 4.0D;
        int best = 0;
        double least = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            int dx = i >> 2;
            int dy = i >> 1 & 1;
            int dz = i & 1;
            double d = this.distance(px + dx, py + dy, pz + dz, fx - (double) dx, fy - (double) dy, fz - (double) dz);
            if (least > d) {
                best = i;
                least = d;
            }
        }
        return this.coarse(px + (best >> 2), py + (best >> 1 & 1), pz + (best & 1));
    }

    private static long next(long seed, long add) {
        return seed * (seed * 6364136223846793005L + 1442695040888963407L) + add;
    }

    private static double shake(long seed) {
        return ((double) Math.floorMod(seed >> 24, 1024L) / 1024.0D - 0.5D) * 0.9D;
    }

    private double distance(int x, int y, int z, double dx, double dy, double dz) {
        long s = next(this.zoom, (long) x);
        s = next(s, (long) y);
        s = next(s, (long) z);
        s = next(s, (long) x);
        s = next(s, (long) y);
        s = next(s, (long) z);
        double a = dx + shake(s);
        s = next(s, this.zoom);
        double b = dy + shake(s);
        s = next(s, this.zoom);
        double c = dz + shake(s);
        return a * a + b * b + c * c;
    }
}
