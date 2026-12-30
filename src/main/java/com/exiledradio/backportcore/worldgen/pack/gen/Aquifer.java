package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Ctx;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.density.Volume;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Tells stone, air and fluid apart from a density: water and lava at their own heights underground, with walls between
 * them. Without a pack's {@code aquifers}, only the sea and the lava under it.
 */
final class Aquifer {
    static final int NOWHERE = -32512;
    private static final double FLOWING = likeness(100, 144);
    private static final int[] AROUND = {0, 0, -2, -1, -1, -1, 0, -1, 1, -1, -3, 0, -2, 0, -1, 0, 1, 0, -2, 1, -1, 1, 0, 1, 1, 1};

    /** A fluid up to a height. */
    private static final class Level {
        final int y;
        final State fluid;

        Level(int y, State fluid) {
            this.y = y;
            this.fluid = fluid;
        }

        State at(int blockY) {
            return blockY < this.y ? this.fluid : State.AIR;
        }

        boolean same(Level o) {
            return this.y == o.y && this.fluid == o.fluid;
        }
    }

    private final Seeds seeds;
    private final Sampler[] of;
    private final Level lava = new Level(-54, State.LAVA);
    private final Level sea;
    private final int lavaBelow;
    private final Rng.Positional random;

    /** Whether the last fluid should start flowing. */
    boolean flows;

    private Ctx ctx;
    private int gridX;
    private int gridY;
    private int gridZ;
    private int sizeX;
    private int sizeZ;
    private Level[] levels = new Level[0];
    private int[] centers = new int[0];
    private boolean[] placed = new boolean[0];
    private int plainAbove;
    private final Map<Long, Integer> surface = new HashMap<Long, Integer>();
    private double barrier;

    Aquifer(Seeds seeds, Settings settings) {
        this.seeds = seeds;
        this.sea = new Level(settings.seaLevel, settings.fluid.air ? State.AIR : settings.fluid);
        this.lavaBelow = Math.min(-54, settings.seaLevel);
        this.random = seeds.blocks("minecraft:aquifer");
        if (settings.aquifers == null) {
            this.of = null;
        } else {
            this.of = new Sampler[6];
            for (int i = 0; i < 6; i++) {
                this.of[i] = seeds.sampler(settings.aquifers[i]);
            }
        }
    }

    void begin(Ctx ctx, Volume v) {
        if (this.of == null) {
            return;
        }
        this.ctx = ctx;
        this.surface.clear();
        this.gridX = v.minX - 5 >> 4;
        int maxX = (v.maxX() - 5 >> 4) + 1;
        this.sizeX = maxX - this.gridX + 1;
        this.gridY = Math.floorDiv(v.minY + 1, 12) - 1;
        int sizeY = Math.floorDiv(v.maxY() + 1, 12) + 1 - this.gridY + 1;
        this.gridZ = v.minZ - 5 >> 4;
        int maxZ = (v.maxZ() - 5 >> 4) + 1;
        this.sizeZ = maxZ - this.gridZ + 1;
        int size = this.sizeX * sizeY * this.sizeZ;
        if (this.levels.length < size) {
            this.levels = new Level[size];
            this.centers = new int[size * 3];
            this.placed = new boolean[size];
        } else {
            Arrays.fill(this.levels, null);
            Arrays.fill(this.placed, false);
        }
        int highest = this.highest(this.gridX << 4, this.gridZ << 4, (maxX << 4) + 9, (maxZ << 4) + 9) + 8;
        this.plainAbove = (Math.floorDiv(highest + 12, 12) + 1) * 12 + 11 - 1;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | (long) z & 4294967295L;
    }

    private int highest(int x0, int z0, int x1, int z1) {
        int qx = x0 >> 2;
        int qz = z0 >> 2;
        Volume v = new Volume((x1 >> 2) - qx + 1, 1, (z1 >> 2) - qz + 1, qx << 2, 0, qz << 2, 4, 1, 4);
        float[] values = new float[v.size];
        this.of[5].fill(this.ctx, values, v);
        int out = Integer.MIN_VALUE;
        for (int x = 0; x < v.sizeX; x++) {
            for (int z = 0; z < v.sizeZ; z++) {
                int y = ModernMath.floor(values[v.index(x, 0, z)]);
                this.surface.put(key(v.x(x), v.z(z)), y);
                out = Math.max(out, y);
            }
        }
        return out;
    }

    private int surface(int x, int z) {
        x = x >> 2 << 2;
        z = z >> 2 << 2;
        Long key = key(x, z);
        Integer y = this.surface.get(key);
        if (y == null) {
            y = ModernMath.floor(this.of[5].at(this.ctx, x, 0, z));
            this.surface.put(key, y);
        }
        return y;
    }

    private Level plain(int y) {
        return y < this.lavaBelow ? this.lava : this.sea;
    }

    private static double likeness(int near, int far) {
        return 1.0D - (double) (far - near) / 25.0D;
    }

    /** @return null for stone, air or a fluid */
    State get(int x, int y, int z, double density) {
        this.flows = false;
        if (density > 0.0D) {
            return null;
        }
        State plain = this.plain(y).at(y);
        if (this.of == null || y > this.plainAbove) {
            return plain;
        }
        if (plain.lava) {
            return State.LAVA;
        }
        int ax = x - 5 >> 4;
        int ay = Math.floorDiv(y + 1, 12);
        int az = z - 5 >> 4;
        int d1 = Integer.MAX_VALUE;
        int d2 = Integer.MAX_VALUE;
        int d3 = Integer.MAX_VALUE;
        int d4 = Integer.MAX_VALUE;
        int i1 = 0;
        int i2 = 0;
        int i3 = 0;
        int i4 = 0;
        for (int gx = ax; gx <= ax + 1; gx++) {
            for (int gy = ay - 1; gy <= ay + 1; gy++) {
                for (int gz = az; gz <= az + 1; gz++) {
                    int i = ((gy - this.gridY) * this.sizeZ + gz - this.gridZ) * this.sizeX + gx - this.gridX;
                    if (!this.placed[i]) {
                        Rng r = this.random.at(gx, gy, gz);
                        this.centers[i * 3] = (gx << 4) + r.nextInt(10);
                        this.centers[i * 3 + 1] = gy * 12 + r.nextInt(9);
                        this.centers[i * 3 + 2] = (gz << 4) + r.nextInt(10);
                        this.placed[i] = true;
                    }
                    int dx = this.centers[i * 3] - x;
                    int dy = this.centers[i * 3 + 1] - y;
                    int dz = this.centers[i * 3 + 2] - z;
                    int d = dx * dx + dy * dy + dz * dz;
                    if (d1 >= d) {
                        i4 = i3;
                        i3 = i2;
                        i2 = i1;
                        i1 = i;
                        d4 = d3;
                        d3 = d2;
                        d2 = d1;
                        d1 = d;
                    } else if (d2 >= d) {
                        i4 = i3;
                        i3 = i2;
                        i2 = i;
                        d4 = d3;
                        d3 = d2;
                        d2 = d;
                    } else if (d3 >= d) {
                        i4 = i3;
                        i3 = i;
                        d4 = d3;
                        d3 = d;
                    } else if (d4 >= d) {
                        i4 = i;
                        d4 = d;
                    }
                }
            }
        }
        Level l1 = this.level(i1);
        State out = l1.at(y);
        double like12 = likeness(d1, d2);
        if (like12 <= 0.0D) {
            this.flows = like12 >= FLOWING && !l1.same(this.level(i2));
            return out;
        }
        if (out.water && this.plain(y - 1).at(y - 1).lava) {
            this.flows = true;
            return out;
        }
        this.barrier = Double.NaN;
        Level l2 = this.level(i2);
        if (density + like12 * this.wall(x, y, z, l1, l2) > 0.0D) {
            return null;
        }
        Level l3 = this.level(i3);
        double like13 = likeness(d1, d3);
        if (like13 > 0.0D && density + like12 * like13 * this.wall(x, y, z, l1, l3) > 0.0D) {
            return null;
        }
        double like23 = likeness(d2, d3);
        if (like23 > 0.0D && density + like12 * like23 * this.wall(x, y, z, l2, l3) > 0.0D) {
            return null;
        }
        this.flows = !l1.same(l2) || like23 >= FLOWING && !l2.same(l3) || like13 >= FLOWING && !l1.same(l3)
                || like13 >= FLOWING && likeness(d1, d4) >= FLOWING && !l1.same(this.level(i4));
        return out;
    }

    private double wall(int x, int y, int z, Level a, Level b) {
        State fa = a.at(y);
        State fb = b.at(y);
        if (fa.lava && fb.water || fa.water && fb.lava) {
            return 2.0D;
        }
        int apart = Math.abs(a.y - b.y);
        if (apart == 0) {
            return 0.0D;
        }
        double above = (double) y + 0.5D - 0.5D * (double) (a.y + b.y);
        double inside = (double) apart / 2.0D - Math.abs(above);
        double slope;
        if (above > 0.0D) {
            slope = inside > 0.0D ? inside / 1.5D : inside / 2.5D;
        } else {
            double p = 3.0D + inside;
            slope = p > 0.0D ? p / 3.0D : p / 10.0D;
        }
        double noise = 0.0D;
        if (!(slope < -2.0D) && !(slope > 2.0D)) {
            if (Double.isNaN(this.barrier)) {
                this.barrier = (double) this.of[0].at(this.ctx, x, y, z);
            }
            noise = this.barrier;
        }
        return 2.0D * (noise + slope);
    }

    private Level level(int i) {
        Level l = this.levels[i];
        if (l == null) {
            l = this.find(this.centers[i * 3], this.centers[i * 3 + 1], this.centers[i * 3 + 2]);
            this.levels[i] = l;
        }
        return l;
    }

    private Level find(int x, int y, int z) {
        Level plain = this.plain(y);
        int lowest = Integer.MAX_VALUE;
        boolean underSea = false;
        for (int i = 0; i < AROUND.length; i += 2) {
            int surface = this.surface(x + (AROUND[i] << 4), z + (AROUND[i + 1] << 4));
            int top = surface + 8;
            boolean here = i == 0;
            if (here && y - 12 > top) {
                return plain;
            }
            boolean pokes = y + 12 > top;
            if (pokes || here) {
                Level there = this.plain(top);
                if (!there.at(top).air) {
                    underSea |= here;
                    if (pokes) {
                        return there;
                    }
                }
            }
            lowest = Math.min(lowest, surface);
        }
        int level = this.height(x, y, z, plain, lowest, underSea);
        State fluid = plain.fluid;
        if (level <= -10 && level != NOWHERE && !fluid.lava) {
            double v = (double) this.of[3].at(this.ctx, Math.floorDiv(x, 64), Math.floorDiv(y, 40), Math.floorDiv(z, 64));
            if (Math.abs(v) > 0.3D) {
                fluid = State.LAVA;
            }
        }
        return new Level(level, fluid);
    }

    private int height(int x, int y, int z, Level plain, int lowest, boolean underSea) {
        if ((double) this.of[4].at(this.ctx, x, y, z) > 0.0D) {
            return NOWHERE;
        }
        double near = underSea ? ModernMath.clampedMap((double) (lowest + 8 - y), 0.0D, 64.0D, 1.0D, 0.0D) : 0.0D;
        double v = ModernMath.clamp((double) this.of[1].at(this.ctx, x, y, z), -1.0D, 1.0D);
        if (v - ModernMath.map(near, 1.0D, 0.0D, -0.3D, 0.8D) > 0.0D) {
            return plain.y;
        }
        if (v - ModernMath.map(near, 1.0D, 0.0D, -0.8D, 0.4D) > 0.0D) {
            int cell = Math.floorDiv(y, 40);
            double spread = (double) (this.of[2].at(this.ctx, Math.floorDiv(x, 16), cell, Math.floorDiv(z, 16)) * 10.0F);
            return Math.min(lowest, cell * 40 + 20 + ModernMath.quantize(spread, 3));
        }
        return NOWHERE;
    }
}
