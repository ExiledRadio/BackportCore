package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

/** The leaves of the bigger and stranger trees: mega jungle and spruce, mangrove, cherry, poplar. */
final class Foliages {

    private Foliages() {
    }

    static Foliage read(String type, JsonObject o) {
        if (type.equals("jungle_foliage_placer") || type.equals("mega_pine_foliage_placer")) {
            return mega(type.equals("jungle_foliage_placer"), o);
        }
        if (type.equals("random_spread_foliage_placer")) {
            return spread(o);
        }
        if (type.equals("cherry_foliage_placer")) {
            return new Cherry(o);
        }
        return type.equals("poplar_foliage_placer") ? new Poplar(o) : null;
    }

    private static Foliage mega(final boolean jungle, JsonObject o) {
        final Numbers.Whole heights = Numbers.whole(o.get(jungle ? "height" : "crown_height"));
        return new Foliage(o) {
            @Override
            int height(Rng random, int treeHeight) {
                return heights.pick(random);
            }

            @Override
            void place(Growth g, Growth.Crown c, int height, int radius, int offset) {
                if (jungle) {
                    int n = c.wide() ? height : 1 + g.random.nextInt(2);
                    for (int y = offset; y >= offset - n; y--) {
                        this.layer(g, c.at, radius + c.wider + 1 - y, y, c.wide());
                    }
                    return;
                }
                int was = 0;
                for (int y = offset - height; y <= offset; y++) {
                    int smooth = radius + c.wider + ModernMath.floor((float) -y / (float) height * 3.5F);
                    // Two layers of the same size in a row would look flat.
                    boolean jags = y < 0 && smooth == was && (c.at.y + y & 1) == 0;
                    this.layer(g, c.at.up(y), jags ? smooth + 1 : smooth, 0, c.wide());
                    was = smooth;
                }
            }

            @Override
            boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide) {
                return dx + dz >= 7 || dx * dx + dz * dz > radius * radius;
            }
        };
    }

    private static Foliage spread(JsonObject o) {
        final Numbers.Whole heights = Numbers.whole(o.get("foliage_height"));
        final int tries = o.get("leaf_placement_attempts").getAsInt();
        return new Foliage(o) {
            @Override
            int height(Rng random, int treeHeight) {
                return heights.pick(random);
            }

            @Override
            void place(Growth g, Growth.Crown c, int height, int radius, int offset) {
                for (int i = 0; i < tries; i++) {
                    int dx = g.random.nextInt(radius) - g.random.nextInt(radius);
                    int dy = g.random.nextInt(height) - g.random.nextInt(height);
                    int dz = g.random.nextInt(radius) - g.random.nextInt(radius);
                    g.leaf(c.at.add(dx, dy, dz));
                }
            }

            @Override
            boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide) {
                return false;
            }
        };
    }

    private static final class Cherry extends Foliage {
        private final Numbers.Whole heights;
        private final float bottomHoles;
        private final float cornerHoles;
        private final float hanging;
        private final float hangingMore;

        Cherry(JsonObject o) {
            super(o);
            this.heights = Numbers.whole(o.get("height"));
            this.bottomHoles = o.get("wide_bottom_layer_hole_chance").getAsFloat();
            this.cornerHoles = o.get("corner_hole_chance").getAsFloat();
            this.hanging = o.get("hanging_leaves_chance").getAsFloat();
            this.hangingMore = o.get("hanging_leaves_extension_chance").getAsFloat();
        }

        @Override
        int height(Rng random, int treeHeight) {
            return this.heights.pick(random);
        }

        @Override
        void place(Growth g, Growth.Crown c, int height, int radius, int offset) {
            Pos at = c.at.up(offset);
            int n = radius + c.wider - 1;
            this.layer(g, at, n - 2, height - 3, c.wide());
            this.layer(g, at, n - 1, height - 4, c.wide());
            for (int y = height - 5; y >= 0; y--) {
                this.layer(g, at, n, y, c.wide());
            }
            this.fringe(g, at, n, -1, c.wide());
            this.fringe(g, at, n - 1, -2, c.wide());
        }

        /** A layer and the leaves that hang down from its edge. */
        private void fringe(Growth g, Pos at, int radius, int y, boolean wide) {
            this.layer(g, at, radius, y, wide);
            int more = wide ? 1 : 0;
            Pos log = at.down();
            for (int along : Dir.AROUND) {
                int out = Dir.right(along);
                int far = out == Dir.EAST || out == Dir.SOUTH ? radius + more : radius;
                Pos p = at.up(y - 1).to(out, far).to(along, -radius);
                for (int i = -radius; i < radius + more; i++) {
                    if (g.leaves.contains(p.up()) && this.hang(g, p, log, this.hanging)) {
                        this.hang(g, p.down(), log, this.hangingMore);
                    }
                    p = p.to(along);
                }
            }
        }

        private boolean hang(Growth g, Pos p, Pos log, float chance) {
            return p.blocks(log) < 7 && g.random.nextFloat() <= chance && g.leaf(p);
        }

        @Override
        boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide) {
            if (y == -1 && (dx == radius || dz == radius) && random.nextFloat() < this.bottomHoles) {
                return true;
            }
            boolean corner = dx == radius && dz == radius;
            if (radius > 2) {
                return corner || dx + dz > radius * 2 - 2 && random.nextFloat() < this.cornerHoles;
            }
            return corner && random.nextFloat() < this.cornerHoles;
        }
    }

    /** Layers with two opposite corners cut more than the other two. */
    private static final class Poplar extends Foliage {
        private final Numbers.Whole heights;
        private final float holes;

        Poplar(JsonObject o) {
            super(o);
            this.heights = Numbers.whole(o.get("height"));
            this.holes = o.get("side_hole_chance").getAsFloat();
        }

        @Override
        int height(Rng random, int treeHeight) {
            return this.heights.pick(random);
        }

        @Override
        void place(Growth g, Growth.Crown c, int height, int radius, int offset) {
            Pos at = c.at.up(offset);
            int n = radius + c.wider - 1;
            boolean flip = g.random.nextBoolean();
            this.row(g, at, n - 2, height - 1, c.wide(), height, flip);
            this.row(g, at, n - 1, height - 2, c.wide(), height, flip);
            this.row(g, at, n - 1, height - 3, c.wide(), height, flip);
            for (int y = height - 4; y >= 1; y--) {
                this.row(g, at, n, y, c.wide(), height, flip);
            }
            this.boughs(g, at.up(height - 4), n, c.wide(), flip);
            this.row(g, at, n - 1, 0, c.wide(), height, flip);
            this.row(g, at, ModernMath.clamp(n - 2, 1, 2), -1, c.wide(), height, flip);
        }

        private static int most(int dx, int dz, int radius, boolean top, boolean flip) {
            boolean small = flip ? dx > 0 && dz > 0 || dx < 0 && dz < 0 : dx > 0 && dz < 0 || dx < 0 && dz > 0;
            return radius * 2 - (small ? radius - 1 : top ? radius + 1 : radius);
        }

        private void row(Growth g, Pos at, int radius, int y, boolean wide, int height, boolean flip) {
            // The two layers at the top have no edge.
            boolean top = y == height - 1 || y == height - 2;
            int end = wide ? radius + 1 : radius;
            for (int dx = -radius; dx <= end; dx++) {
                for (int dz = -radius; dz <= end; dz++) {
                    int x = Math.abs(dx);
                    int z = Math.abs(dz);
                    if (top && (x == radius || z == radius)) {
                        continue;
                    }
                    int less = g.random.nextFloat() <= this.holes ? 1 : 0;
                    if (x + z <= most(dx, dz, radius, top, flip) - less) {
                        g.leaf(at.add(dx, y, dz));
                    }
                }
            }
        }

        /** Logs among the leaves, where a crown is wide enough to need them. */
        private void boughs(Growth g, Pos at, int radius, boolean wide, boolean flip) {
            int end = wide ? radius + 1 : radius;
            for (int dx = -radius; dx <= end; dx++) {
                for (int dz = -radius; dz <= end; dz++) {
                    int x = Math.abs(dx);
                    int z = Math.abs(dz);
                    if (x + z <= most(dx, dz, radius, false, flip) - 2 && (z == 0 && radius - x >= 4 || x == 0 && radius - z >= 4)) {
                        Pos p = at.add(dx, 0, dz);
                        State leaf = g.tree.foliage.get(g.r, g.random, p);
                        if (g.r.get(p) == leaf) {
                            g.put(g.leaves, p, g.tree.logs.get(g.r, g.random, p).with("axis", z == 0 ? "x" : "z"));
                        }
                    }
                }
            }
        }

        @Override
        boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide) {
            throw new IllegalStateException();
        }
    }
}
