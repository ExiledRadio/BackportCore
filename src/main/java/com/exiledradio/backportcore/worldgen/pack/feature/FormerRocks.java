package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** What else had a type of its own before 26.3: glowstone, basalt, desert wells; and the disks of before 1.19. */
final class FormerRocks {
    private static final State BASALT = State.of("minecraft:basalt");
    private static final State GLOWSTONE = State.of("minecraft:glowstone");

    private FormerRocks() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("glowstone_blob")) {
            return glowstone();
        }
        if (type.equals("basalt_pillar")) {
            return pillar();
        }
        if (type.equals("basalt_columns")) {
            return new Columns(Numbers.whole(o.get("reach")), Numbers.whole(o.get("height")));
        }
        if (type.equals("desert_well")) {
            return well();
        }
        return type.equals("ice_patch") || type.equals("disk") && o.has("targets") ? disk(o, type.equals("ice_patch")) : null;
    }

    private static Feature glowstone() {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                State above = r.get(at.up());
                if (!r.empty(at) || !above.is("minecraft:netherrack") && !above.is("minecraft:basalt") && !above.is("minecraft:blackstone")) {
                    return false;
                }
                r.set(at, GLOWSTONE);
                for (int i = 0; i < 1500; i++) {
                    int dx = random.nextInt(8) - random.nextInt(8);
                    int dy = -random.nextInt(12);
                    Pos p = at.add(dx, dy, random.nextInt(8) - random.nextInt(8));
                    if (r.empty(p)) {
                        int near = 0;
                        for (int dir = 0; dir < 6 && near < 2; dir++) {
                            near += r.get(p.to(dir)) == GLOWSTONE ? 1 : 0;
                        }
                        if (near == 1) {
                            r.set(p, GLOWSTONE);
                        }
                    }
                }
                return true;
            }
        };
    }

    /** A pillar of basalt from a ceiling down, with rough sides and a heap around its foot. */
    private static Feature pillar() {
        return new Feature() {
            private final int[] sides = {Dir.NORTH, Dir.SOUTH, Dir.WEST, Dir.EAST};

            @Override
            public boolean place(Region r, Rng random, Pos at) {
                if (!r.empty(at) || r.empty(at.up())) {
                    return false;
                }
                boolean[] rough = {true, true, true, true};
                Pos p = at;
                for (; r.empty(p); p = p.down()) {
                    if (r.outside(p.y)) {
                        return true;
                    }
                    r.set(p, BASALT);
                    for (int i = 0; i < 4; i++) {
                        rough[i] = rough[i] && random.nextInt(10) != 0;
                        if (rough[i]) {
                            r.set(p.to(this.sides[i]), BASALT);
                        }
                    }
                }
                for (int dir : this.sides) {
                    if (random.nextBoolean()) {
                        r.set(p.up().to(dir), BASALT);
                    }
                }
                for (int dx = -3; dx < 4; dx++) {
                    for (int dz = -3; dz < 4; dz++) {
                        if (random.nextInt(10) < 10 - Math.abs(dx) * Math.abs(dz)) {
                            this.heap(r, p.add(dx, 0, dz));
                        }
                    }
                }
                return true;
            }

            /** Lets a block fall up to three and lie where there is ground. */
            private void heap(Region r, Pos p) {
                for (int i = 0; i < 3 && r.empty(p.down()); i++) {
                    p = p.down();
                }
                if (!r.empty(p.down())) {
                    r.set(p, BASALT);
                }
            }
        };
    }

    /** A field of basalt columns on the ground of a delta, over lava too. */
    private static final class Columns extends Feature {
        private static final BlockSet NEVER_ON = new BlockSet(Arrays.asList("minecraft:lava", "minecraft:bedrock", "minecraft:magma_block",
                "minecraft:soul_sand",
                "minecraft:nether_bricks", "minecraft:nether_brick_fence", "minecraft:nether_brick_stairs", "minecraft:nether_wart", "minecraft:chest",
                        "minecraft:spawner"));
        private final Numbers.Whole reach;
        private final Numbers.Whole height;

        Columns(Numbers.Whole reach, Numbers.Whole height) {
            this.reach = reach;
            this.height = height;
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            if (!stands(r, at)) {
                return false;
            }
            int high = this.height.pick(random);
            boolean dense = random.nextFloat() < 0.9F;
            int wide = Math.min(high, dense ? 5 : 8);
            int count = dense ? 50 : 15;
            boolean any = false;
            for (int i = 0; i < count; i++) {
                int x = at.x - wide + random.nextInt(2 * wide + 1);
                int y = at.y + random.nextInt(1);
                Pos p = new Pos(x, y, at.z - wide + random.nextInt(2 * wide + 1));
                int left = high - p.blocks(at);
                if (left >= 0) {
                    any |= cluster(r, p, left, this.reach.pick(random));
                }
            }
            return any;
        }

        private static boolean cluster(Region r, Pos at, int height, int reach) {
            boolean any = false;
            for (int dz = -reach; dz <= reach; dz++) {
                for (int dx = -reach; dx <= reach; dx++) {
                    int far = Math.abs(dx) + Math.abs(dz);
                    Pos p = at.add(dx, 0, dz);
                    p = open(r, p) ? ground(r, p, far) : air(r, p, far);
                    for (int left = height - far / 2; p != null && left >= 0; left--) {
                        if (open(r, p)) {
                            r.set(p, BASALT);
                            any = true;
                        } else if (!r.get(p).is("minecraft:basalt")) {
                            break;
                        }
                        p = p.up();
                    }
                }
            }
            return any;
        }

        private static boolean open(Region r, Pos p) {
            State s = r.get(p);
            return s.air || s.lava && p.y <= r.seaLevel;
        }

        private static boolean stands(Region r, Pos p) {
            State below = r.get(p.down());
            return open(r, p) && !below.air && !NEVER_ON.has(below);
        }

        private static Pos ground(Region r, Pos p, int steps) {
            for (int i = 0; i < steps && p.y > r.minY + 1; i++) {
                if (stands(r, p)) {
                    return p;
                }
                p = p.down();
            }
            return null;
        }

        private static Pos air(Region r, Pos p, int steps) {
            for (int i = 0; i < steps && p.y <= r.maxY(); i++) {
                State s = r.get(p);
                if (NEVER_ON.has(s)) {
                    return null;
                }
                if (s.air) {
                    return p;
                }
                p = p.up();
            }
            return null;
        }
    }

    private static Feature well() {
        final State stone = State.of("minecraft:sandstone");
        final State slab = State.of("minecraft:sandstone_slab");
        final State sand = State.of("minecraft:sand");
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                at = at.up();
                while (r.empty(at) && at.y > r.minY + 2) {
                    at = at.down();
                }
                if (r.get(at) != sand) {
                    return false;
                }
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (r.empty(at.add(dx, -1, dz)) && r.empty(at.add(dx, -2, dz))) {
                            return false;
                        }
                    }
                }
                this.build(r, at);
                for (int deep = 1; deep <= 2; deep++) {
                    int side = random.nextInt(5);
                    this.buried(r, (side == 0 ? at : at.to(new int[] {Dir.EAST, Dir.SOUTH, Dir.WEST, Dir.NORTH}[side - 1])).down(deep));
                }
                return true;
            }

            private void build(Region r, Pos at) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        int far = Math.abs(dx) + Math.abs(dz);
                        boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        for (int y = -2; y <= 0; y++) {
                            r.set(at.add(dx, y, dz), far < 2 && y > -2 ? y == 0 ? State.WATER : sand : stone);
                        }
                        if (rim) {
                            r.set(at.add(dx, 1, dz), dx == 0 || dz == 0 ? slab : stone);
                            continue;
                        }
                        r.set(at.add(dx, 4, dz), far == 0 ? stone : slab);
                        for (int y = 1; far == 2 && y <= 3; y++) {
                            r.set(at.add(dx, y, dz), stone);
                        }
                    }
                }
            }

            private void buried(Region r, Pos p) {
                r.set(p, State.of("minecraft:suspicious_sand"));
                JsonObject tag = new JsonObject();
                tag.addProperty("LootTable", "minecraft:archaeology/desert_well");
                tag.addProperty("LootTableSeed", ((long) p.x & 67108863L) << 38 | ((long) p.z & 67108863L) << 12 | (long) p.y & 4095L);
                r.data(p, tag);
            }
        };
    }

    /** A disk by the blocks it replaces: under water, or of ice where there is a snow block. */
    private static Feature disk(JsonObject o, final boolean ice) {
        final State state = State.read(o.get("state"));
        final Numbers.Whole radius = Numbers.whole(o.get("radius"));
        final int half = o.get("half_height").getAsInt();
        final Set<String> targets = new HashSet<String>();
        for (JsonElement e : o.getAsJsonArray("targets")) {
            targets.add(Former.name(e).replaceFirst("^(?!.*:)", "minecraft:"));
        }
        final boolean falls = state.is("minecraft:sand") || state.is("minecraft:red_sand") || state.is("minecraft:gravel")
                || state.block.endsWith("_concrete_powder");
        final State under = State.of(state.is("minecraft:red_sand") ? "minecraft:red_sandstone" : "minecraft:sandstone");
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                while (ice && r.empty(at) && at.y > r.minY + 2) {
                    at = at.down();
                }
                if (ice ? !r.get(at).is("minecraft:snow_block") : !r.get(at).isWater()) {
                    return false;
                }
                boolean any = false;
                int n = radius.pick(random);
                for (int dx = -n; dx <= n; dx++) {
                    for (int dz = -n; dz <= n; dz++) {
                        any |= dx * dx + dz * dz <= n * n && this.column(r, at.add(dx, 0, dz));
                    }
                }
                return any;
            }

            private boolean column(Region r, Pos at) {
                boolean any = false;
                boolean above = false;
                for (int y = at.y + half; y >= at.y - half - 1; y--) {
                    Pos p = at.at(y);
                    State here = r.get(p);
                    boolean put = y > at.y - half - 1 && targets.contains(here.block);
                    if (put) {
                        r.set(p, state);
                        r.markAbove(p);
                        any = true;
                    }
                    if (falls && above && here.air) {
                        r.set(p.up(), under);
                    }
                    above = put;
                }
                return any;
            }
        };
    }
}
