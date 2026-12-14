package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;

/** {@link Neighbors} of nether portal blocks: they stay only while the whole frame around them does. */
final class Doorways {
    private static final String PORTAL = "minecraft:nether_portal";
    /** The most blocks a portal is wide or high inside. */
    private static final int MOST = 21;

    private Doorways() {
    }

    static Neighbors.Rule rule() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                boolean alongX = s.get("axis").equals("x");
                boolean across = Dir.flat(dir) && alongX != (dir == Dir.WEST || dir == Dir.EAST);
                return across || side.is(PORTAL) || whole(r, p, alongX ? Dir.WEST : Dir.SOUTH) ? s : State.AIR;
            }
        };
    }

    private static boolean open(Region r, State s) {
        return s.air || s.is(PORTAL) || r.in(s, "fire");
    }

    private static boolean frame(State s) {
        return s.is("minecraft:obsidian");
    }

    /** Whether portal blocks fill a closed frame from edge to edge. */
    private static boolean whole(Region r, Pos p, int right) {
        int low = Math.max(r.minY, p.y - MOST);
        while (p.y > low && open(r, r.get(p.down()))) {
            p = p.down();
        }
        int back = toEdge(r, p, Dir.back(right)) - 1;
        if (back < 0) {
            return false;
        }
        for (int i = 0; i < back; i++) {
            p = p.to(Dir.back(right));
        }
        int width = toEdge(r, p, right);
        return width >= 2 && width <= MOST && filled(r, p, right, width);
    }

    /** How many steps it is to the frame's side over its floor, 0 without one. */
    private static int toEdge(Region r, Pos p, int dir) {
        for (int i = 0; i <= MOST; i++) {
            State s = r.get(p);
            if (!open(r, s)) {
                return frame(s) ? i : 0;
            }
            if (!frame(r.get(p.down()))) {
                return 0;
            }
            p = p.to(dir);
        }
        return 0;
    }

    private static boolean filled(Region r, Pos corner, int right, int width) {
        boolean full = true;
        Pos row = corner;
        for (int high = 0; high <= MOST; high++) {
            Pos p = row;
            boolean open = high < MOST && frame(r.get(row.to(Dir.back(right))));
            boolean lid = true;
            boolean here = true;
            for (int i = 0; i < width; i++) {
                State s = r.get(p);
                lid &= frame(s);
                open &= open(r, s);
                here &= s.is(PORTAL);
                p = p.to(right);
            }
            if (!open || !frame(r.get(p))) {
                return lid && full && high >= 3;
            }
            full &= here;
            row = row.up();
        }
        return false;
    }
}
