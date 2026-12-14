package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

/** What trees of before 26.1 said about the ground: where it is, whether it carries them and what becomes of it. */
final class Footing {
    /** 1.16's heightmap the tree stands on, or -1 for where it was placed. */
    private final int map;
    private final int deepest;
    /** 1.17's sapling, which has to survive there; or null. */
    private final Chooser sapling;
    private final BlockSet soil;

    private Footing(int map, int deepest, Chooser sapling, BlockSet soil) {
        this.map = map;
        this.deepest = deepest;
        this.sapling = sapling;
        this.soil = soil;
    }

    /** Null for any tree that does not say where its ground is. */
    static Footing read(JsonObject o, Features f) {
        boolean finds = o.has("heightmap") || o.has("max_water_depth");
        if (!finds && !o.has("sapling_provider")) {
            return null;
        }
        int map = !finds ? -1 : Heightmap.of(o.has("heightmap") ? o.get("heightmap").getAsString() : "OCEAN_FLOOR");
        return new Footing(map, Tree.number(o, "max_water_depth", 0), finds ? null : Chooser.read(o.get("sapling_provider"), f), soil(f));
    }

    /** What trees leave as it is below them. Its tag of before 26.1, {@code dirt}, had grass in it, which trees did not spare. */
    private static BlockSet soil(Features f) {
        return f.blocks.blocks("cannot_replace_below_tree_trunk");
    }

    private static boolean grassy(State s) {
        return s.is("minecraft:grass_block") || s.is("minecraft:mycelium");
    }

    /** {@code dirt_provider} and {@code force_dirt}: anything but dirt becomes it, or everything does. */
    static Chooser dirt(JsonObject o, Features f) {
        final Chooser dirt = o.has("dirt_provider") ? Chooser.read(o.get("dirt_provider"), f) : Chooser.of(State.of("minecraft:dirt"));
        final boolean always = o.has("force_dirt") && o.get("force_dirt").getAsBoolean();
        final BlockSet soil = soil(f);
        final BlockSet more = f.blocks.blocks("dirt");
        return new Chooser() {
            @Override
            public State find(Region r, Rng random, Pos at) {
                State s = r.get(at);
                return always || grassy(s) || !soil.has(s) && !more.has(s) ? dirt.get(r, random, at) : null;
            }
        };
    }

    /** The ground blocks of before 26.1: {@code alter_ground} changed only these, whatever its provider had. */
    static Chooser onSoil(final Chooser chooser, Features f) {
        final BlockSet soil = soil(f);
        final BlockSet more = f.blocks.blocks("dirt");
        return new Chooser() {
            @Override
            public State find(Region r, Rng random, Pos at) {
                State s = r.get(at);
                return grassy(s) || soil.has(s) || more.has(s) ? chooser.find(r, random, at) : null;
            }
        };
    }

    /** The place on the ground, or null when it is too deep under water. */
    Pos find(Region r, Pos at) {
        if (this.map < 0) {
            return at;
        }
        int floor = r.top(Heightmap.OCEAN_FLOOR, at.x, at.z);
        return r.top(Heightmap.WORLD_SURFACE, at.x, at.z) - floor > this.deepest ? null : at.at(r.top(this.map, at.x, at.z));
    }

    boolean holds(Region r, Rng random, Pos at) {
        if (this.sapling != null) {
            return Survival.can(r, this.sapling.get(r, random, at), at);
        }
        State below = r.get(at.down());
        return grassy(below) || this.soil.has(below) || below.is("minecraft:farmland");
    }
}
