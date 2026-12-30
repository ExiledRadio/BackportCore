package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.List;

/** How a tree's trunk and branches grow: a {@code trunk_placer} of a pack. The bigger ones are in {@link Trunks}. */
abstract class Trunk {
    private final int base;
    private final int more;
    private final int evenMore;
    private final BlockSet open;
    private final BlockSet logs;

    Trunk(JsonObject o, Features f) {
        this.base = o.get("base_height").getAsInt();
        this.more = o.get("height_rand_a").getAsInt();
        this.evenMore = o.get("height_rand_b").getAsInt();
        this.open = f.blocks.blocks("replaceable_by_trees");
        this.logs = f.blocks.blocks("logs");
    }

    final int height(Rng random) {
        return this.base + random.nextInt(this.more + 1) + random.nextInt(this.evenMore + 1);
    }

    /** Whether a log may replace a block. */
    boolean takes(State s) {
        return s.air || this.open.has(s);
    }

    /** Whether a block is no obstacle: a log may replace it or it is one. */
    final boolean passes(State s) {
        return this.takes(s) || this.logs.has(s);
    }

    /** @param crowns gets every place leaves go around */
    abstract void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns);

    static Trunk read(JsonObject o, Features f) {
        String type = Features.type(o);
        if (type.equals("straight_trunk_placer")) {
            return straight(o, f);
        }
        if (type.equals("giant_trunk_placer")) {
            return new Giant(o, f);
        }
        if (type.equals("mega_jungle_trunk_placer")) {
            return jungle(o, f);
        }
        if (type.equals("forking_trunk_placer")) {
            return forking(o, f);
        }
        if (type.equals("bending_trunk_placer")) {
            return bending(o, f);
        }
        if (type.equals("poplar_trunk_placer")) {
            return poplar(o, f);
        }
        Trunk out = Trunks.read(type, o, f);
        if (out == null) {
            throw new IllegalArgumentException("no such trunk placer: " + type);
        }
        return out;
    }

    private static Trunk straight(JsonObject o, Features f) {
        final Numbers.Whole widths = o.has("trunk_width") ? Numbers.whole(o.get("trunk_width")) : Numbers.constant(1);
        return new Trunk(o, f) {
            @Override
            void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns) {
                int width = widths.pick(g.random);
                int back = (width - 1) / 2;
                Pos corner = at.add(-back, 0, -back);
                this.square(g, corner.down(), width, true);
                for (int y = 0; y < height; y++) {
                    this.square(g, corner.up(y), width, false);
                }
                crowns.add(new Growth.Crown(corner.up(height), 0, width));
            }

            private void square(Growth g, Pos corner, int width, boolean ground) {
                for (int dz = 0; dz < width; dz++) {
                    for (int dx = 0; dx < width; dx++) {
                        if (ground) {
                            g.ground(corner.add(dx, 0, dz));
                        } else {
                            g.log(corner.add(dx, 0, dz));
                        }
                    }
                }
            }
        };
    }

    /** The ground under a trunk of two by two. */
    static void wideGround(Growth g, Pos at) {
        Pos below = at.down();
        g.ground(below);
        g.ground(below.add(1, 0, 0));
        g.ground(below.add(0, 0, 1));
        g.ground(below.add(1, 0, 1));
    }

    /** Two blocks wide both ways. */
    private static class Giant extends Trunk {
        Giant(JsonObject o, Features f) {
            super(o, f);
        }

        @Override
        void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns) {
            wideGround(g, at);
            for (int y = 0; y < height; y++) {
                g.log(at.add(0, y, 0));
                if (y < height - 1) {
                    g.log(at.add(1, y, 0));
                    g.log(at.add(1, y, 1));
                    g.log(at.add(0, y, 1));
                }
            }
            crowns.add(new Growth.Crown(at.up(height), 0, 2));
        }
    }

    private static Trunk jungle(JsonObject o, Features f) {
        return new Giant(o, f) {
            @Override
            void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns) {
                super.grow(g, height, at, crowns);
                for (int y = height - 2 - g.random.nextInt(4); y > height / 2; y -= 2 + g.random.nextInt(4)) {
                    float angle = g.random.nextFloat() * (float) (Math.PI * 2.0);
                    int dx = 0;
                    int dz = 0;
                    for (int i = 0; i < 5; i++) {
                        dx = (int) (1.5F + ModernMath.cos((double) angle) * (float) i);
                        dz = (int) (1.5F + ModernMath.sin((double) angle) * (float) i);
                        g.log(at.add(dx, y - 3 + i / 2, dz));
                    }
                    crowns.add(new Growth.Crown(at.add(dx, y, dz), -2, 1));
                }
            }
        };
    }

    private static Trunk forking(JsonObject o, Features f) {
        return new Trunk(o, f) {
            @Override
            void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns) {
                g.ground(at.down());
                int lean = Dir.randomAround(g.random);
                int bend = height - g.random.nextInt(4) - 1;
                int steps = 3 - g.random.nextInt(3);
                Pos p = at;
                int top = -1;
                for (int y = 0; y < height; y++) {
                    if (y >= bend && steps > 0) {
                        p = p.to(lean);
                        steps--;
                    }
                    if (g.log(p.up(y))) {
                        top = y + 1;
                    }
                }
                if (top >= 0) {
                    crowns.add(new Growth.Crown(p.up(top), 1, 1));
                }
                int other = Dir.randomAround(g.random);
                if (other != lean) {
                    this.branch(g, height, at, bend, other, crowns);
                }
            }

            private void branch(Growth g, int height, Pos at, int bend, int dir, List<Growth.Crown> crowns) {
                int from = bend - g.random.nextInt(2) - 1;
                int steps = 1 + g.random.nextInt(3);
                Pos p = at;
                int top = -1;
                for (int y = from; y < height && steps > 0; y++, steps--) {
                    if (y >= 1) {
                        p = p.to(dir);
                        if (g.log(p.up(y))) {
                            top = y + 1;
                        }
                    }
                }
                if (top >= 0) {
                    crowns.add(new Growth.Crown(p.up(top)));
                }
            }
        };
    }

    /** An azalea's: leans over near its top and goes on sideways. */
    private static Trunk bending(JsonObject o, Features f) {
        final int bare = Tree.number(o, "min_height_for_leaves", 1);
        final Numbers.Whole lengths = Numbers.whole(o.get("bend_length"));
        return new Trunk(o, f) {
            @Override
            void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns) {
                int dir = Dir.randomAround(g.random);
                g.ground(at.down());
                Pos p = at;
                for (int y = 0; y < height; y++) {
                    if (y + 1 >= height - 1 + g.random.nextInt(2)) {
                        p = p.to(dir);
                    }
                    g.log(p);
                    if (y >= bare) {
                        crowns.add(new Growth.Crown(p));
                    }
                    p = p.up();
                }
                int length = lengths.pick(g.random);
                for (int i = 0; i <= length; i++) {
                    g.log(p);
                    crowns.add(new Growth.Crown(p));
                    p = p.to(dir);
                }
            }
        };
    }

    private static Trunk poplar(JsonObject o, Features f) {
        final Numbers.Whole above = Numbers.whole(o.get("trunk_height_above_branches"));
        final Numbers.Whole amounts = Numbers.whole(o.get("branch_amount"));
        return new Trunk(o, f) {
            @Override
            void grow(Growth g, int height, Pos at, List<Growth.Crown> crowns) {
                g.ground(at.down());
                int crown = height - above.pick(g.random);
                for (int y = 0; y < height; y++) {
                    Pos p = at.up(y);
                    g.log(p);
                    // Drawn for every block of the trunk, used for one.
                    int[] dirs = Decoration.shuffledDirs(g.random);
                    if (y == crown - 1) {
                        int left = amounts.pick(g.random);
                        for (int i = 0; i < 6 && left > 0; i++) {
                            if (Dir.flat(dirs[i])) {
                                g.log(p.to(dirs[i]), Dir.axis(dirs[i]));
                                left--;
                            }
                        }
                    }
                }
                crowns.add(new Growth.Crown(at.up(crown)));
            }
        };
    }
}
