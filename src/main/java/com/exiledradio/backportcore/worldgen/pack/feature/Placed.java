package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

import java.util.ArrayList;
import java.util.List;

/** A feature and the steps to where it goes: a {@code placed_feature} of a pack. */
public final class Placed {
    /** What a pack calls it, or null for one written inside another file. */
    public final String id;
    public final Feature feature;
    private final Placement[] steps;

    Placed(String id, Feature feature, List<Placement> steps) {
        this.id = id;
        this.feature = feature;
        this.steps = steps.toArray(new Placement[0]);
    }

    /** Places it as part of another feature. */
    public boolean place(Region r, Rng random, Pos at) {
        return this.place(r, random, at, null);
    }

    /** Places it as one of the biome's own. */
    public boolean placeForBiome(Region r, Rng random, Pos at) {
        return this.place(r, random, at, this);
    }

    private boolean place(Region r, Rng random, Pos origin, Placed top) {
        int n = this.steps.length;
        if (n == 0) {
            return this.feature.place(r, random, origin);
        }
        // Each place goes all the way before the next one starts, so the random numbers come in today's order.
        boolean any = false;
        List<Pos> places = new ArrayList<Pos>();
        List<Integer> at = new ArrayList<Integer>();
        List<Pos> next = new ArrayList<Pos>();
        places.add(origin);
        at.add(0);
        while (!places.isEmpty()) {
            Pos p = places.remove(places.size() - 1);
            int step = at.remove(at.size() - 1);
            next.clear();
            this.steps[step].run(r, top, random, p, next);
            if (step + 1 < n) {
                for (int i = next.size() - 1; i >= 0; i--) {
                    places.add(next.get(i));
                    at.add(step + 1);
                }
            } else {
                for (Pos q : next) {
                    any |= this.feature.place(r, random, q);
                }
            }
        }
        return any;
    }
}
