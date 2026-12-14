package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The arching roots of a mangrove, which lift its trunk off the ground. */
final class Roots {
    private final Numbers.Whole lift;
    private final Chooser root;
    /** What may lie on top of a root, or null. */
    private final Chooser cover;
    private final float coverChance;
    private final BlockSet through;
    private final BlockSet mud;
    private final Chooser muddy;
    private final int width;
    private final int length;
    private final float skew;

    Roots(JsonObject o, Features f) {
        if (!Features.type(o).equals("mangrove_root_placer")) {
            throw new IllegalArgumentException("no such root placer: " + Features.type(o));
        }
        this.lift = Numbers.whole(o.get("trunk_offset_y"));
        this.root = Chooser.read(o.get("root_provider"), f);
        JsonObject above = o.getAsJsonObject("above_root_placement");
        this.cover = above == null ? null : Chooser.read(above.get("above_root_provider"), f);
        this.coverChance = above == null ? 0.0F : above.get("above_root_placement_chance").getAsFloat();
        JsonObject m = o.getAsJsonObject("mangrove_root_placement");
        this.through = new BlockSet(f.blocks.list(m.get("can_grow_through")));
        this.mud = new BlockSet(f.blocks.list(m.get("muddy_roots_in")));
        this.muddy = Chooser.read(m.get("muddy_roots_provider"), f);
        this.width = m.get("max_root_width").getAsInt();
        this.length = m.get("max_root_length").getAsInt();
        this.skew = m.get("random_skew_chance").getAsFloat();
    }

    Pos trunk(Pos at, Rng random) {
        return at.up(this.lift.pick(random));
    }

    /** @return false when some root finds no way to the ground; nothing is placed then */
    boolean place(Growth g, Pos at, Pos trunk) {
        for (int y = at.y; y < trunk.y; y++) {
            if (!this.takes(g, at.at(y))) {
                return false;
            }
        }
        List<Pos> all = new ArrayList<Pos>();
        all.add(trunk.down());
        for (int dir : Dir.AROUND) {
            Pos start = trunk.to(dir);
            List<Pos> one = new ArrayList<Pos>();
            if (!this.creep(g, start, dir, trunk, one, 0)) {
                return false;
            }
            all.addAll(one);
            all.add(start);
        }
        for (Pos p : all) {
            this.put(g, p);
        }
        return true;
    }

    private boolean takes(Growth g, Pos p) {
        State s = g.r.get(p);
        return g.tree.open(s) || this.through.has(s);
    }

    private boolean creep(Growth g, Pos from, int dir, Pos trunk, List<Pos> way, int steps) {
        if (steps == this.length || way.size() > this.length) {
            return false;
        }
        for (Pos p : this.next(g.random, from, dir, trunk)) {
            if (this.takes(g, p)) {
                way.add(p);
                if (!this.creep(g, p, dir, trunk, way, steps + 1)) {
                    return false;
                }
            }
        }
        return true;
    }

    private List<Pos> next(Rng random, Pos from, int dir, Pos trunk) {
        Pos below = from.down();
        int out = from.blocks(trunk);
        if (out > this.width) {
            return Collections.singletonList(below);
        }
        boolean skewed = random.nextFloat() < this.skew;
        if (out > this.width - 3) {
            return skewed ? Arrays.asList(below, from.to(dir).down()) : Collections.singletonList(below);
        }
        return Collections.singletonList(skewed || !random.nextBoolean() ? below : from.to(dir));
    }

    private void put(Growth g, Pos p) {
        if (this.mud.has(g.r.get(p))) {
            this.wet(g, p, this.muddy);
        } else if (this.takes(g, p)) {
            this.wet(g, p, this.root);
            if (this.cover != null) {
                Pos up = p.up();
                if (g.random.nextFloat() < this.coverChance && g.r.empty(up)) {
                    this.wet(g, up, this.cover);
                }
            }
        }
    }

    private void wet(Growth g, Pos p, Chooser chooser) {
        g.put(g.roots, p, Plants.wetAsHere(g.r, p, chooser.get(g.r, g.random, p)));
    }
}
