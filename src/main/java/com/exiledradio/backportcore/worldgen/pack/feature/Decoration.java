package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * What hangs on a tree or lies around it: a {@code tree_decorator} of a pack. The ones for leaves and logs are here,
 * those for the ground and the nests and mushrooms in {@link Decorations}.
 */
abstract class Decoration {
    private static final Comparator<Pos> BY_HEIGHT = new Comparator<Pos>() {
        @Override
        public int compare(Pos a, Pos b) {
            return a.y < b.y ? -1 : a.y == b.y ? 0 : 1;
        }
    };
    private static final State VINE = State.of("minecraft:vine");
    private static final State MOSS = State.of("minecraft:pale_hanging_moss").with("tip", "false");
    private static final State MOSS_END = MOSS.with("tip", "true");
    /** The sides vines grow on, in their order. */
    private static final int[] SIDES = {Dir.WEST, Dir.EAST, Dir.NORTH, Dir.SOUTH};

    /** A tree to decorate, its blocks from the lowest to the highest. */
    static final class Place {
        final Region r;
        final Rng random;
        final List<Pos> roots;
        final List<Pos> logs;
        final List<Pos> leaves;
        private final Set<Pos> extras;

        Place(Region r, Rng random, Collection<Pos> roots, Collection<Pos> logs, Collection<Pos> leaves, Set<Pos> extras) {
            this.r = r;
            this.random = random;
            this.roots = sorted(roots);
            this.logs = sorted(logs);
            this.leaves = sorted(leaves);
            this.extras = extras;
        }

        private static List<Pos> sorted(Collection<Pos> some) {
            List<Pos> out = new ArrayList<Pos>(some);
            Collections.sort(out, BY_HEIGHT);
            return out;
        }

        void set(Pos p, State s) {
            this.extras.add(p);
            this.r.set(p.x, p.y, p.z, s, false);
        }

        boolean air(Pos p) {
            return this.r.empty(p);
        }

        /** The blocks the tree stands on the ground with, and all others of their kind. */
        List<Pos> foot() {
            if (this.roots.isEmpty()) {
                return this.logs;
            }
            if (this.logs.isEmpty() || this.roots.get(0).y != this.logs.get(0).y) {
                return this.roots;
            }
            List<Pos> both = new ArrayList<Pos>(this.logs);
            both.addAll(this.roots);
            return both;
        }
    }

    abstract void place(Place t);

    static List<Pos> shuffled(List<Pos> some, Rng random) {
        List<Pos> out = new ArrayList<Pos>(some);
        for (int i = out.size(); i > 1; i--) {
            Collections.swap(out, i - 1, random.nextInt(i));
        }
        return out;
    }

    /** All six directions in any order. */
    static int[] shuffledDirs(Rng random) {
        int[] dirs = {0, 1, 2, 3, 4, 5};
        for (int i = 6; i > 1; i--) {
            int j = random.nextInt(i);
            int was = dirs[i - 1];
            dirs[i - 1] = dirs[j];
            dirs[j] = was;
        }
        return dirs;
    }

    /** @param old whether the tree is in the words of before 26.1 */
    static List<Decoration> list(JsonElement json, Features f, boolean old) {
        List<Decoration> out = new ArrayList<Decoration>();
        if (json != null) {
            for (JsonElement e : json.getAsJsonArray()) {
                out.add(read(e.getAsJsonObject(), f, old));
            }
        }
        return out;
    }

    private static Decoration read(JsonObject o, Features f, boolean old) {
        String type = Features.type(o);
        if (type.equals("trunk_vine")) {
            return trunkVine();
        }
        if (type.equals("leave_vine")) {
            // Always a quarter before it could be told.
            return leafVine(o.has("probability") ? chance(o, "probability") : 0.25F);
        }
        if (type.equals("attached_to_leaves")) {
            return onLeaves(o, f);
        }
        if (type.equals("attached_to_logs")) {
            return onLogs(o, f);
        }
        if (type.equals("pale_moss")) {
            return moss(o, f);
        }
        Decoration out = Decorations.read(type, o, f, old);
        if (out == null) {
            throw new IllegalArgumentException("no such tree decorator: " + type);
        }
        return out;
    }

    static float chance(JsonObject o, String name) {
        return o.get(name).getAsFloat();
    }

    private static void vine(Place t, Pos p, int side) {
        t.set(p, VINE.with(Dir.name(Dir.back(side)), "true"));
    }

    private static Decoration trunkVine() {
        return new Decoration() {
            @Override
            void place(Place t) {
                for (Pos log : t.logs) {
                    for (int side : SIDES) {
                        if (t.random.nextInt(3) > 0 && t.air(log.to(side))) {
                            vine(t, log.to(side), side);
                        }
                    }
                }
            }
        };
    }

    private static Decoration leafVine(final float chance) {
        return new Decoration() {
            @Override
            void place(Place t) {
                for (Pos leaf : t.leaves) {
                    for (int side : SIDES) {
                        Pos p = leaf.to(side);
                        if (t.random.nextFloat() < chance && t.air(p)) {
                            vine(t, p, side);
                            for (int i = 1; i <= 4 && t.air(p.down(i)); i++) {
                                vine(t, p.down(i), side);
                            }
                        }
                    }
                }
            }
        };
    }

    private static int[] directions(JsonObject o) {
        int[] out = new int[o.getAsJsonArray("directions").size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = Dir.of(o.getAsJsonArray("directions").get(i).getAsString());
        }
        return out;
    }

    private static Decoration onLeaves(JsonObject o, Features f) {
        final float chance = chance(o, "probability");
        final int apart = o.get("exclusion_radius_xz").getAsInt();
        final int apartUp = o.get("exclusion_radius_y").getAsInt();
        final int space = o.get("required_empty_blocks").getAsInt();
        final Chooser block = Chooser.read(o.get("block_provider"), f);
        final int[] dirs = directions(o);
        return new Decoration() {
            @Override
            void place(Place t) {
                List<Pos> done = new ArrayList<Pos>();
                for (Pos leaf : shuffled(t.leaves, t.random)) {
                    int dir = dirs[t.random.nextInt(dirs.length)];
                    Pos p = leaf.to(dir);
                    if (!this.near(done, p) && t.random.nextFloat() < chance && this.hasSpace(t, leaf, dir)) {
                        done.add(p);
                        t.set(p, block.get(t.r, t.random, p));
                    }
                }
            }

            private boolean near(List<Pos> done, Pos p) {
                for (Pos q : done) {
                    if (Math.abs(q.x - p.x) <= apart && Math.abs(q.y - p.y) <= apartUp && Math.abs(q.z - p.z) <= apart) {
                        return true;
                    }
                }
                return false;
            }

            private boolean hasSpace(Place t, Pos leaf, int dir) {
                for (int i = 1; i <= space; i++) {
                    if (!t.air(leaf.to(dir, i))) {
                        return false;
                    }
                }
                return true;
            }
        };
    }

    private static Decoration onLogs(JsonObject o, Features f) {
        final float chance = chance(o, "probability");
        final Chooser block = Chooser.read(o.get("block_provider"), f);
        final int[] dirs = directions(o);
        return new Decoration() {
            @Override
            void place(Place t) {
                for (Pos log : shuffled(t.logs, t.random)) {
                    Pos p = log.to(dirs[t.random.nextInt(dirs.length)]);
                    if (t.random.nextFloat() <= chance && t.air(p)) {
                        t.set(p, block.get(t.r, t.random, p));
                    }
                }
            }
        };
    }

    private static Decoration moss(JsonObject o, Features f) {
        final float onLeaves = chance(o, "leaves_probability");
        final float onLogs = chance(o, "trunk_probability");
        final float onGround = chance(o, "ground_probability");
        final Feature patch = f.data.json("feature", "minecraft:pale_moss_patch") == null ? null : f.feature("minecraft:pale_moss_patch");
        return new Decoration() {
            @Override
            void place(Place t) {
                List<Pos> logs = shuffled(t.logs, t.random);
                if (logs.isEmpty()) {
                    return;
                }
                Pos lowest = Collections.min(logs, BY_HEIGHT);
                if (t.random.nextFloat() < onGround && patch != null) {
                    patch.place(t.r, t.random, lowest.up());
                }
                this.hang(t, t.logs, onLogs);
                this.hang(t, t.leaves, onLeaves);
            }

            private void hang(Place t, List<Pos> from, float chance) {
                for (Pos q : from) {
                    if (t.random.nextFloat() < chance && t.air(q.down())) {
                        Pos p = q.down();
                        while (t.air(p.down()) && t.random.nextFloat() >= 0.5F) {
                            t.set(p, MOSS);
                            p = p.down();
                        }
                        t.set(p, MOSS_END);
                    }
                }
            }
        };
    }
}
