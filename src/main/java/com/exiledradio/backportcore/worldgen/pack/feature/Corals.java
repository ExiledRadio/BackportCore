package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Corals in three shapes. Today each is told what to build of; before 26.3 they had no settings, drew one kind of coral
 * for the whole and decorated every block themselves, which {@link Block} does.
 */
abstract class Corals extends Feature {
    private static final State PICKLE = State.of("minecraft:sea_pickle");

    /** The feature that places one block of it, or null to draw a coral. */
    private final Part part;
    private final Features features;

    private Corals(JsonObject o, Features f) {
        this.part = o.has("feature") ? part(f.placed(o.get("feature"))) : null;
        this.features = f;
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("coral_claw")) {
            return new Claw(o, f);
        }
        if (type.equals("coral_tree")) {
            return new Tree(o, f);
        }
        if (type.equals("coral_mushroom")) {
            return new Mushroom(o, f);
        }
        return null;
    }

    /** Places one block of a coral. */
    private interface Part {
        boolean put(Region r, Rng random, Pos p);
    }

    private static Part part(final Placed placed) {
        return new Part() {
            @Override
            public boolean put(Region r, Rng random, Pos p) {
                return placed.place(r, random, p);
            }
        };
    }

    abstract boolean build(Region r, Rng random, Pos at, Part part);

    @Override
    public final boolean place(Region r, Rng random, Pos at) {
        if (this.part != null) {
            return this.build(r, random, at, this.part);
        }
        State coral = pick(this.features, "coral_blocks", random);
        return coral != null && this.build(r, random, at, new Block(this.features, coral));
    }

    /** One of a tag's blocks, or null when it has none. */
    private static State pick(Features f, String tag, Rng random) {
        List<String> all = new ArrayList<String>(f.blocks.get(tag));
        return all.isEmpty() ? null : State.of(all.get(random.nextInt(all.size())));
    }

    /** A coral block with what grows on it. */
    private static final class Block implements Part {
        private final Features features;
        private final State coral;

        Block(Features features, State coral) {
            this.features = features;
            this.coral = coral;
        }

        @Override
        public boolean put(Region r, Rng random, Pos p) {
            State here = r.get(p);
            Pos up = p.up();
            if (!here.water && !r.in(here, "corals") || !r.get(up).water) {
                return false;
            }
            r.set(p, this.coral);
            if (random.nextFloat() < 0.25F) {
                State s = pick(this.features, "corals", random);
                if (s != null) {
                    r.set(up, s);
                }
            } else if (random.nextFloat() < 0.05F) {
                r.set(up, PICKLE.with("pickles", String.valueOf(random.nextInt(4) + 1)));
            }
            for (int dir : Dir.AROUND) {
                if (random.nextFloat() < 0.2F && r.get(p.to(dir)).water) {
                    State s = pick(this.features, "wall_corals", random);
                    if (s != null) {
                        r.set(p.to(dir), s.with("facing", Dir.name(dir)));
                    }
                }
            }
            return true;
        }
    }

    /** Numbers in the order today's game shuffles them into. */
    static List<Integer> shuffled(Rng random, Integer... all) {
        List<Integer> out = new ArrayList<Integer>(Arrays.asList(all));
        for (int i = out.size(); i > 1; i--) {
            Collections.swap(out, i - 1, random.nextInt(i));
        }
        return out;
    }

    private static final class Claw extends Corals {
        Claw(JsonObject o, Features f) {
            super(o, f);
        }

        @Override
        boolean build(Region r, Rng random, Pos at, Part part) {
            if (!part.put(r, random, at)) {
                return false;
            }
            int ahead = Dir.randomAround(random);
            int fingers = random.nextInt(2) + 2;
            for (int dir : shuffled(random, ahead, Dir.right(ahead), Dir.left(ahead)).subList(0, fingers)) {
                int out = random.nextInt(2) + 1;
                Pos p = at.to(dir);
                int way = ahead;
                int length;
                if (dir == ahead) {
                    length = random.nextInt(3) + 2;
                } else {
                    p = p.up();
                    way = random.nextInt(2) == 0 ? dir : Dir.UP;
                    length = random.nextInt(3) + 3;
                }
                for (int i = 0; i < out && part.put(r, random, p); i++) {
                    p = p.to(way);
                }
                p = p.to(Dir.back(way)).up();
                for (int i = 0; i < length; i++) {
                    p = p.to(ahead);
                    if (!part.put(r, random, p)) {
                        break;
                    }
                    if (random.nextFloat() < 0.25F) {
                        p = p.up();
                    }
                }
            }
            return true;
        }
    }

    private static final class Tree extends Corals {
        Tree(JsonObject o, Features f) {
            super(o, f);
        }

        @Override
        boolean build(Region r, Rng random, Pos at, Part part) {
            int trunk = random.nextInt(3) + 1;
            Pos top = at;
            for (int i = 0; i < trunk; i++) {
                if (!part.put(r, random, top)) {
                    return true;
                }
                top = top.up();
            }
            int branches = random.nextInt(3) + 2;
            for (int dir : shuffled(random, Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST).subList(0, branches)) {
                Pos p = top.to(dir);
                int height = random.nextInt(5) + 2;
                int straight = 0;
                for (int i = 0; i < height && part.put(r, random, p); i++) {
                    straight++;
                    p = p.up();
                    if (i == 0 || straight >= 2 && random.nextFloat() < 0.25F) {
                        p = p.to(dir);
                        straight = 0;
                    }
                }
            }
            return true;
        }
    }

    /** The faces of a box without its edges, a tenth of them missing; gone since 26.3, which has a placement for it. */
    private static final class Mushroom extends Corals {
        Mushroom(JsonObject o, Features f) {
            super(o, f);
        }

        @Override
        boolean build(Region r, Rng random, Pos at, Part part) {
            int high = random.nextInt(3) + 3;
            int wide = random.nextInt(3) + 3;
            int deep = random.nextInt(3) + 3;
            int sink = random.nextInt(3) + 1;
            for (int x = 0; x <= wide; x++) {
                for (int y = 0; y <= high; y++) {
                    for (int z = 0; z <= deep; z++) {
                        int faces = (x == 0 || x == wide ? 1 : 0) + (y == 0 || y == high ? 1 : 0) + (z == 0 || z == deep ? 1 : 0);
                        if (faces == 1 && !(random.nextFloat() < 0.1F)) {
                            part.put(r, random, at.add(x, y - sink, z));
                        }
                    }
                }
            }
            return true;
        }
    }
}
