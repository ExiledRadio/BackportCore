package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.Arrays;

/** Lichen and veins on walls: {@code multiface_growth}, which was {@code glow_lichen} before 1.19. */
final class Growths extends Feature {
    private final Faces faces;
    private final String block;
    private final int[] sides;
    private final float spreads;
    private final BlockSet on;

    private Growths(JsonObject o, Features f) {
        this.block = o.has("block") ? ResourceIds.full(o.get("block").getAsString()) : "minecraft:glow_lichen";
        this.faces = new Faces(this.block);
        this.spreads = o.has("chance_of_spreading") ? o.get("chance_of_spreading").getAsFloat() : 0.5F;
        this.on = Caves.blocks(o.get("can_be_placed_on"), f);
        int[] sides = new int[6];
        int n = 0;
        if (yes(o, "can_place_on_ceiling")) {
            sides[n++] = Dir.UP;
        }
        if (yes(o, "can_place_on_floor")) {
            sides[n++] = Dir.DOWN;
        }
        if (yes(o, "can_place_on_wall")) {
            for (int dir : Dir.AROUND) {
                sides[n++] = dir;
            }
        }
        this.sides = Arrays.copyOf(sides, n);
    }

    static Feature read(String type, JsonObject o, Features f) {
        return type.equals("multiface_growth") || type.equals("glow_lichen") ? new Growths(o, f) : null;
    }

    private static boolean yes(JsonObject o, String name) {
        return o.has(name) && o.get(name).getAsBoolean();
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        State here = r.get(at);
        if (!Caves.airOrWater(here)) {
            return false;
        }
        int[] order = Faces.shuffled(this.sides, random);
        if (this.grow(r, random, at, here, order)) {
            return true;
        }
        for (int dir : order) {
            int[] others = Faces.shuffled(this.without(Dir.back(dir)), random);
            // The game means to go on for search_range blocks but looks at the first one every time: one look does.
            Pos p = at.to(dir);
            State s = r.get(p);
            if ((Caves.airOrWater(s) || s.block.equals(this.block)) && this.grow(r, random, p, s, others)) {
                return true;
            }
        }
        return false;
    }

    private int[] without(int side) {
        int n = 0;
        int[] out = new int[this.sides.length];
        for (int dir : this.sides) {
            if (dir != side) {
                out[n++] = dir;
            }
        }
        return Arrays.copyOf(out, n);
    }

    /** Covers the first side with the right block behind it. */
    private boolean grow(Region r, Rng random, Pos p, State was, int[] order) {
        for (int side : order) {
            if (this.on.has(r.get(p.to(side)))) {
                State s = this.faces.added(r, was, p, side);
                if (s == null) {
                    return false;
                }
                r.set(p, s);
                r.mark(p);
                if (random.nextFloat() < this.spreads) {
                    this.faces.creepAnywhere(r, s, p, side, random);
                }
                return true;
            }
        }
        return false;
    }
}
