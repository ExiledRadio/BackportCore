package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** Puts a {@link Template} into a world: mirrored, turned, worn by processors, and joined to what is there. */
public final class Placing {
    private static final Set<String> LOOTED = new HashSet<String>(Arrays.asList("chest", "trapped_chest", "barrel", "dispenser", "dropper", "hopper",
            "crafter", "decorated_pot"));
    private static final int[] SOURCES = {Dir.UP, Dir.NORTH, Dir.EAST, Dir.SOUTH, Dir.WEST};

    int mirror = Turn.NO_MIRROR;
    int turns;
    int pivotX;
    int pivotZ;
    /** The only part to fill, {@code low} and {@code high} included; null for everywhere. */
    Pos low;
    Pos high;
    /** Blocks stay as they were saved instead of joining the ones around. */
    boolean keepsShapes;
    /** Water already there goes into what can hold it. */
    boolean keepsWater = true;
    boolean entities = true;
    List<Processor> processors = Collections.emptyList();
    /** What processors draw from; null for a source of its own for every place. */
    Rng random;

    boolean inside(Pos p) {
        return this.low == null || p.x >= this.low.x && p.x <= this.high.x && p.y >= this.low.y && p.y <= this.high.y && p.z >= this.low.z
                && p.z <= this.high.z;
    }

    Rng random(Pos p) {
        return this.random != null ? this.random : new Rng.Legacy(Rng.seedAt(p.x, p.y, p.z));
    }

    Pos place(Pos p, Pos at) {
        Pos q = Turn.place(p, this.mirror, this.turns, this.pivotX, this.pivotZ);
        return q.add(at.x, at.y, at.z);
    }

    /** @param reference where the whole building the template is a part of starts */
    boolean place(Template t, Region r, Pos at, Pos reference, Rng random) {
        if (t.palettes.isEmpty()) {
            return false;
        }
        List<Template.Block> blocks = t.palettes.get(this.random(at).nextInt(t.palettes.size()));
        if (blocks.isEmpty() && !(this.entities && !t.entities.isEmpty()) || t.sizeX < 1 || t.sizeY < 1 || t.sizeZ < 1) {
            return false;
        }
        List<Pos> put = new ArrayList<Pos>(blocks.size());
        List<Pos> thirsty = new ArrayList<Pos>();
        Set<Pos> wet = new HashSet<Pos>();
        for (Template.Block b : this.processed(blocks, r, at, reference)) {
            if (this.inside(b.pos)) {
                this.put(r, b, random, put, thirsty, wet);
            }
        }
        fill(r, thirsty, wet);
        if (!this.keepsShapes) {
            edges(r, put);
            for (Pos p : put) {
                State s = r.get(p);
                State joined = Neighbors.settled(r, s, p);
                if (joined != s) {
                    r.set(p.x, p.y, p.z, joined, false);
                }
            }
        }
        if (this.entities) {
            this.entities(t, r, at);
        }
        return true;
    }

    private List<Template.Block> processed(List<Template.Block> blocks, Region r, Pos at, Pos reference) {
        boolean whole = false;
        for (Processor p : this.processors) {
            whole |= p.whole();
        }
        List<Template.Block> from = new ArrayList<Template.Block>();
        List<Template.Block> out = new ArrayList<Template.Block>();
        for (Template.Block b : blocks) {
            Pos p = this.place(b.pos, at);
            if (!whole && !this.inside(p)) {
                continue;
            }
            Template.Block now = new Template.Block(p, b.state, b.tag == null ? null : Template.copy(b.tag));
            for (Processor processor : this.processors) {
                now = now == null ? null : processor.block(r, this, reference, b.pos, now);
            }
            if (now != null) {
                from.add(b);
                out.add(now);
            }
        }
        for (Processor processor : this.processors) {
            processor.finish(r, this, at, reference, from, out);
        }
        return out;
    }

    private void put(Region r, Template.Block b, Rng random, List<Pos> put, List<Pos> thirsty, Set<Pos> wet) {
        Pos p = b.pos;
        State before = r.get(p);
        State s = Turn.state(Turn.mirror(b.state, this.mirror), this.turns);
        if (b.tag != null) {
            r.data(p, null);
        }
        if (!r.set(p, s)) {
            return;
        }
        put.add(p);
        if (b.tag != null && s.hasTile() && !r.outside(p.y)) {
            if (looted(s)) {
                b.tag.addProperty("LootTableSeed", random.nextLong());
            }
            r.data(p, b.tag);
        }
        if (!this.keepsWater) {
            return;
        }
        if (s.source()) {
            wet.add(p);
        } else if (s.has("waterlogged")) {
            drink(r, p, s, before);
            if (!before.source()) {
                thirsty.add(p);
            }
        }
    }

    /** Whether a block is a box with a loot table. */
    private static boolean looted(State s) {
        return LOOTED.contains(s.block.substring(s.block.indexOf(':') + 1)) || s.block.endsWith("copper_chest") || s.block.endsWith("shulker_box");
    }

    /** Water goes into a block that can hold it. */
    private static void drink(Region r, Pos p, State s, State water) {
        if (water.isWater() && water.source() && !s.yes("waterlogged") && !"double".equals(s.get("type"))) {
            r.set(p, s.with("waterlogged", "true").with("lit", "false"));
            r.flow(p);
        }
    }

    /** Water that was beside the building goes on into it, but not the building's own. */
    private static void fill(Region r, List<Pos> thirsty, Set<Pos> wet) {
        boolean any = true;
        while (any && !thirsty.isEmpty()) {
            any = false;
            for (Iterator<Pos> i = thirsty.iterator(); i.hasNext();) {
                Pos p = i.next();
                State from = r.get(p);
                for (int n = 0; n < SOURCES.length && !from.source(); n++) {
                    Pos side = p.to(SOURCES[n]);
                    State near = r.get(side);
                    if (near.source() && !wet.contains(side)) {
                        from = near;
                    }
                }
                State s = r.get(p);
                if (from.source() && s.has("waterlogged")) {
                    drink(r, p, s, from);
                    any = true;
                    i.remove();
                }
            }
        }
    }

    /** Joins what was put to what was there, over every face between the two. */
    private static void edges(Region r, List<Pos> put) {
        if (put.isEmpty()) {
            return;
        }
        int[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        int[] high = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        Set<Pos> in = new HashSet<Pos>(put);
        for (Pos p : put) {
            int[] at = {p.x, p.y, p.z};
            for (int i = 0; i < 3; i++) {
                low[i] = Math.min(low[i], at[i]);
                high[i] = Math.max(high[i], at[i]);
            }
        }
        runs(r, in, low, high, 0, 1, 2);
        runs(r, in, low, high, 2, 0, 1);
        runs(r, in, low, high, 1, 2, 0);
    }

    /** The faces at both ends of every run of blocks along the axis {@code c}. */
    private static void runs(Region r, Set<Pos> in, int[] low, int[] high, int a, int b, int c) {
        int back = c == 0 ? Dir.WEST : c == 1 ? Dir.DOWN : Dir.NORTH;
        int[] at = new int[3];
        for (at[a] = low[a]; at[a] <= high[a]; at[a]++) {
            for (at[b] = low[b]; at[b] <= high[b]; at[b]++) {
                Pos last = null;
                for (at[c] = low[c]; at[c] <= high[c] + 1; at[c]++) {
                    Pos p = new Pos(at[0], at[1], at[2]);
                    boolean full = in.contains(p);
                    if (full && last == null) {
                        face(r, p, back);
                    } else if (!full && last != null) {
                        face(r, last, Dir.back(back));
                    }
                    last = full ? p : null;
                }
            }
        }
    }

    private static void face(Region r, Pos p, int dir) {
        Pos q = p.to(dir);
        State s = r.get(p);
        State side = r.get(q);
        State joined = Neighbors.next(r, s, p, dir, side);
        if (joined != s) {
            r.set(p, joined);
        }
        State other = Neighbors.next(r, side, q, Dir.back(dir), joined);
        if (other != side) {
            r.set(q, other);
        }
    }

    private void entities(Template t, Region r, Pos at) {
        for (Template.Entity e : t.entities) {
            Pos block = this.place(e.block, at);
            if (this.inside(block)) {
                double x = this.mirror == Turn.FRONT_BACK ? 1.0D - e.x : e.x;
                double z = this.mirror == Turn.LEFT_RIGHT ? 1.0D - e.z : e.z;
                double px = (double) this.pivotX;
                double pz = (double) this.pivotZ;
                double tx = this.turns == 1 ? px + pz + 1.0D - z : this.turns == 2 ? px + px + 1.0D - x : this.turns == 3 ? px - pz + z : x;
                double tz = this.turns == 1 ? pz - px + x : this.turns == 2 ? pz + pz + 1.0D - z : this.turns == 3 ? px + pz + 1.0D - x : z;
                r.entity(tx + (double) at.x, e.y + (double) at.y, tz + (double) at.z, block, Template.copy(e.tag), this.mirror, this.turns);
            }
        }
    }
}
