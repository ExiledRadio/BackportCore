package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;

/** The box around a finished tree: works out how far its leaves are from a log and joins its outside to what is around. */
final class TreeShape {
    private final Growth g;
    private final BitSet part = new BitSet();
    private int x0 = Integer.MAX_VALUE;
    private int y0 = Integer.MAX_VALUE;
    private int z0 = Integer.MAX_VALUE;
    private int x1 = Integer.MIN_VALUE;
    private int y1 = Integer.MIN_VALUE;
    private int z1 = Integer.MIN_VALUE;

    TreeShape(Growth g) {
        this.g = g;
        this.hold(g.roots);
        this.hold(g.logs);
        this.hold(g.leaves);
        this.hold(g.extras);
    }

    private void hold(Set<Pos> some) {
        for (Pos p : some) {
            this.x0 = Math.min(this.x0, p.x);
            this.y0 = Math.min(this.y0, p.y);
            this.z0 = Math.min(this.z0, p.z);
            this.x1 = Math.max(this.x1, p.x);
            this.y1 = Math.max(this.y1, p.y);
            this.z1 = Math.max(this.z1, p.z);
        }
    }

    private boolean inside(int x, int y, int z) {
        return x >= this.x0 && x <= this.x1 && y >= this.y0 && y <= this.y1 && z >= this.z0 && z <= this.z1;
    }

    private int index(int x, int y, int z) {
        return ((x - this.x0) * (this.y1 - this.y0 + 1) + y - this.y0) * (this.z1 - this.z0 + 1) + z - this.z0;
    }

    private boolean has(int x, int y, int z) {
        return this.inside(x, y, z) && this.part.get(this.index(x, y, z));
    }

    private void fill(Set<Pos> some) {
        for (Pos p : some) {
            this.part.set(this.index(p.x, p.y, p.z));
        }
    }

    void finish() {
        this.fill(this.g.logs);
        this.fill(this.g.extras);
        this.fill(this.g.roots);
        this.distances();
        this.fill(this.g.leaves);
        for (int x = this.x0; x <= this.x1; x++) {
            for (int y = this.y0; y <= this.y1; y++) {
                this.edges(x, y, this.z0, Dir.NORTH, this.z1 - this.z0 + 1);
            }
        }
        for (int z = this.z0; z <= this.z1; z++) {
            for (int x = this.x0; x <= this.x1; x++) {
                this.edges(x, this.y0, z, Dir.DOWN, this.y1 - this.y0 + 1);
            }
        }
        for (int y = this.y0; y <= this.y1; y++) {
            for (int z = this.z0; z <= this.z1; z++) {
                this.edges(this.x0, y, z, Dir.WEST, this.x1 - this.x0 + 1);
            }
        }
    }

    /** Spreads out from the logs, leaf to leaf, six steps far. Leaves of other trees in the box count too. */
    private void distances() {
        List<Pos> from = new ArrayList<Pos>(this.g.logs);
        for (int distance = 1; distance < 7 && !from.isEmpty(); distance++) {
            List<Pos> next = new ArrayList<Pos>();
            for (Pos p : from) {
                for (int dir = 0; dir < 6; dir++) {
                    Pos q = p.to(dir);
                    if (this.inside(q.x, q.y, q.z) && !this.has(q.x, q.y, q.z)) {
                        State s = this.g.r.get(q);
                        if (s.has("distance") && !s.is("minecraft:scaffolding") && !this.g.r.in(s, "prevents_nearby_leaf_decay")
                                && s.number("distance") >= distance) {
                            this.g.r.set(q.x, q.y, q.z, s.with("distance", String.valueOf(distance)), false);
                            this.part.set(this.index(q.x, q.y, q.z));
                            next.add(q);
                        }
                    }
                }
            }
            from = next;
        }
    }

    /** Goes along a line and joins every face between the tree and what is not. {@code start} looks back along it. */
    private void edges(int x, int y, int z, int start, int length) {
        int on = Dir.back(start);
        boolean was = false;
        for (int i = 0; i <= length; i++) {
            boolean is = i < length && this.part.get(this.index(x, y, z));
            if (is && !was) {
                this.join(new Pos(x, y, z), start);
            } else if (was && !is) {
                this.join(new Pos(x, y, z).to(start), on);
            }
            was = is;
            x += Dir.x(on);
            y += Dir.y(on);
            z += Dir.z(on);
        }
    }

    private void join(Pos p, int dir) {
        Pos q = p.to(dir);
        State a = this.g.r.get(p);
        State b = this.g.r.get(q);
        State now = Neighbors.next(this.g.r, a, p, dir, b);
        if (now != a) {
            this.g.r.set(p, now);
        }
        State then = Neighbors.next(this.g.r, b, q, Dir.back(dir), now);
        if (then != b) {
            this.g.r.set(q, then);
        }
    }
}
