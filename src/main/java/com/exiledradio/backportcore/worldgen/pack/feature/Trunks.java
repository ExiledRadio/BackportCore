package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** The trunks with a shape of their own: dark oak, cherry, mangrove and the big round oak. */
final class Trunks {

    private Trunks() {
    }

    static Trunk read(String type, JsonObject o, Features f) {
        if (type.equals("dark_oak_trunk_placer")) {
            return darkOak(o, f);
        }
        if (type.equals("cherry_trunk_placer")) {
            return new Cherry(o, f);
        }
        if (type.equals("upwards_branching_trunk_placer")) {
            return new Branching(o, f);
        }
        return type.equals("fancy_trunk_placer") ? new Round(o, f) : null;
    }

    private static Trunk darkOak(JsonObject o, Features f) {
        return new Trunk(o, f) {
            @Override
            void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns) {
                wideGround(g, at);
                int lean = Dir.randomAround(g.random);
                int bend = height - g.random.nextInt(4);
                int steps = 2 - g.random.nextInt(3);
                Pos p = at;
                for (int y = 0; y < height; y++) {
                    if (y >= bend && steps > 0) {
                        p = p.to(lean);
                        steps--;
                    }
                    Pos q = p.up(y);
                    State s = g.r.get(q);
                    if (s.air || g.r.in(s, "leaves")) {
                        g.log(q);
                        g.log(q.add(1, 0, 0));
                        g.log(q.add(0, 0, 1));
                        g.log(q.add(1, 0, 1));
                    }
                }
                crowns.add(new Growth.Crown(p.up(height - 1), 0, 2));
                for (int dx = -1; dx <= 2; dx++) {
                    for (int dz = -1; dz <= 2; dz++) {
                        if ((dx < 0 || dx > 1 || dz < 0 || dz > 1) && g.random.nextInt(3) == 0) {
                            Pos side = at.add(dx, height - 1, dz);
                            int length = g.random.nextInt(3) + 2;
                            for (int i = 1; i <= length; i++) {
                                g.log(side.down(i));
                            }
                            crowns.add(new Growth.Crown(side));
                        }
                    }
                }
            }
        };
    }

    /** Up to two branches that reach out and then up, opposite each other, and at times a third straight up. */
    private static final class Cherry extends Trunk {
        private final Numbers.Whole counts;
        private final Numbers.Whole lengths;
        private final Numbers.Whole ends;
        private final int startMin;
        private final int startMax;

        Cherry(JsonObject o, Features f) {
            super(o, f);
            this.counts = Numbers.whole(o.get("branch_count"));
            this.lengths = Numbers.whole(o.get("branch_horizontal_length"));
            this.ends = Numbers.whole(o.get("branch_end_offset_from_top"));
            JsonObject start = o.getAsJsonObject("branch_start_offset_from_top");
            start = start.has("value") ? start.getAsJsonObject("value") : start;
            this.startMin = start.get("min_inclusive").getAsInt();
            this.startMax = start.get("max_inclusive").getAsInt();
        }

        @Override
        void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns) {
            g.ground(at.down());
            int first = Math.max(0, height - 1 + g.random.between(this.startMin, this.startMax));
            int second = Math.max(0, height - 1 + g.random.between(this.startMin, this.startMax - 1));
            if (second >= first) {
                second++;
            }
            int count = this.counts.pick(g.random);
            int trunk = count == 3 ? height : count == 2 ? Math.max(first, second) + 1 : first + 1;
            for (int y = 0; y < trunk; y++) {
                g.log(at.up(y));
            }
            if (count == 3) {
                crowns.add(new Growth.Crown(at.up(trunk)));
            }
            int dir = Dir.randomAround(g.random);
            crowns.add(this.branch(g, height, at, dir, first, first < trunk - 1));
            if (count >= 2) {
                crowns.add(this.branch(g, height, at, Dir.back(dir), second, second < trunk - 1));
            }
        }

        private Growth.Crown branch(Growth g, int height, Pos at, int dir, int start, boolean trunkGoesOn) {
            int end = height - 1 + this.ends.pick(g.random);
            boolean further = trunkGoesOn || end < start;
            Pos to = at.to(dir, this.lengths.pick(g.random) + (further ? 1 : 0)).up(end);
            String axis = Dir.axis(dir);
            Pos p = at.up(start);
            for (int i = 0; i < (further ? 2 : 1); i++) {
                p = p.to(dir);
                g.log(p, axis);
            }
            int upright = to.y > p.y ? Dir.UP : Dir.DOWN;
            for (int left = p.blocks(to); left != 0; left = p.blocks(to)) {
                boolean climbs = g.random.nextFloat() < (float) Math.abs(to.y - p.y) / (float) left;
                p = p.to(climbs ? upright : dir);
                g.log(p, climbs ? null : axis);
            }
            return new Growth.Crown(to.up());
        }
    }

    /** A mangrove's: thin branches anywhere along the trunk, each going up as it goes out. */
    private static final class Branching extends Trunk {
        private final Numbers.Whole steps;
        private final Numbers.Whole lengths;
        private final float chance;
        private final BlockSet through;

        Branching(JsonObject o, Features f) {
            super(o, f);
            this.steps = Numbers.whole(o.get("extra_branch_steps"));
            this.lengths = Numbers.whole(o.get("extra_branch_length"));
            this.chance = o.get("place_branch_per_log_probability").getAsFloat();
            this.through = new BlockSet(f.blocks.list(o.get("can_grow_through")));
        }

        @Override
        boolean takes(State s) {
            return super.takes(s) || this.through.has(s);
        }

        @Override
        void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns) {
            for (int y = 0; y < height; y++) {
                Pos p = at.up(y);
                if (g.log(p) && y < height - 1 && g.random.nextFloat() < this.chance) {
                    int dir = Dir.randomAround(g.random);
                    int length = this.lengths.pick(g.random);
                    int from = Math.max(0, length - this.lengths.pick(g.random) - 1);
                    this.branch(g, height, p, dir, from, this.steps.pick(g.random), crowns);
                }
            }
            if (height > 0) {
                crowns.add(new Growth.Crown(at.up(height)));
            }
        }

        private void branch(Growth g, int height, Pos at, int dir, int from, int steps, List<Growth.Crown> crowns) {
            int top = from;
            Pos p = at;
            for (int i = from; i < height && steps > 0; i++, steps--) {
                if (i >= 1) {
                    p = p.to(dir);
                    top = g.log(p.up(i)) ? i + 1 : i;
                    crowns.add(new Growth.Crown(p.up(i)));
                }
            }
            if (top > 1) {
                crowns.add(new Growth.Crown(p.up(top)));
                crowns.add(new Growth.Crown(p.up(top - 2)));
            }
        }
    }

    /** The old big oak: limbs from the trunk to leaves scattered over a ball. */
    private static final class Round extends Trunk {
        Round(JsonObject o, Features f) {
            super(o, f);
        }

        @Override
        void grow(Growth g, int tall, Pos at, List<Growth.Crown> crowns) {
            int height = tall + 2;
            int trunk = ModernMath.floor((double) height * 0.618);
            g.ground(at.down());
            List<Pos> ends = new ArrayList<Pos>();
            List<Pos> joints = new ArrayList<Pos>();
            ends.add(at.up(height - 5));
            joints.add(at.up(trunk));
            for (int y = height - 5; y >= 0; y--) {
                float wide = wide(height, y);
                if (wide >= 0.0F) {
                    this.end(g, at, trunk, y, wide, ends, joints);
                }
            }
            this.limb(g, at, at.up(trunk), true);
            for (int i = 0; i < ends.size(); i++) {
                Pos from = joints.get(i);
                if (!from.equals(ends.get(i)) && high(height, from.y - at.y)) {
                    this.limb(g, from, ends.get(i), true);
                }
            }
            for (int i = 0; i < ends.size(); i++) {
                if (high(height, joints.get(i).y - at.y)) {
                    crowns.add(new Growth.Crown(ends.get(i)));
                }
            }
        }

        /** Looks for one more place for leaves that a limb can get to. */
        private void end(Growth g, Pos at, int trunk, int y, float wide, List<Pos> ends, List<Pos> joints) {
            double out = (double) wide * ((double) g.random.nextFloat() + 0.328);
            double angle = (double) (g.random.nextFloat() * 2.0F) * Math.PI;
            Pos end = at.add(ModernMath.floor(out * Math.sin(angle) + 0.5), y - 1, ModernMath.floor(out * Math.cos(angle) + 0.5));
            if (!this.clear(g, end, end.up(5))) {
                return;
            }
            int dx = at.x - end.x;
            int dz = at.z - end.z;
            double joint = (double) end.y - Math.sqrt((double) (dx * dx + dz * dz)) * 0.381;
            Pos from = at.at(joint > (double) (at.y + trunk) ? at.y + trunk : (int) joint);
            if (this.clear(g, from, end)) {
                ends.add(end);
                joints.add(from);
            }
        }

        /** Limbs too close to the ground are left out. */
        private static boolean high(int height, int y) {
            return (double) y >= (double) height * 0.2;
        }

        /** How far the leaves reach at a height, or less than 0 for none. */
        private static float wide(int height, int y) {
            if ((float) y < (float) height * 0.3F) {
                return -1.0F;
            }
            float radius = (float) height / 2.0F;
            float off = radius - (float) y;
            if (off == 0.0F) {
                return radius * 0.5F;
            }
            return Math.abs(off) >= radius ? 0.0F : ModernMath.sqrt(radius * radius - off * off) * 0.5F;
        }

        private boolean clear(Growth g, Pos from, Pos to) {
            return from.equals(to) || this.limb(g, from, to, false);
        }

        /** Goes from one place to another, putting logs or only looking whether they could be put. */
        private boolean limb(Growth g, Pos from, Pos to, boolean put) {
            int dx = to.x - from.x;
            int dy = to.y - from.y;
            int dz = to.z - from.z;
            int steps = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
            float sx = (float) dx / (float) steps;
            float sy = (float) dy / (float) steps;
            float sz = (float) dz / (float) steps;
            for (int i = 0; i <= steps; i++) {
                int x = ModernMath.floor(0.5F + (float) i * sx);
                int y = ModernMath.floor(0.5F + (float) i * sy);
                int z = ModernMath.floor(0.5F + (float) i * sz);
                Pos p = from.add(x, y, z);
                if (put) {
                    int ax = Math.abs(x);
                    int az = Math.abs(z);
                    g.log(p, ax == 0 && az == 0 ? "y" : ax >= az ? "x" : "z");
                } else if (!this.passes(g.r.get(p))) {
                    return false;
                }
            }
            return true;
        }
    }
}
