package com.exiledradio.backportcore.worldgen.pack.material;

import com.exiledradio.backportcore.worldgen.pack.biome.ChunkBiomes;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Ctx;
import com.exiledradio.backportcore.worldgen.pack.density.Fn;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.density.Volume;
import com.exiledradio.backportcore.worldgen.pack.gen.Seeds;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Noise;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What surface rules look at: the block being decided and everything known about it. One for each thread; the rules are
 * made for it once ({@link Rules}) and it moves from chunk to chunk.
 */
public final class Surface {

    /** A density function inside a rule; a chunk's values are worked out at once when a rule wants them all. */
    final class Density {
        private final Sampler sampler;
        private final boolean flat;
        boolean whole;
        private float[] values;
        private long at = Long.MIN_VALUE;
        private float value;

        Density(Fn f) {
            this.sampler = Surface.this.seeds.sampler(f);
            this.flat = (f.axes() & Fn.Y) == 0;
        }

        private void begin() {
            this.at = Long.MIN_VALUE;
            if (this.whole) {
                Volume v = this.flat ? Surface.this.flat : Surface.this.volume;
                if (this.values == null || this.values.length < v.size) {
                    this.values = new float[v.size];
                }
                this.sampler.fill(Surface.this.ctx, this.values, v);
            }
        }

        float get() {
            Surface s = Surface.this;
            if (this.whole) {
                Volume v = this.flat ? s.flat : s.volume;
                int y = this.flat ? 0 : s.y - v.minY;
                if (y >= 0 && y < v.sizeY) {
                    return this.values[v.index(s.x - v.minX, y, s.z - v.minZ)];
                }
            }
            long now = this.flat ? s.column : s.block;
            if (now != this.at) {
                this.at = now;
                this.value = this.sampler.at(s.ctx, s.x, s.y, s.z);
            }
            return this.value;
        }
    }

    /** A noise inside a rule, heard once for a column or a block. */
    final class Heard {
        private final Noise noise;
        private final boolean deep;
        private long at = Long.MIN_VALUE;
        private double value;

        Heard(String id, boolean deep) {
            this.noise = Surface.this.seeds.plainNoise(id);
            this.deep = deep;
        }

        double get() {
            Surface s = Surface.this;
            long now = this.deep ? s.block : s.column;
            if (now != this.at) {
                this.at = now;
                this.value = (double) this.noise.get((double) s.x, this.deep ? (double) s.y : 0.0D, (double) s.z);
            }
            return this.value;
        }
    }

    final Seeds seeds;
    private final ChunkBiomes biomes;
    private final Sampler level;
    private final Map<Fn, Density> densities = new IdentityHashMap<Fn, Density>();
    private final List<Density> all = new ArrayList<Density>();
    private final Noise depthNoise;
    private final Noise secondaryNoise;
    private final Noise bandOffset;
    private final State[] bands;

    Ctx ctx;
    private Volume volume;
    private Volume flat;
    private float[] levels;
    private boolean levelsReady;
    /** The biomes this chunk's blocks can have. */
    final Set<PackBiome> here = Collections.newSetFromMap(new IdentityHashMap<PackBiome, Boolean>());
    int chunk;

    long column;
    long block;
    int x;
    int y;
    int z;
    int gradientX;
    int gradientZ;
    int depth;
    int above;
    int below;
    int fluid;
    private long secondaryAt = Long.MIN_VALUE;
    private double secondary;
    private long lowestAt = Long.MIN_VALUE;
    private int lowest;
    private PackBiome biome;

    public Surface(Seeds seeds, ChunkBiomes biomes, Fn chunkSurfaceLevel) {
        this.seeds = seeds;
        this.biomes = biomes;
        this.level = seeds.sampler(chunkSurfaceLevel);
        this.depthNoise = seeds.plainNoise("minecraft:surface");
        this.secondaryNoise = seeds.plainNoise("minecraft:surface_secondary");
        this.bandOffset = seeds.plainNoise("minecraft:clay_bands_offset");
        this.bands = bands(seeds.blocks().named("minecraft:clay_bands"));
    }

    Density density(Fn f, boolean whole) {
        Density d = this.densities.get(f);
        if (d == null) {
            d = new Density(f);
            this.densities.put(f, d);
            this.all.add(d);
        }
        d.whole |= whole;
        return d;
    }

    /** Moves to a chunk. {@code volume} reaches up to its highest block. */
    public void begin(Ctx ctx, Volume volume) {
        this.ctx = ctx;
        this.volume = volume;
        this.flat = new Volume(volume.sizeX, 1, volume.sizeZ, volume.minX, 0, volume.minZ);
        this.levelsReady = false;
        this.chunk++;
        this.here.clear();
        this.biomes.mark(volume.minX >> 4, volume.minZ >> 4, this.here);
        for (Density d : this.all) {
            d.begin();
        }
    }

    public void column(int x, int z, int gradientX, int gradientZ) {
        this.column++;
        this.block++;
        this.x = x;
        this.z = z;
        this.gradientX = gradientX;
        this.gradientZ = gradientZ;
        double v = (double) this.depthNoise.get((double) x, 0.0D, (double) z);
        this.depth = (int) (v * 2.75D + 3.0D + this.seeds.blocks().at(x, 0, z).nextDouble() * 0.25D);
    }

    public void block(int above, int below, int fluid, int y) {
        this.block++;
        this.biome = null;
        this.y = y;
        this.fluid = fluid;
        this.below = below;
        this.above = above;
    }

    double secondary() {
        if (this.secondaryAt != this.column) {
            this.secondaryAt = this.column;
            this.secondary = (double) this.secondaryNoise.get((double) this.x, 0.0D, (double) this.z);
        }
        return this.secondary;
    }

    PackBiome biome() {
        if (this.biome == null) {
            this.biome = this.biomes.at(this.x, this.y, this.z);
        }
        return this.biome;
    }

    /** The lowest block that still counts as surface. */
    public int lowest() {
        if (this.lowestAt != this.column) {
            this.lowestAt = this.column;
            if (!this.levelsReady) {
                if (this.levels == null || this.levels.length < this.flat.size) {
                    this.levels = new float[this.flat.size];
                }
                this.level.fill(this.ctx, this.levels, this.flat);
                this.levelsReady = true;
            }
            this.lowest = ModernMath.floor(this.levels[this.flat.index(this.x - this.flat.minX, 0, this.z - this.flat.minZ)]) + this.depth - 8;
        }
        return this.lowest;
    }

    State band() {
        int offset = Math.round(this.bandOffset.get((double) this.x, 0.0D, (double) this.z) * 4.0F);
        return this.bands[Math.floorMod(this.y + offset + this.bands.length, this.bands.length)];
    }

    private static State[] bands(Rng r) {
        State[] out = new State[192];
        Arrays.fill(out, State.of("terracotta"));
        State orange = State.of("orange_terracotta");
        for (int i = 0; i < out.length; i++) {
            i += r.nextInt(5) + 1;
            if (i < out.length) {
                out[i] = orange;
            }
        }
        stripes(r, out, 1, State.of("yellow_terracotta"));
        stripes(r, out, 2, State.of("brown_terracotta"));
        stripes(r, out, 1, State.of("red_terracotta"));
        State white = State.of("white_terracotta");
        State gray = State.of("light_gray_terracotta");
        int count = r.between(9, 15);
        int at = 0;
        for (int i = 0; i < count && at < out.length; i++) {
            out[at] = white;
            if (at - 1 > 0 && r.nextBoolean()) {
                out[at - 1] = gray;
            }
            if (at + 1 < out.length && r.nextBoolean()) {
                out[at + 1] = gray;
            }
            at += r.nextInt(16) + 4;
        }
        return out;
    }

    private static void stripes(Rng r, State[] out, int width, State state) {
        int count = r.between(6, 15);
        for (int i = 0; i < count; i++) {
            int wide = width + r.nextInt(3);
            int from = r.nextInt(out.length);
            for (int j = 0; from + j < out.length && j < wide; j++) {
                out[from + j] = state;
            }
        }
    }
}
