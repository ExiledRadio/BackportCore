package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

/** Blocks in a heap: boulders, pillars, deltas of lava and lumps of basalt. */
final class Heaps {

    private Heaps() {
    }

    /** A walk over the places around one, nearest first, counted in blocks. */
    abstract static class Walk {
        /** @return false to stop */
        abstract boolean at(Pos p, int distance);

        final void around(Pos center, int rx, int ry, int rz) {
            for (int d = 0; d <= rx + ry + rz; d++) {
                int mx = Math.min(rx, d);
                for (int x = -mx; x <= mx; x++) {
                    int my = Math.min(ry, d - Math.abs(x));
                    for (int y = -my; y <= my; y++) {
                        int z = d - Math.abs(x) - Math.abs(y);
                        if (z <= rz && !(this.at(center.add(x, y, z), d) && (z == 0 || this.at(center.add(x, y, -z), d)))) {
                            return;
                        }
                    }
                }
            }
        }
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("block_blob") || type.equals("forest_rock")) {
            Test on = o.has("can_place_on") ? Test.read(o.get("can_place_on"), f) : Test.blocks(f.blocks.blocks("forest_rock_can_place_on"));
            return boulder(State.read(o.get("state")), on);
        }
        if (type.equals("single_block_pillar")) {
            Test into = o.has("can_replace") ? Test.read(o.get("can_replace"), f) : Test.ALWAYS;
            float chance = o.has("chance_to_continue") ? o.get("chance_to_continue").getAsFloat() : 1.0F;
            Placed cap = o.has("cap_feature") ? f.placed(o.get("cap_feature")) : null;
            return pillar(Chooser.read(o.get("block"), f), into, Dir.of(o.get("direction").getAsString()), chance, cap);
        }
        if (type.equals("delta_feature")) {
            return new Delta(State.read(o.get("contents")), State.read(o.get("rim")), Numbers.whole(o.get("size")), Numbers.whole(o.get("rim_size")));
        }
        if (type.equals("netherrack_replace_blobs")) {
            return blob(State.read(o.get("target")), State.read(o.get("state")), Numbers.whole(o.get("radius")));
        }
        return null;
    }

    private static Feature boulder(final State state, final Test on) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                while (at.y > r.minY + 3 && !on.test(r, at.down())) {
                    at = at.down();
                }
                if (at.y <= r.minY + 3) {
                    return false;
                }
                for (int i = 0; i < 3; i++) {
                    int rx = random.nextInt(2);
                    int ry = random.nextInt(2);
                    int rz = random.nextInt(2);
                    float radius = (float) (rx + ry + rz) * 0.333F + 0.5F;
                    for (int z = -rz; z <= rz; z++) {
                        for (int y = -ry; y <= ry; y++) {
                            for (int x = -rx; x <= rx; x++) {
                                if ((double) (x * x + y * y + z * z) <= (double) (radius * radius)) {
                                    r.set(at.add(x, y, z), state);
                                }
                            }
                        }
                    }
                    int dx = -1 + random.nextInt(2);
                    int dy = -random.nextInt(2);
                    at = at.add(dx, dy, -1 + random.nextInt(2));
                }
                return true;
            }
        };
    }

    private static Feature pillar(final Chooser block, final Test into, final int dir, final float chance, final Placed cap) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                while (into.test(r, at) && random.nextFloat() < chance && !r.outside(at.y)) {
                    r.set(at, block.get(r, random, at));
                    at = at.to(dir);
                }
                if (cap != null) {
                    cap.place(r, random, at.to(Dir.back(dir)));
                }
                return true;
            }
        };
    }

    private static Feature blob(final State target, final State state, final Numbers.Whole radius) {
        return new Feature() {
            @Override
            public boolean place(final Region r, Rng random, Pos at) {
                Pos p = at.at(Math.max(r.minY + 1, Math.min(r.maxY(), at.y)));
                while (p.y > r.minY + 1 && !r.get(p).is(target.block)) {
                    p = p.down();
                }
                if (p.y <= r.minY + 1) {
                    return false;
                }
                int rx = radius.pick(random);
                int ry = radius.pick(random);
                int rz = radius.pick(random);
                final int max = Math.max(rx, Math.max(ry, rz));
                final boolean[] any = new boolean[1];
                new Walk() {
                    @Override
                    boolean at(Pos q, int distance) {
                        if (distance > max) {
                            return false;
                        }
                        if (r.get(q).is(target.block)) {
                            r.set(q, state);
                            any[0] = true;
                        }
                        return true;
                    }
                }.around(p, rx, ry, rz);
                return any[0];
            }
        };
    }

    /** A pool of lava in the floor of the basalt deltas, with a rim on the sides away from its shift. */
    private static final class Delta extends Feature {
        private static final String[] AVOIDS = {"bedrock", "nether_bricks", "nether_brick_fence", "nether_brick_stairs", "nether_wart", "chest", "spawner"};

        private final State contents;
        private final State rim;
        private final Numbers.Whole size;
        private final Numbers.Whole rimSize;

        Delta(State contents, State rim, Numbers.Whole size, Numbers.Whole rimSize) {
            this.contents = contents;
            this.rim = rim;
            this.size = size;
            this.rimSize = rimSize;
        }

        private boolean fits(Region r, Pos p) {
            State here = r.get(p);
            if (here.is(this.contents.block)) {
                return false;
            }
            for (String block : AVOIDS) {
                if (here.block.startsWith("minecraft:") && here.block.substring(10).equals(block)) {
                    return false;
                }
            }
            for (int dir = 0; dir < 6; dir++) {
                if (r.empty(p.to(dir)) != (dir == Dir.UP)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public boolean place(final Region r, Rng random, Pos at) {
            boolean rims = random.nextDouble() < 0.9D;
            final int dx = rims ? this.rimSize.pick(random) : 0;
            final int dz = rims ? this.rimSize.pick(random) : 0;
            final boolean rimmed = dx != 0 && dz != 0;
            int rx = this.size.pick(random);
            int rz = this.size.pick(random);
            final int max = Math.max(rx, rz);
            final boolean[] any = new boolean[1];
            new Walk() {
                @Override
                boolean at(Pos p, int distance) {
                    if (distance > max) {
                        return false;
                    }
                    if (Delta.this.fits(r, p)) {
                        if (rimmed) {
                            any[0] = true;
                            r.set(p, Delta.this.rim);
                        }
                        Pos inside = p.add(dx, 0, dz);
                        if (Delta.this.fits(r, inside)) {
                            any[0] = true;
                            r.set(inside, Delta.this.contents);
                        }
                    }
                    return true;
                }
            }.around(at, rx, 0, rz);
            return any[0];
        }
    }
}
