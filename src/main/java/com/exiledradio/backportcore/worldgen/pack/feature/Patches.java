package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.Set;

/** New ground with plants on it, moss and clay, and the roots below a tree that stands over a cave. */
final class Patches {

    private Patches() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("vegetation_patch")) {
            return new Patch(o, f, false);
        }
        if (type.equals("waterlogged_vegetation_patch")) {
            return new Patch(o, f, true);
        }
        return type.equals("root_system") ? new Roots(o, f) : null;
    }

    /** A patch of ground on a floor or a ceiling, or a pool of water in it. */
    private static final class Patch extends Feature {
        private final BlockSet replaceable;
        private final Chooser ground;
        private final Placed plants;
        private final Numbers.Whole depth;
        private final Numbers.Whole radius;
        private final float deeper;
        private final float plantChance;
        private final float edgeChance;
        private final int range;
        private final boolean pool;
        /** Towards the ground. */
        private final int in;

        Patch(JsonObject o, Features f, boolean pool) {
            this.replaceable = Caves.blocks(o.get("replaceable"), f);
            this.ground = Chooser.read(o.get("ground_state"), f);
            this.plants = f.placed(o.get("vegetation_feature"));
            this.depth = Numbers.whole(o.get("depth"));
            this.radius = Numbers.whole(o.get("xz_radius"));
            this.deeper = o.get("extra_bottom_block_chance").getAsFloat();
            this.plantChance = o.get("vegetation_chance").getAsFloat();
            this.edgeChance = o.get("extra_edge_column_chance").getAsFloat();
            this.range = o.get("vertical_range").getAsInt();
            this.in = o.get("surface").getAsString().equals("ceiling") ? Dir.UP : Dir.DOWN;
            this.pool = pool;
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            int rx = this.radius.pick(random) + 1;
            int rz = this.radius.pick(random) + 1;
            // The plants come in the order of the set, so it has to be a HashSet here as it is there.
            Set<Pos> done = new HashSet<Pos>();
            for (int dx = -rx; dx <= rx; dx++) {
                for (int dz = -rz; dz <= rz; dz++) {
                    boolean edgeX = Math.abs(dx) == rx;
                    boolean edgeZ = Math.abs(dz) == rz;
                    if (edgeX && edgeZ) {
                        continue;
                    }
                    if ((edgeX || edgeZ) && (this.edgeChance == 0.0F || random.nextFloat() > this.edgeChance)) {
                        continue;
                    }
                    this.column(r, random, at.add(dx, 0, dz), done);
                }
            }
            if (this.pool) {
                done = this.fill(r, done);
            }
            for (Pos p : done) {
                if (this.plantChance > 0.0F && random.nextFloat() < this.plantChance) {
                    this.plant(r, random, p);
                }
            }
            return !done.isEmpty();
        }

        private void column(Region r, Rng random, Pos from, Set<Pos> done) {
            int step = Dir.y(this.in);
            int y = from.y;
            for (int i = 0; i < this.range && r.empty(from.x, y, from.z); i++) {
                y += step;
            }
            for (int i = 0; i < this.range && !r.empty(from.x, y, from.z); i++) {
                y -= step;
            }
            Pos top = from.at(y + step);
            if (!r.empty(from.x, y, from.z) || !r.get(top).sturdy(Dir.back(this.in))) {
                return;
            }
            int n = this.depth.pick(random);
            if (this.deeper > 0.0F && random.nextFloat() < this.deeper) {
                n++;
            }
            if (this.ground(r, random, top, n)) {
                done.add(top);
            }
        }

        /** Replaces down to a depth; a block that is right already takes a turn but doesn't go deeper. */
        private boolean ground(Region r, Rng random, Pos p, int n) {
            for (int i = 0; i < n; i++) {
                State s = this.ground.get(r, random, p);
                State was = r.get(p);
                if (!s.block.equals(was.block)) {
                    if (!this.replaceable.has(was)) {
                        return i != 0;
                    }
                    r.set(p, s);
                    p = p.to(this.in);
                }
            }
            return true;
        }

        /** Turns the ground into water where it can't run out. */
        private Set<Pos> fill(Region r, Set<Pos> done) {
            Set<Pos> water = new HashSet<Pos>();
            for (Pos p : done) {
                boolean open = !r.get(p.down()).sturdy(Dir.UP);
                for (int dir : Dir.AROUND) {
                    open |= !r.get(p.to(dir)).sturdy(Dir.back(dir));
                }
                if (!open) {
                    water.add(p);
                }
            }
            for (Pos p : water) {
                r.set(p, State.WATER);
            }
            return water;
        }

        private void plant(Region r, Rng random, Pos p) {
            int out = Dir.back(this.in);
            if (!this.pool) {
                this.plants.place(r, random, p.to(out));
            } else if (this.plants.place(r, random, p.down().to(out))) {
                State s = r.get(p);
                if (s.has("waterlogged") && !s.yes("waterlogged")) {
                    r.set(p, s.with("waterlogged", "true"));
                }
            }
        }
    }

    /** Looks for the open ground over a cave, puts a tree there, and roots from it down to the cave. */
    private static final class Roots extends Feature {
        private final Placed tree;
        private final int space;
        private final int levelDistance;
        private final int levelDeviation;
        private final int rootRadius;
        private final BlockSet replaceable;
        private final Chooser root;
        private final int rootTries;
        private final int maxHeight;
        private final int hangingRadius;
        private final int hangingSpan;
        private final Chooser hanging;
        private final int hangingTries;
        private final int water;
        private final Test position;

        Roots(JsonObject o, Features f) {
            this.tree = f.placed(o.get("feature"));
            this.space = o.get("required_vertical_space_for_tree").getAsInt();
            // Both came in with 26.2: before, the ground around was not asked about.
            this.levelDistance = o.has("level_test_distance") ? o.get("level_test_distance").getAsInt() : 0;
            this.levelDeviation = o.has("max_level_deviation") ? o.get("max_level_deviation").getAsInt() : 0;
            this.rootRadius = o.get("root_radius").getAsInt();
            this.replaceable = Caves.blocks(o.get("root_replaceable"), f);
            this.root = Chooser.read(o.get("root_state_provider"), f);
            this.rootTries = o.get("root_placement_attempts").getAsInt();
            this.maxHeight = o.get("root_column_max_height").getAsInt();
            this.hangingRadius = o.get("hanging_root_radius").getAsInt();
            this.hangingSpan = o.get("hanging_roots_vertical_span").getAsInt();
            this.hanging = Chooser.read(o.get("hanging_root_state_provider"), f);
            this.hangingTries = o.get("hanging_root_placement_attempts").getAsInt();
            this.water = o.get("allowed_vertical_water_for_tree").getAsInt();
            this.position = o.has("allowed_tree_position") ? Test.read(o.get("allowed_tree_position"), f) : whereTreesFit(f);
        }

        /** Before a pack could say where: in air or in what trees replace. */
        private static Test whereTreesFit(Features f) {
            final BlockSet soft = f.blocks.blocks("replaceable_by_trees");
            return new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    State s = r.get(x, y, z);
                    return s.air || soft.has(s);
                }
            };
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            if (!r.empty(at)) {
                return false;
            }
            if (this.treeAndRoots(r, random, at)) {
                this.hang(r, random, at);
            }
            return true;
        }

        private boolean treeAndRoots(Region r, Rng random, Pos at) {
            for (int i = 0; i < this.maxHeight; i++) {
                Pos p = at.up(i + 1);
                if (r.top(Heightmap.WORLD_SURFACE, p.x, p.z) < p.y) {
                    return false;
                }
                if (this.position.test(r, p) && this.fits(r, p)) {
                    State below = r.get(p.down());
                    if (r.fluidIn(below, "minecraft:lava") || !below.solid()) {
                        return false;
                    }
                    if (this.tree(r, random, p)) {
                        for (int y = at.y; y < at.y + i; y++) {
                            this.around(r, random, at.at(y));
                        }
                        return true;
                    }
                }
            }
            return false;
        }

        private boolean tree(Region r, Rng random, Pos p) {
            boolean before = r.rooted;
            r.rooted = true;
            try {
                return this.tree.place(r, random, p);
            } finally {
                r.rooted = before;
            }
        }

        private boolean fits(Region r, Pos p) {
            for (int i = 1; i <= this.space; i++) {
                State s = r.get(p.up(i));
                if (!s.air && (i + 1 > this.water || !r.fluidIn(s, "minecraft:water"))) {
                    return false;
                }
            }
            if (this.levelDistance > 0) {
                for (int dir : Dir.AROUND) {
                    Pos side = p.to(dir, this.levelDistance);
                    if (r.empty(side.down(this.levelDeviation)) || !r.empty(side.up(this.levelDeviation))) {
                        return false;
                    }
                }
            }
            return true;
        }

        private static int off(Rng random, int reach) {
            int a = random.nextInt(reach);
            return a - random.nextInt(reach);
        }

        private void around(Region r, Rng random, Pos center) {
            for (int i = 0; i < this.rootTries; i++) {
                int dx = off(random, this.rootRadius);
                int dz = off(random, this.rootRadius);
                Pos p = center.add(dx, 0, dz);
                if (this.replaceable.has(r.get(p))) {
                    r.set(p, this.root.get(r, random, p));
                }
            }
        }

        private void hang(Region r, Rng random, Pos at) {
            for (int i = 0; i < this.hangingTries; i++) {
                int dx = off(random, this.hangingRadius);
                int dy = off(random, this.hangingSpan);
                int dz = off(random, this.hangingRadius);
                Pos p = at.add(dx, dy, dz);
                if (r.empty(p)) {
                    State s = this.hanging.get(r, random, p);
                    if (Survival.can(r, s, p) && r.get(p.up()).sturdy(Dir.DOWN)) {
                        r.set(p, s);
                    }
                }
            }
        }
    }
}
