package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

/** A hollow of a few overlapping balls, half full of lava or water. */
final class Lake extends Feature {
    private static final int SIZE = 16;
    private static final int DEPTH = 8;
    private static final State CAVE_AIR = State.of("minecraft:cave_air");
    private static final State ICE = State.of("minecraft:ice");

    private final Chooser fluid;
    private final Chooser barrier;
    private final Test fits;
    private final Test opens;
    private final Test hardens;

    private Lake(JsonObject o, Features f) {
        // 1.16 and 1.17 had only the fluid, and stone around lava.
        State old = o.has("state") ? State.read(o.get("state")) : null;
        this.fluid = old != null ? Chooser.of(old) : Chooser.read(o.get("fluid"), f);
        this.barrier = old != null ? Chooser.of(old.lava ? State.STONE : State.AIR) : Chooser.read(o.get("barrier"), f);
        this.fits = o.has("can_place_feature") ? Test.read(o.get("can_place_feature"), f) : Test.ALWAYS;
        this.opens = test(o, "can_replace_with_air_or_fluid", "features_cannot_replace", f);
        this.hardens = test(o, "can_replace_with_barrier", "lava_pool_stone_cannot_replace", f);
    }

    static Feature read(String type, JsonObject o, Features f) {
        return type.equals("lake") ? new Lake(o, f) : null;
    }

    /** Before 26.2 what a lake left alone was the game's to say. */
    private static Test test(JsonObject o, String name, final String spared, Features f) {
        if (o.has(name)) {
            return Test.read(o.get(name), f);
        }
        return new Test() {
            @Override
            public boolean test(Region r, int x, int y, int z) {
                return !r.in(r.get(x, y, z), spared);
            }
        };
    }

    private static int cell(int x, int y, int z) {
        return (x * SIZE + z) * DEPTH + y;
    }

    private static boolean[] shape(Rng random) {
        boolean[] in = new boolean[SIZE * SIZE * DEPTH];
        int balls = random.nextInt(4) + 4;
        for (int i = 0; i < balls; i++) {
            double sx = random.nextDouble() * 6.0D + 3.0D;
            double sy = random.nextDouble() * 4.0D + 2.0D;
            double sz = random.nextDouble() * 6.0D + 3.0D;
            double cx = random.nextDouble() * (16.0D - sx - 2.0D) + 1.0D + sx / 2.0D;
            double cy = random.nextDouble() * (8.0D - sy - 4.0D) + 2.0D + sy / 2.0D;
            double cz = random.nextDouble() * (16.0D - sz - 2.0D) + 1.0D + sz / 2.0D;
            for (int x = 1; x < SIZE - 1; x++) {
                for (int z = 1; z < SIZE - 1; z++) {
                    for (int y = 1; y < DEPTH - 1; y++) {
                        double dx = ((double) x - cx) / (sx / 2.0D);
                        double dy = ((double) y - cy) / (sy / 2.0D);
                        double dz = ((double) z - cz) / (sz / 2.0D);
                        if (dx * dx + dy * dy + dz * dz < 1.0D) {
                            in[cell(x, y, z)] = true;
                        }
                    }
                }
            }
        }
        return in;
    }

    private static boolean at(boolean[] in, int x, int y, int z) {
        return x >= 0 && x < SIZE && y >= 0 && y < DEPTH && z >= 0 && z < SIZE && in[cell(x, y, z)];
    }

    /** Whether a cell is just outside the hollow. */
    private static boolean edge(boolean[] in, int x, int y, int z) {
        if (at(in, x, y, z)) {
            return false;
        }
        for (int dir = 0; dir < 6; dir++) {
            if (at(in, x + Dir.x(dir), y + Dir.y(dir), z + Dir.z(dir))) {
                return true;
            }
        }
        return false;
    }

    /** The walls have to hold the fluid, and nothing may flow in from above. */
    private boolean tight(Region r, Pos from, boolean[] in, State fluid) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                for (int y = 0; y < DEPTH; y++) {
                    if (edge(in, x, y, z)) {
                        Pos p = from.add(x, y, z);
                        State s = r.get(p);
                        boolean liquid = s.water || s.lava || s.is("minecraft:bubble_column");
                        if (y >= 4 ? liquid : !s.solid() && s != fluid) {
                            return false;
                        }
                        if (!this.fits.test(r, p)) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        if (at.y <= r.minY + 4) {
            return false;
        }
        Pos from = at.add(-8, -4, -8);
        boolean[] in = shape(random);
        State fluid = this.fluid.get(r, random, from);
        if (!this.tight(r, from, in, fluid)) {
            return false;
        }
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                for (int y = 0; y < DEPTH; y++) {
                    Pos p = from.add(x, y, z);
                    if (at(in, x, y, z) && this.opens.test(r, p)) {
                        r.set(p, y >= 4 ? CAVE_AIR : fluid);
                        if (y >= 4) {
                            r.markAbove(p);
                        }
                    }
                }
            }
        }
        State barrier = this.barrier.get(r, random, from);
        if (!barrier.air) {
            this.line(r, random, from, in, barrier);
        }
        if (fluid.isWater()) {
            this.freeze(r, from);
        }
        return true;
    }

    private void line(Region r, Rng random, Pos from, boolean[] in, State barrier) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                for (int y = 0; y < DEPTH; y++) {
                    if (edge(in, x, y, z) && (y < 4 || random.nextInt(2) != 0)) {
                        Pos p = from.add(x, y, z);
                        if (r.get(p).solid() && this.hardens.test(r, p)) {
                            r.set(p, barrier);
                            r.markAbove(p);
                        }
                    }
                }
            }
        }
    }

    private void freeze(Region r, Pos from) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                Pos p = from.add(x, 4, z);
                State s = r.get(p);
                if (r.biome(p).cold(p.x, p.y, p.z, r.seaLevel) && !r.outside(p.y) && s.water && s.source() && this.opens.test(r, p)) {
                    r.set(p, ICE);
                }
            }
        }
    }
}
