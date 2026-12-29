package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

/** Columns that stand close together and get lower outwards, as the Nether's basalt. */
final class Columns extends Feature {
    private final Chooser block;
    private final Test through;
    private final Test replace;
    private final BlockSet never;
    /** How far out columns start and how many; null when they are picked by chance, as before 26.3. */
    private final Numbers.Whole reach;
    private final Numbers.Whole count;
    private final Numbers.Whole width;
    private final Numbers.Whole height;

    private Columns(Chooser block, Test through, Test replace, BlockSet never, Numbers.Whole reach, Numbers.Whole count, Numbers.Whole width,
            Numbers.Whole height) {
        this.block = block;
        this.through = through;
        this.replace = replace;
        this.never = never;
        this.reach = reach;
        this.count = count;
        this.width = width;
        this.height = height;
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("stepped_column_cluster")) {
            return new Columns(Chooser.read(o.get("block"), f), Test.read(o.get("continue_through"), f), Test.read(o.get("can_replace"), f),
                    Caves.blocks(o.get("cannot_place_on"), f), Numbers.whole(o.get("cluster_reach")), Numbers.whole(o.get("column_count")),
                    Numbers.whole(o.get("column_reach")), Numbers.whole(o.get("height")));
        }
        if (type.equals("basalt_columns")) {
            final State basalt = State.of("minecraft:basalt");
            Test same = new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    return r.get(x, y, z).block.equals(basalt.block);
                }
            };
            Test airOrSea = new Test() {
                @Override
                public boolean test(Region r, int x, int y, int z) {
                    State s = r.get(x, y, z);
                    return s.air || s.lava && y <= r.seaLevel;
                }
            };
            return new Columns(Chooser.of(basalt), same, airOrSea, f.blocks.blocks("cannot_place_basalt_pillar_on"), null, null,
                    Numbers.whole(o.get("reach")), Numbers.whole(o.get("height")));
        }
        return null;
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        if (!this.stands(r, at)) {
            return false;
        }
        int tall = this.height.pick(random);
        boolean dense = this.reach == null && random.nextFloat() < 0.9F;
        int out = Math.min(tall, this.reach != null ? this.reach.pick(random) : dense ? 5 : 8);
        int n = this.count != null ? this.count.pick(random) : dense ? 50 : 15;
        boolean any = false;
        for (int i = 0; i < n; i++) {
            int x = at.x - out + random.nextInt(out * 2 + 1);
            // The height has a range too, of one.
            int y = at.y + random.nextInt(1);
            Pos p = new Pos(x, y, at.z - out + random.nextInt(out * 2 + 1));
            int up = tall - p.blocks(at);
            if (up >= 0) {
                any |= this.column(r, random, p, up, this.width.pick(random));
            }
        }
        return any;
    }

    /** One column and the lower ones around it. */
    private boolean column(Region r, Rng random, Pos center, int tall, int reach) {
        boolean any = false;
        for (int dz = -reach; dz <= reach; dz++) {
            for (int dx = -reach; dx <= reach; dx++) {
                int out = Math.abs(dx) + Math.abs(dz);
                Pos p = center.add(dx, 0, dz);
                p = this.replace.test(r, p) ? this.ground(r, p, out) : this.air(r, p, out);
                if (p == null) {
                    continue;
                }
                for (int left = tall - out / 2; left >= 0; left--) {
                    if (this.replace.test(r, p)) {
                        r.set(p, this.block.get(r, random, p));
                        any = true;
                    } else if (!this.through.test(r, p)) {
                        break;
                    }
                    p = p.up();
                }
            }
        }
        return any;
    }

    private Pos ground(Region r, Pos p, int steps) {
        for (int i = 0; i < steps && p.y > r.minY + 1; i++) {
            if (this.stands(r, p)) {
                return p;
            }
            p = p.down();
        }
        return null;
    }

    private Pos air(Region r, Pos p, int steps) {
        for (int i = 0; i < steps && p.y <= r.maxY(); i++) {
            State s = r.get(p);
            if (this.never.has(s)) {
                return null;
            }
            if (s.air) {
                return p;
            }
            p = p.up();
        }
        return null;
    }

    private boolean stands(Region r, Pos p) {
        if (!this.replace.test(r, p)) {
            return false;
        }
        State below = r.get(p.down());
        return !below.air && !this.never.has(below);
    }
}
