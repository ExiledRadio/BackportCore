package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** A tree: roots, a trunk, leaves around its ends, and what hangs on it. */
final class Tree extends Feature {
    final Trunk trunk;
    final Chooser logs;
    final Chooser foliage;
    /** What goes under the trunk; may have nothing for a place. */
    final Chooser ground;
    private final Foliage crown;
    /** Null for most trees. */
    private final Roots roots;
    private final List<Decoration> decorations;
    private final boolean throughVines;
    private final BlockSet open;
    private final Footing footing;
    // How much room it needs around the trunk: below limit, from there on, and the last blocks of it.
    private final int limit;
    private final int upperLimit;
    private final int low;
    private final int middle;
    private final int high;
    /** The least height it may be cut down to, or -1 when it has to grow in full. */
    private final int least;

    Tree(JsonObject o, Features f) {
        this.trunk = Trunk.read(o.getAsJsonObject("trunk_placer"), f);
        this.logs = Chooser.read(o.get("trunk_provider"), f);
        // 1.16 called them leaves.
        this.foliage = Chooser.read(o.has("foliage_provider") ? o.get("foliage_provider") : o.get("leaves_provider"), f);
        this.crown = Foliage.read(o.getAsJsonObject("foliage_placer"));
        this.roots = o.has("root_placer") ? new Roots(o.getAsJsonObject("root_placer"), f) : null;
        this.decorations = Decoration.list(o.get("decorators"), f, !o.has("below_trunk_provider"));
        this.throughVines = o.has("ignore_vines") && o.get("ignore_vines").getAsBoolean();
        this.open = f.blocks.blocks("replaceable_by_trees");
        this.ground = o.has("below_trunk_provider") ? Chooser.read(o.get("below_trunk_provider"), f) : Footing.dirt(o, f);
        this.footing = Footing.read(o, f);
        JsonObject size = o.getAsJsonObject("minimum_size");
        boolean three = Features.type(size).equals("three_layers_feature_size");
        this.limit = number(size, "limit", 1);
        this.low = number(size, "lower_size", 0);
        this.high = number(size, "upper_size", 1);
        this.middle = three ? number(size, "middle_size", 1) : this.high;
        this.upperLimit = three ? number(size, "upper_limit", 1) : 0;
        this.least = number(size, "min_clipped_height", -1);
    }

    static int number(JsonObject o, String name, int none) {
        return o.has(name) ? o.get(name).getAsInt() : none;
    }

    /** Whether a tree grows into a block. */
    boolean open(State s) {
        return s.air || this.open.has(s);
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        if (r.grown(Region.TREE, at)) {
            return false;
        }
        Growth g = new Growth(r, random, this);
        if (!this.grow(g, at) || g.logs.isEmpty() && g.leaves.isEmpty()) {
            return false;
        }
        if (!this.decorations.isEmpty()) {
            Decoration.Place place = new Decoration.Place(r, random, g.roots, g.logs, g.leaves, g.extras);
            for (Decoration d : this.decorations) {
                d.place(place);
            }
        }
        new TreeShape(g).finish();
        return true;
    }

    private boolean grow(Growth g, Pos at) {
        Region r = g.r;
        int height = this.trunk.height(g.random);
        int crownHeight = this.crown.height(g.random, height);
        int radius = this.crown.radius(g.random, height - crownHeight);
        Pos from = this.footing == null ? at : this.footing.find(r, at);
        if (from == null) {
            return false;
        }
        Pos trunkFrom = this.roots == null ? from : this.roots.trunk(from, g.random);
        if (Math.min(from.y, trunkFrom.y) < r.minY + 1 || Math.max(from.y, trunkFrom.y) + height + 1 > r.maxY() + 1) {
            return false;
        }
        if (this.footing != null && !this.footing.holds(r, g.random, from)) {
            return false;
        }
        int room = this.room(r, height, trunkFrom);
        if (room < height && (this.least < 0 || room < this.least)) {
            return false;
        }
        if (this.roots != null && !this.roots.place(g, from, trunkFrom)) {
            return false;
        }
        List<Growth.Crown> crowns = new ArrayList<Growth.Crown>();
        this.trunk.grow(g, room, trunkFrom, crowns);
        for (Growth.Crown c : crowns) {
            this.crown.place(g, c, crownHeight, radius);
        }
        return true;
    }

    private int around(int height, int y) {
        if (y < this.limit) {
            return this.low;
        }
        return y >= height - this.upperLimit ? this.high : this.middle;
    }

    /** How high the tree can get before something is in its way. */
    private int room(Region r, int height, Pos at) {
        for (int y = 0; y <= height + 1; y++) {
            int n = this.around(height, y);
            for (int dx = -n; dx <= n; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    State s = r.get(at.x + dx, at.y + y, at.z + dz);
                    if (!this.trunk.passes(s) || !this.throughVines && s.is("minecraft:vine")) {
                        return y - 2;
                    }
                }
            }
        }
        return height;
    }
}
