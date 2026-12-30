package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A crack in the ice: two winding arms from one place, each column carved from its own surface and filled up to a common
 * level. What would let the filling out or other water in is walled up with the surface's block.
 */
final class Crevasse extends Feature {
    private static final Comparator<Column> ORDER = new Comparator<Column>() {
        @Override
        public int compare(Column a, Column b) {
            return a.top.x != b.top.x ? a.top.x - b.top.x : a.top.z - b.top.z;
        }
    };

    private final int width;
    private final int length;
    private final int least;
    private final int cursorRange;
    private final int columnRange;
    private final float twist;
    private final float taper;
    private final float turn;
    private final Numbers.Whole depths;
    private final Numbers.Whole fills;
    private final Chooser surface;
    private final Chooser fill;
    private final Test carvable;
    private final Test barrier;

    private static final class Column {
        final Pos top;
        final State block;
        final int bottom;

        Column(Pos top, State block, int depth) {
            this.top = top;
            this.block = block;
            this.bottom = top.y - depth;
        }
    }

    private Crevasse(JsonObject o, Features f) {
        this.width = o.get("max_width").getAsInt();
        this.length = o.get("max_length").getAsInt();
        this.least = o.get("min_footprint").getAsInt();
        this.cursorRange = o.get("cursor_surface_search_range").getAsInt();
        this.columnRange = o.get("column_surface_search_range").getAsInt();
        this.twist = o.get("twistiness").getAsFloat();
        this.taper = o.get("tapering").getAsFloat();
        this.turn = o.get("turn_factor").getAsFloat();
        this.depths = Numbers.whole(o.get("carve_depth"));
        this.fills = Numbers.whole(o.get("fill_depth"));
        this.surface = Chooser.read(o.get("surface_block"), f);
        this.fill = Chooser.read(o.get("fill_block"), f);
        this.carvable = Test.read(o.get("carvable_blocks"), f);
        this.barrier = Test.read(o.get("acceptable_barrier"), f);
    }

    static Feature read(String type, JsonObject o, Features f) {
        return type.equals("crevasse") ? new Crevasse(o, f) : null;
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        int depth = this.depths.pick(random);
        if (at.y <= r.minY + depth) {
            return false;
        }
        float yaw = random.nextFloat() * (float) (Math.PI * 2.0D);
        int fillDepth = this.fills.pick(random);
        Map<Long, Column> columns = new HashMap<Long, Column>();
        for (int side = 0; side < 2; side++) {
            this.arm(r, random, columns, at, depth, yaw + (float) side * (float) Math.PI);
        }
        List<Column> all = connected(columns, at);
        if (all.size() < this.least) {
            return false;
        }
        Collections.sort(all, ORDER);
        columns.clear();
        int level = at.y - fillDepth;
        for (Column c : all) {
            columns.put(key(c.top.x, c.top.z), c);
            level = Math.min(level, c.top.y - 1);
        }
        for (Column c : all) {
            this.carve(r, random, columns, c, level);
        }
        return true;
    }

    private static long key(int x, int z) {
        return (long) x & 4294967295L | (long) z << 32;
    }

    /** The first carvable block under air from a little above a place down, or null. */
    private Pos surface(Region r, int x, int y, int z, int range) {
        int from = y + range / 2;
        int to = Math.max(r.minY, from - range);
        boolean open = r.empty(x, from + 1, z);
        for (int i = from; i >= to; i--) {
            Pos p = new Pos(x, i, z);
            if (open && this.carvable.test(r, p)) {
                return p;
            }
            open = r.empty(p);
        }
        return null;
    }

    private void arm(Region r, Rng random, Map<Long, Column> columns, Pos at, int depth, float yaw) {
        int steps = this.length / 2;
        double x = (double) at.x;
        double z = (double) at.z;
        int y = at.y;
        float speed = 0.0F;
        for (int step = 0; step < steps; step++) {
            x += Math.cos((double) yaw);
            z += Math.sin((double) yaw);
            float way = (float) random.nextGaussian();
            float strength = random.nextFloat();
            speed = speed * 0.5F + way * strength * this.twist;
            yaw += speed * this.turn;
            Pos p = this.surface(r, ModernMath.floor(x), y, ModernMath.floor(z), this.cursorRange);
            if (p != null) {
                float left = 1.0F - (float) step / (float) steps * this.taper;
                this.round(r, columns, p, Math.max((float) this.width * 0.5F * left, 0.5F), Math.max((int) ((float) depth * left), 1));
                y = p.y;
            }
        }
    }

    /** Adds the columns within a radius that aren't there yet. */
    private void round(Region r, Map<Long, Column> columns, Pos at, float radius, int depth) {
        int n = (int) Math.ceil((double) radius);
        for (int dx = -n; dx <= n; dx++) {
            for (int dz = -n; dz <= n; dz++) {
                long key = key(at.x + dx, at.z + dz);
                if ((float) (dx * dx + dz * dz) > radius * radius || columns.containsKey(key)) {
                    continue;
                }
                Pos top = this.surface(r, at.x + dx, at.y, at.z + dz, this.columnRange);
                if (top != null) {
                    int deep = 1;
                    while (deep < depth && this.carvable.test(r, top.down(deep))) {
                        deep++;
                    }
                    columns.put(key, new Column(top, r.get(top), deep - 1));
                }
            }
        }
    }

    private static Column beside(Map<Long, Column> columns, Pos p, int dir) {
        return columns.get(key(p.x + Dir.x(dir), p.z + Dir.z(dir)));
    }

    private static boolean steep(Map<Long, Column> columns, Column c) {
        for (int dir : Dir.AROUND) {
            Column side = beside(columns, c.top, dir);
            if (side != null && Math.abs(c.top.y - side.top.y) > 1) {
                return true;
            }
        }
        return false;
    }

    /** The columns one can walk to from the middle without a step of more than a block. */
    private static List<Column> connected(Map<Long, Column> columns, Pos at) {
        List<Column> out = new ArrayList<Column>();
        Column first = columns.get(key(at.x, at.z));
        if (first == null || steep(columns, first)) {
            return out;
        }
        out.add(first);
        for (int i = 0; i < out.size(); i++) {
            for (int dir : Dir.AROUND) {
                Column side = beside(columns, out.get(i).top, dir);
                if (side != null && !out.contains(side) && !steep(columns, side)) {
                    out.add(side);
                }
            }
        }
        return out;
    }

    private void carve(Region r, Rng random, Map<Long, Column> columns, Column c, int level) {
        boolean any = false;
        for (Pos p = c.top; p.y >= c.bottom; p = p.down()) {
            State s = this.fill.find(r, random, p);
            boolean filled = s != null && p.y <= level;
            if (!filled) {
                if (besideFluid(r, p)) {
                    break;
                }
                s = State.AIR;
            }
            for (int dir : Dir.AROUND) {
                Column side = beside(columns, p, dir);
                if (side == null || p.y < side.bottom || p.y > side.top.y) {
                    this.seal(r, p.to(dir), s, c.block);
                }
            }
            r.set(p, s);
            if (filled && p.y == c.bottom) {
                this.seal(r, p.down(), s, c.block);
            }
            any = true;
        }
        if (any) {
            State top = this.surface.find(r, random, c.top);
            if (top != null) {
                r.set(c.top, top);
            }
        }
    }

    private void seal(Region r, Pos p, State inside, State wall) {
        if (!this.barrier.test(r, p) && !r.get(p).block.equals(inside.block)) {
            r.set(p, wall);
        }
    }

    private static boolean besideFluid(Region r, Pos p) {
        for (int dir : Dir.AROUND) {
            if (!r.get(p.to(dir)).dry()) {
                return true;
            }
        }
        return false;
    }
}
