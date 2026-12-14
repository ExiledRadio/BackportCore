package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

/** What the cold places: blue ice under icebergs, spikes of ice, and snow and frozen water on top of everything. */
final class Ice {
    private static final State ICE = State.of("minecraft:ice");
    private static final State PACKED = State.of("minecraft:packed_ice");
    private static final State BLUE = State.of("minecraft:blue_ice");
    private static final State SNOW = State.of("minecraft:snow");

    private Ice() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("iceberg")) {
            return new Iceberg(State.read(o.get("state")));
        }
        if (type.equals("blue_ice")) {
            return blue();
        }
        if (type.equals("spike")) {
            return spike(State.read(o.get("state")), Test.read(o.get("can_place_on"), f), Test.read(o.get("can_replace"), f));
        }
        if (type.equals("ice_spike")) {
            // Its settings before it had any.
            return spike(PACKED, Former.blocks(f, "minecraft:snow_block"), Former.blocks(f, "#minecraft:ice_spike_replaceable"));
        }
        if (type.equals("freeze_top_layer")) {
            return freeze();
        }
        return null;
    }

    private static Feature blue() {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                if (at.y > r.seaLevel - 1 || !r.get(at).water && !r.get(at.down()).water) {
                    return false;
                }
                if (!beside(r, at, PACKED, 1)) {
                    return false;
                }
                r.set(at, BLUE);
                for (int i = 0; i < 200; i++) {
                    int dy = random.nextInt(5) - random.nextInt(6);
                    int wide = dy < 2 ? 3 + dy / 2 : 3;
                    if (wide < 1) {
                        continue;
                    }
                    int dx = random.nextInt(wide) - random.nextInt(wide);
                    Pos p = at.add(dx, dy, random.nextInt(wide) - random.nextInt(wide));
                    State s = r.get(p);
                    if ((s.air || s.water || s == PACKED || s == ICE) && beside(r, p, BLUE, 0)) {
                        r.set(p, BLUE);
                    }
                }
                return true;
            }
        };
    }

    private static boolean beside(Region r, Pos p, State state, int firstDir) {
        for (int dir = firstDir; dir < 6; dir++) {
            if (r.get(p.to(dir)) == state) {
                return true;
            }
        }
        return false;
    }

    private static Feature spike(final State state, final Test on, final Test replace) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                while (r.empty(at) && at.y > r.minY + 2) {
                    at = at.down();
                }
                if (!on.test(r, at)) {
                    return false;
                }
                at = at.up(random.nextInt(4));
                int height = random.nextInt(4) + 7;
                int width = height / 4 + random.nextInt(2);
                if (width > 1 && random.nextInt(60) == 0) {
                    at = at.up(10 + random.nextInt(30));
                }
                for (int dy = 0; dy < height; dy++) {
                    this.layer(r, random, at, dy, (1.0F - (float) dy / (float) height) * (float) width);
                }
                int foot = Math.min(Math.max(width - 1, 0), 1);
                for (int dx = -foot; dx <= foot; dx++) {
                    for (int dz = -foot; dz <= foot; dz++) {
                        this.root(r, random, at.add(dx, -1, dz), dx != 0 && dz != 0 ? random.nextInt(5) : 50);
                    }
                }
                return true;
            }

            /** A round of the cone, and the same below for the body to sit in the ground. */
            private void layer(Region r, Rng random, Pos at, int dy, float size) {
                int n = (int) Math.ceil((double) size);
                for (int dx = -n; dx <= n; dx++) {
                    float x = (float) Math.abs(dx) - 0.25F;
                    for (int dz = -n; dz <= n; dz++) {
                        float z = (float) Math.abs(dz) - 0.25F;
                        if ((dx != 0 || dz != 0) && x * x + z * z > size * size) {
                            continue;
                        }
                        boolean edge = Math.abs(dx) == n || Math.abs(dz) == n;
                        if (edge && random.nextFloat() > 0.75F) {
                            continue;
                        }
                        this.put(r, at.add(dx, dy, dz));
                        if (dy != 0 && n > 1) {
                            this.put(r, at.add(dx, -dy, dz));
                        }
                    }
                }
            }

            private boolean takes(Region r, Pos p) {
                return r.empty(p) || replace.test(r, p);
            }

            private void put(Region r, Pos p) {
                if (this.takes(r, p)) {
                    r.set(p, state);
                }
            }

            /** Reaches down, whole at first and then with gaps. */
            private void root(Region r, Rng random, Pos p, int run) {
                while (p.y > 50 && (this.takes(r, p) || r.get(p) == state)) {
                    r.set(p, state);
                    p = p.down();
                    if (--run <= 0) {
                        p = p.down(random.nextInt(5) + 1);
                        run = random.nextInt(5);
                    }
                }
            }
        };
    }

    private static Feature freeze() {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                for (int x = at.x; x < at.x + 16; x++) {
                    for (int z = at.z; z < at.z + 16; z++) {
                        this.column(r, x, r.top(Heightmap.MOTION_BLOCKING, x, z), z);
                    }
                }
                return true;
            }

            private void column(Region r, int x, int y, int z) {
                PackBiome biome = r.biome(x, y, z);
                State top = r.get(x, y - 1, z);
                if (top.water && top.source() && !r.outside(y - 1) && biome.cold(x, y - 1, z, r.seaLevel)) {
                    r.set(x, y - 1, z, ICE);
                }
                if (r.outside(y) || !biome.snowy(x, y, z, r.seaLevel)) {
                    return;
                }
                State here = r.get(x, y, z);
                if ((here.air || here.block.equals(SNOW.block)) && Survival.can(r, SNOW, x, y, z)) {
                    r.set(x, y, z, SNOW);
                    State below = r.get(x, y - 1, z);
                    if (below.has("snowy")) {
                        r.set(x, y - 1, z, below.with("snowy", "true"));
                    }
                }
            }
        };
    }
}
