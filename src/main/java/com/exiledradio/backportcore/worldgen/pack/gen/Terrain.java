package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.worldgen.pack.biome.BiomeSet;
import com.exiledradio.backportcore.worldgen.pack.biome.ChunkBiomes;
import com.exiledradio.backportcore.worldgen.pack.biome.Climate;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.biome.Source;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Ctx;
import com.exiledradio.backportcore.worldgen.pack.density.Fn;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.density.Volume;
import com.exiledradio.backportcore.worldgen.pack.material.Rules;
import com.exiledradio.backportcore.worldgen.pack.material.Surface;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Noise;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The terrain of a dimension with {@code minecraft:noise} as its generator: stone, caves, fluids and the ground on top,
 * before features. One for each thread.
 */
public final class Terrain {
    private static final int BIOMES_KEPT = 4096;

    public final Settings settings;
    public final Seeds seeds;
    /** The dimension's own heights, which can be less or more than the noise settings'. */
    public final Numbers.Heights level;
    public final ChunkBiomes biomes;
    private final Ctx ctx = new Ctx();
    private final Sampler density;
    private final Aquifer aquifer;
    private final Surface surface;
    private Sampler about;
    private final Rules.Rule rule;
    private final Carvers carvers;
    private final Set<String> uncarvable;
    private final int minY;
    private final int height;
    private final Noise[] old = new Noise[6];
    private final int[] tops = new int[256];
    private final State[] column;
    private final boolean[] flows;
    private final float[] values;
    private final Map<Long, PackBiome> carverBiomes = new LinkedHashMap<Long, PackBiome>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, PackBiome> eldest) {
            return this.size() > BIOMES_KEPT;
        }
    };

    public Terrain(Settings settings, PackData data, BiomeSet set, Source source, long seed, int levelMinY, int levelHeight,
            ChunkBiomes.Shared shared) {
        this.settings = settings;
        this.level = new Numbers.Heights(levelMinY, levelHeight, settings.seaLevel);
        this.minY = Math.max(settings.minY, levelMinY);
        this.height = Math.min(settings.minY + settings.height, levelMinY + levelHeight) - this.minY;
        this.seeds = new Seeds(settings.fns, seed, settings.legacy, settings.old,
                new Numbers.Heights(this.minY, Math.min(settings.height, levelHeight), settings.seaLevel));
        this.biomes = new ChunkBiomes(source, new Climate(this.seeds, settings.climate), seed, levelMinY, levelHeight, shared);
        this.density = this.seeds.sampler(settings.density);
        this.aquifer = new Aquifer(this.seeds, settings);
        this.surface = new Surface(this.seeds, this.biomes, settings.surfaceLevel);
        this.rule = new Rules(this.surface, data, settings.fns, set).rule(settings.rule);
        this.carvers = new Carvers(data);
        this.uncarvable = new Tags(data, "block").get("minecraft:uncarvable");
        String[] names = {"badlands_surface", "badlands_pillar", "badlands_pillar_roof", "iceberg_surface", "iceberg_pillar", "iceberg_pillar_roof"};
        for (int i = 0; i < 6; i++) {
            this.old[i] = this.seeds.plainNoise("minecraft:" + names[i]);
        }
        this.column = new State[Math.max(this.height, 0)];
        this.flows = new boolean[Math.max(this.height, 0)];
        this.values = new float[256 * Math.max(this.height, 0)];
    }

    PackBiome carverBiome(int chunkX, int chunkZ) {
        Long key = (long) chunkX << 32 | (long) chunkZ & 4294967295L;
        PackBiome b = this.carverBiomes.get(key);
        if (b == null) {
            b = this.biomes.carver(chunkX, chunkZ);
            this.carverBiomes.put(key, b);
        }
        return b;
    }

    /** @param beard what structures add to the ground here, or null */
    public Blocks chunk(int chunkX, int chunkZ, Sampler beard) {
        Blocks out = new Blocks(chunkX, chunkZ, this.level.minY, this.level.height);
        if (this.height <= 0) {
            return out;
        }
        this.ctx.beard = beard;
        try {
            this.fill(out, chunkX, chunkZ);
        } finally {
            this.ctx.clear();
            this.ctx.beard = null;
        }
        return out;
    }

    /** About how high the ground is, as surface rules and structures read it. */
    public int surface(int x, int z) {
        try {
            return (int) Math.floor((double) this.level(x, z));
        } finally {
            this.ctx.clear();
        }
    }

    /** The chunk of the spot nearest the middle that is most like what the settings want around the world's spawn. */
    public int[] origin() {
        if (this.settings.spawn.isEmpty()) {
            return new int[2];
        }
        List<Sampler[]> samplers = new ArrayList<Sampler[]>();
        List<float[][]> ranges = new ArrayList<float[][]>();
        for (Map<Fn, float[]> point : this.settings.spawn) {
            Sampler[] s = new Sampler[point.size()];
            int i = 0;
            for (Fn fn : point.keySet()) {
                s[i++] = this.seeds.sampler(fn);
            }
            samplers.add(s);
            ranges.add(point.values().toArray(new float[0][]));
        }
        try {
            long[] best = {0L, 0L, this.unlike(samplers, ranges, 0, 0)};
            this.around(samplers, ranges, best, 2048.0F, 512.0F);
            this.around(samplers, ranges, best, 512.0F, 32.0F);
            return new int[] {(int) best[0] >> 4, (int) best[1] >> 4};
        } finally {
            this.ctx.clear();
        }
    }

    /** Looks at spots on ever wider circles around the best one so far. */
    private void around(List<Sampler[]> samplers, List<float[][]> ranges, long[] best, float most, float step) {
        int middleX = (int) best[0];
        int middleZ = (int) best[1];
        float angle = 0.0F;
        float radius = step;
        while (radius <= most) {
            int x = middleX + (int) (Math.sin((double) angle) * (double) radius);
            int z = middleZ + (int) (Math.cos((double) angle) * (double) radius);
            long unlike = this.unlike(samplers, ranges, x, z);
            if (unlike < best[2]) {
                best[0] = x;
                best[1] = z;
                best[2] = unlike;
            }
            angle += step / radius;
            if ((double) angle > Math.PI * 2.0D) {
                angle = 0.0F;
                radius += step;
            }
        }
    }

    private long unlike(List<Sampler[]> samplers, List<float[][]> ranges, int x, int z) {
        long least = Long.MAX_VALUE;
        for (int i = 0; i < samplers.size(); i++) {
            long sum = 0L;
            for (int k = 0; k < samplers.get(i).length; k++) {
                long value = (long) (samplers.get(i)[k].at(this.ctx, x & -4, 0, z & -4) * 10000.0F);
                long above = value - (long) (ranges.get(i)[k][1] * 10000.0F);
                long away = above > 0L ? above : Math.max((long) (ranges.get(i)[k][0] * 10000.0F) - value, 0L);
                sum += away * away;
            }
            least = Math.min(least, sum);
        }
        return least * 2048L * 2048L + (long) x * x + (long) z * z;
    }

    private float level(int x, int z) {
        if (this.about == null) {
            this.about = this.seeds.sampler(this.settings.surfaceLevel);
        }
        return this.about.at(this.ctx, x, 0, z);
    }

    /**
     * A column before surface rules, carvers and features.
     *
     * @return one above its highest block, and one above its highest block that is not a fluid
     */
    public int[] bare(int x, int z) {
        int[] out = {this.level.minY, this.level.minY};
        if (this.height <= 0) {
            return out;
        }
        Volume v = new Volume(1, this.height, 1, x, this.minY, z);
        try {
            this.aquifer.begin(this.ctx, v);
            this.density.fill(this.ctx, this.values, v);
            for (int y = this.height - 1; y >= 0; y--) {
                State s = this.aquifer.get(x, this.minY + y, z, (double) this.values[y]);
                if (s == State.AIR) {
                    continue;
                }
                if (out[0] == this.level.minY) {
                    out[0] = this.minY + y + 1;
                }
                if (s == null) {
                    out[1] = this.minY + y + 1;
                    break;
                }
            }
        } finally {
            this.ctx.clear();
        }
        return out;
    }

    /**
     * The same column, block by block.
     *
     * @return from the world's lowest block up: 0 air, 1 a fluid, 2 the ground
     */
    public byte[] whole(int x, int z) {
        byte[] out = new byte[this.level.height];
        if (this.height <= 0) {
            return out;
        }
        Volume v = new Volume(1, this.height, 1, x, this.minY, z);
        try {
            this.aquifer.begin(this.ctx, v);
            this.density.fill(this.ctx, this.values, v);
            for (int y = this.height - 1; y >= 0; y--) {
                State s = this.aquifer.get(x, this.minY + y, z, (double) this.values[y]);
                out[this.minY + y - this.level.minY] = (byte) (s == null ? 2 : s == State.AIR ? 0 : 1);
            }
        } finally {
            this.ctx.clear();
        }
        return out;
    }

    private void fill(Blocks out, int chunkX, int chunkZ) {
        int ox = chunkX << 4;
        int oz = chunkZ << 4;
        Volume v = new Volume(16, this.height, 16, ox, this.minY, oz);
        this.aquifer.begin(this.ctx, v);
        this.density.fill(this.ctx, this.values, v);
        int highest = -1;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int y = this.height - 1;
                int i = v.index(x, y, z);
                while (y >= 0 && this.aquifer.get(ox + x, this.minY + y, oz + z, (double) this.values[i]) == State.AIR) {
                    y--;
                    i--;
                }
                this.tops[x << 4 | z] = y;
                highest = Math.max(highest, y);
            }
        }
        Carvers.Mask mask = this.carvers.mask(this, chunkX, chunkZ);
        this.surface.begin(this.ctx, new Volume(16, Math.max(highest + 1, 1), 16, ox, this.minY, oz));
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                this.column(out, v, mask, x, z);
            }
        }
    }

    private void column(Blocks out, Volume v, Carvers.Mask mask, int x, int z) {
        int bx = v.minX + x;
        int bz = v.minZ + z;
        int top = this.tops[x << 4 | z];
        State[] c = this.column;
        Arrays.fill(c, State.AIR);
        int from = v.index(x, 0, z);
        for (int y = 0; y <= top; y++) {
            c[y] = this.aquifer.get(bx, this.minY + y, bz, (double) this.values[from + y]);
            this.flows[y] = this.aquifer.flows;
        }
        int gx = this.tops[Math.min(x + 1, 15) << 4 | z] - this.tops[Math.max(x - 1, 0) << 4 | z];
        int gz = this.tops[x << 4 | Math.min(z + 1, 15)] - this.tops[x << 4 | Math.max(z - 1, 0)];
        int ground = this.minY + top + 1;
        String biome = this.biomes.at(bx, ground, bz).id;
        if (biome.equals("minecraft:eroded_badlands")) {
            top = this.pillar(c, top, bx, bz);
        }
        this.ground(out, c, top, mask, bx, bz, gx, gz);
        if (biome.equals("minecraft:frozen_ocean") || biome.equals("minecraft:deep_frozen_ocean")) {
            this.iceberg(out, mask, bx, bz, ground);
        }
    }

    private void ground(Blocks out, State[] c, int top, Carvers.Mask mask, int x, int z, int gx, int gz) {
        Surface s = this.surface;
        s.column(x, z, gx, gz);
        int above = 0;
        int fluid = Integer.MIN_VALUE;
        int ceiling = Integer.MAX_VALUE;
        boolean opened = false;
        int lx = x & 15;
        int lz = z & 15;
        for (int i = top; i >= 0; i--) {
            int y = this.minY + i;
            boolean carved = mask != null && mask.carved(lx, y, lz);
            State state = c[i];
            if (state == State.AIR) {
                above = 0;
                fluid = Integer.MIN_VALUE;
                opened &= carved;
                continue;
            }
            if (state != null) {
                if (fluid == Integer.MIN_VALUE) {
                    fluid = y + 1;
                }
                out.set(lx, y, lz, state);
                if (this.flows[i]) {
                    out.flow(lx, y, lz);
                }
                opened &= carved;
                continue;
            }
            if (i <= ceiling) {
                ceiling = Aquifer.NOWHERE;
                for (int j = i - 1; j >= 0; j--) {
                    if (c[j] != null) {
                        ceiling = j + 1;
                        break;
                    }
                }
            }
            above++;
            int below = i - ceiling + 1;
            s.block(above, below, fluid, y);
            State block = this.rule.get();
            if (carved && (block == null || !this.uncarvable.contains(block.block))) {
                State in = this.aquifer.get(x, y, z, 0.0D);
                if (in != null) {
                    opened |= above == 1;
                    if (in != State.AIR) {
                        out.set(lx, y, lz, in);
                        if (this.aquifer.flows) {
                            out.flow(lx, y, lz);
                        }
                    }
                    continue;
                }
            }
            if (opened) {
                if (block != null && block.is("minecraft:dirt")) {
                    s.block(1, below, fluid, y);
                    block = this.rule.get();
                }
                opened = false;
            }
            if (block != null) {
                out.set(lx, y, lz, block);
                if (!block.dry()) {
                    out.flow(lx, y, lz);
                }
            }
        }
    }

    /** The eroded badlands' spires. */
    private int pillar(State[] c, int top, int x, int z) {
        double size = Math.min(Math.abs((double) this.old[0].get((double) x, 0.0D, (double) z) * 8.25D),
                (double) (this.old[1].get((double) x * 0.2D, 0.0D, (double) z * 0.2D) * 15.0F));
        if (size <= 0.0D) {
            return top;
        }
        double roof = Math.abs((double) this.old[2].get((double) x * 0.75D, 0.0D, (double) z * 0.75D) * 1.5D);
        int start = Math.min(ModernMath.floor(64.0D + Math.min(size * size * 2.5D, Math.ceil(roof * 50.0D) + 24.0D)), this.minY + this.height - 1) - this.minY;
        if (top + 1 > start) {
            return top;
        }
        for (int i = start; i >= 0 && c[i] != null; i--) {
            if (c[i].water) {
                return top;
            }
        }
        for (int i = start; i >= 0 && c[i] == State.AIR; i--) {
            c[i] = null;
            top = Math.max(top, i);
        }
        return top;
    }

    private void iceberg(Blocks out, Carvers.Mask mask, int x, int z, int height) {
        int sea = this.settings.seaLevel;
        double size = Math.min(Math.abs((double) this.old[3].get((double) x, 0.0D, (double) z) * 8.25D),
                (double) (this.old[4].get((double) x * 1.28D, 0.0D, (double) z * 1.28D) * 15.0F));
        if (size <= 1.8D) {
            return;
        }
        double roof = Math.abs((double) this.old[5].get((double) x * 1.17D, 0.0D, (double) z * 1.17D) * 1.5D);
        double top = Math.min(size * size * 1.2D, Math.ceil(roof * 40.0D) + 14.0D);
        if (this.biomes.at(x, height, z).temperatureAt(x, sea, z, sea) > 0.1F) {
            top -= 2.0D;
        }
        if (top <= 2.0D) {
            return;
        }
        double bottom = (double) sea - top - 7.0D;
        top += (double) sea;
        Rng r = this.seeds.blocks().at(x, 0, z);
        int snowMost = 2 + r.nextInt(4);
        int snowFrom = sea + 18 + r.nextInt(10);
        int snow = 0;
        State ice = State.of("packed_ice");
        State cover = State.of("snow_block");
        for (int y = Math.max(height, (int) top + 1); y >= this.surface.lowest(); y--) {
            State was = out.get(x, y, z);
            if (was.air && y < (int) top && r.nextDouble() > 0.01D || was.water && y > (int) bottom && y < sea && r.nextDouble() > 0.15D) {
                boolean white = snow <= snowMost && y > snowFrom;
                if (white) {
                    snow++;
                }
                if (mask == null || !mask.carved(x & 15, y, z & 15)) {
                    out.set(x, y, z, white ? cover : ice);
                }
            }
        }
    }
}
