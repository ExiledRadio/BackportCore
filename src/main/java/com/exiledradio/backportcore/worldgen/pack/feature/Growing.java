package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Features that grow tall: trees and fallen ones, huge mushrooms and fungi, bamboo. */
final class Growing {

    private Growing() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("tree")) {
            return new Tree(o, f);
        }
        if (type.equals("fallen_tree")) {
            return new Fallen(o, f);
        }
        if (type.equals("huge_brown_mushroom") || type.equals("huge_red_mushroom")) {
            return new Mushroom(type.equals("huge_red_mushroom"), o, f);
        }
        if (type.equals("huge_fungus")) {
            return new Fungus(o, f);
        }
        return type.equals("bamboo") ? bamboo(o, f) : null;
    }

    /** A stump, and most of the time the rest of the tree a step or two away from it. */
    private static final class Fallen extends Feature {
        private final Chooser logs;
        private final Numbers.Whole lengths;
        private final List<Decoration> onStump;
        private final List<Decoration> onLog;
        private final BlockSet open;

        Fallen(JsonObject o, Features f) {
            this.logs = Chooser.read(o.get("trunk_provider"), f);
            this.lengths = Numbers.whole(o.get("log_length"));
            this.onStump = Decoration.list(o.get("stump_decorators"), f, false);
            this.onLog = Decoration.list(o.get("log_decorators"), f, false);
            this.open = f.blocks.blocks("replaceable_by_trees");
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            this.log(r, random, at, null);
            this.decorate(r, random, Collections.singleton(at), this.onStump);
            int dir = Dir.randomAround(random);
            int length = this.lengths.pick(random) - 2;
            Pos start = this.lie(r, at.to(dir, 2 + random.nextInt(2)));
            if (this.fits(r, start, dir, length)) {
                Set<Pos> logs = new HashSet<Pos>();
                for (int i = 0; i < length; i++) {
                    Pos p = start.to(dir, i);
                    this.log(r, random, p, Dir.axis(dir));
                    logs.add(p);
                }
                this.decorate(r, random, logs, this.onLog);
            }
            return true;
        }

        private void log(Region r, Rng random, Pos p, String axis) {
            State s = this.logs.get(r, random, p);
            r.set(p, axis == null ? s : s.with("axis", axis));
            r.markAbove(p);
        }

        private void decorate(Region r, Rng random, Set<Pos> logs, List<Decoration> decorations) {
            if (!decorations.isEmpty()) {
                Set<Pos> none = Collections.emptySet();
                Decoration.Place place = new Decoration.Place(r, random, none, logs, none, new HashSet<Pos>());
                for (Decoration d : decorations) {
                    d.place(place);
                }
            }
        }

        private boolean open(Region r, Pos p) {
            State s = r.get(p);
            return s.air || this.open.has(s);
        }

        private boolean grounded(Region r, Pos p) {
            return r.get(p.down()).sturdy(Dir.UP);
        }

        /** The ground from one block above to four below, or five below when there is none. */
        private Pos lie(Region r, Pos p) {
            for (int dy = 1; dy >= -4; dy--) {
                if (this.open(r, p.up(dy)) && this.grounded(r, p.up(dy))) {
                    return p.up(dy);
                }
            }
            return p.down(5);
        }

        private boolean fits(Region r, Pos start, int dir, int length) {
            int gap = 0;
            for (int i = 0; i < length; i++) {
                Pos p = start.to(dir, i);
                if (!this.open(r, p)) {
                    return false;
                }
                gap = this.grounded(r, p) ? 0 : gap + 1;
                if (gap > 2) {
                    return false;
                }
            }
            return true;
        }
    }

    private static Feature bamboo(JsonObject o, Features f) {
        final float podzol = o.get("probability").getAsFloat();
        final BlockSet soil = f.blocks.blocks("beneath_bamboo_podzol_replaceable");
        final State stalk = State.of("minecraft:bamboo").with("age", "1");
        final State leafy = stalk.with("leaves", "large");
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                if (!r.empty(at)) {
                    return false;
                }
                if (!Survival.can(r, State.of("minecraft:bamboo"), at)) {
                    return true;
                }
                int height = random.nextInt(12) + 5;
                if (random.nextFloat() < podzol) {
                    this.ground(r, at, random.nextInt(4) + 1);
                }
                int n = 0;
                while (n < height && r.empty(at.up(n))) {
                    r.set(at.up(n), stalk);
                    n++;
                }
                if (n >= 3) {
                    r.set(at.up(n), leafy.with("stage", "1"));
                    r.set(at.up(n - 1), leafy);
                    r.set(at.up(n - 2), stalk.with("leaves", "small"));
                }
                return true;
            }

            private void ground(Region r, Pos at, int n) {
                for (int dx = -n; dx <= n; dx++) {
                    for (int dz = -n; dz <= n; dz++) {
                        if (dx * dx + dz * dz <= n * n) {
                            Pos p = new Pos(at.x + dx, r.top(Heightmap.WORLD_SURFACE, at.x + dx, at.z + dz) - 1, at.z + dz);
                            if (soil.has(r.get(p))) {
                                r.set(p, State.of("minecraft:podzol"));
                            }
                        }
                    }
                }
            }
        };
    }
}
