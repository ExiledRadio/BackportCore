package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

/** A block that covers the sides of others, lichen or a sculk vein, and how it creeps from one side to the next. */
final class Faces {
    private static final String VEIN = "minecraft:sculk_vein";
    private static final int[] ALL = {Dir.DOWN, Dir.UP, Dir.NORTH, Dir.SOUTH, Dir.WEST, Dir.EAST};

    private final State own;
    /** Veins grow out of other blocks too, push plants away and keep off sculk. */
    private final boolean vein;

    Faces(String block) {
        this.own = State.of(block);
        this.vein = this.own.block.equals(VEIN);
    }

    /** A mixed copy, drawn for from the last place to the second. */
    static int[] shuffled(int[] list, Rng random) {
        int[] out = list.clone();
        for (int i = out.length; i > 1; i--) {
            int at = random.nextInt(i);
            int last = out[i - 1];
            out[i - 1] = out[at];
            out[at] = last;
        }
        return out;
    }

    /** All six directions, mixed. */
    static int[] shuffled(Rng random) {
        return shuffled(ALL, random);
    }

    private static boolean on(State s, int side) {
        return s.yes(Dir.name(side));
    }

    private boolean mine(State s) {
        return s.block.equals(this.own.block);
    }

    /** Whether it can creep out of any side of a block, covered or not. */
    private boolean anySide(State s) {
        return this.vein && !this.mine(s);
    }

    /** What a place holds once this covers one more side there, or null when it can't. */
    State added(Region r, State was, Pos p, int side) {
        if (this.mine(was) && on(was, side) || !Survival.holds(r, p.x, p.y, p.z, side)) {
            return null;
        }
        State s = this.mine(was) ? was : was.isWater() && was.source() ? this.own.with("waterlogged", "true") : this.own;
        return s.with(Dir.name(side), "true");
    }

    /** Whether it may take a place it comes to from another. */
    private boolean takes(Region r, Pos from, Pos p, int side, State was) {
        if (this.vein) {
            State on = r.get(p.to(side));
            if (on.is("minecraft:sculk") || on.is("minecraft:sculk_catalyst") || on.is("minecraft:moving_piston")) {
                return false;
            }
            if (from.blocks(p) == 2 && r.get(from.to(Dir.back(side))).sturdy(side)) {
                return false;
            }
            if (!was.dry() && !(was.isWater() && was.source()) || r.in(was, "fire")) {
                return false;
            }
            if (was.replaceable()) {
                return true;
            }
        }
        return was.air || this.mine(was) || was.water && was.source();
    }

    /** What a place would hold if this crept there, or null when it can't. */
    private State crept(Region r, Pos from, Pos p, int side) {
        State was = r.get(p);
        return this.takes(r, from, p, side, was) ? this.added(r, was, p, side) : null;
    }

    private static boolean put(Region r, Pos p, State s) {
        r.mark(p);
        return r.set(p, s);
    }

    /**
     * Creeps from one side of a block in one direction: to another side of the same place, then along the wall, then
     * around its corner, whichever is free first.
     *
     * @param here only to other sides of the same place
     */
    private boolean creep(Region r, State s, Pos p, int side, int dir, boolean here) {
        if (side >> 1 == dir >> 1 || !this.anySide(s) && (!on(s, side) || on(s, dir))) {
            return false;
        }
        State out = this.crept(r, p, p, dir);
        if (out != null || here) {
            return out != null && put(r, p, out);
        }
        Pos next = p.to(dir);
        out = this.crept(r, p, next, side);
        if (out == null) {
            next = next.to(side);
            out = this.crept(r, p, next, Dir.back(dir));
        }
        return out != null && put(r, next, out);
    }

    /** Creeps from one side in the first direction, of all in a random order, that takes it. */
    void creepAnywhere(Region r, State s, Pos p, int side, Rng random) {
        for (int dir : shuffled(random)) {
            if (this.creep(r, s, p, side, dir, false)) {
                return;
            }
        }
    }

    /** Creeps from every side in every direction. */
    boolean creepAll(Region r, State s, Pos p, boolean here) {
        boolean any = false;
        for (int side = 0; side < 6; side++) {
            if (this.anySide(s) || on(s, side)) {
                for (int dir = 0; dir < 6; dir++) {
                    any |= this.creep(r, s, p, side, dir, here);
                }
            }
        }
        return any;
    }
}
