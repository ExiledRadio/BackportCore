package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

import java.util.HashSet;
import java.util.Set;

/** A tree while it grows: where it stands and every block it has put so far. The order of the sets decides what decorates it. */
final class Growth {
    /** Where leaves gather around: the end of the trunk or of a branch. */
    static final class Crown {
        final Pos at;
        /** Added to the radius of the leaves. */
        final int wider;
        /** How many blocks the trunk below is wide. */
        final int width;

        Crown(Pos at, int wider, int width) {
            this.at = at;
            this.wider = wider;
            this.width = width;
        }

        Crown(Pos at) {
            this(at, 0, 1);
        }

        boolean wide() {
            return this.width == 2;
        }
    }

    final Region r;
    final Rng random;
    final Tree tree;
    final Set<Pos> roots = new HashSet<Pos>();
    final Set<Pos> logs = new HashSet<Pos>();
    final Set<Pos> leaves = new HashSet<Pos>();
    final Set<Pos> extras = new HashSet<Pos>();

    Growth(Region r, Rng random, Tree tree) {
        this.r = r;
        this.random = random;
        this.tree = tree;
    }

    /** Puts a block without a second look at its shape, and remembers it as one of a kind. */
    void put(Set<Pos> kind, Pos p, State s) {
        kind.add(p);
        this.r.set(p.x, p.y, p.z, s, false);
    }

    /** Turns the block under the trunk to dirt, or to what the tree wants there. */
    void ground(Pos p) {
        State s = this.tree.ground.find(this.r, this.random, p);
        if (s != null) {
            this.put(this.logs, p, s);
        }
    }

    boolean log(Pos p) {
        return this.log(p, null);
    }

    /** @param axis the way the log lies, or null to leave it as it is */
    boolean log(Pos p, String axis) {
        if (!this.tree.trunk.takes(this.r.get(p))) {
            return false;
        }
        State s = this.tree.logs.get(this.r, this.random, p);
        this.put(this.logs, p, axis == null ? s : s.with("axis", axis));
        return true;
    }

    boolean leaf(Pos p) {
        State was = this.r.get(p);
        if (was.yes("persistent") || !this.tree.open(was)) {
            return false;
        }
        State s = this.tree.foliage.get(this.r, this.random, p);
        this.put(this.leaves, p, s.with("waterlogged", String.valueOf(was.isWater() && was.source())));
        return true;
    }
}
