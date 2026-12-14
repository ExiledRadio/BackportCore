package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.biome.Source;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Puts a chunk's features into the world, step by step, each with the random numbers today's game gives it. */
public final class Decorator {
    /** Today's steps, from raw generation to top layer modification. */
    private static final int STEPS = 11;

    /** Something to place before a step's features: the structures that belong there. */
    public interface Structures {
        void place(Region r, Rng.Decor random, long seed, int step);
    }

    /** Told of a feature that failed; the rest go on. */
    public interface Failures {
        void failed(Placed feature, RuntimeException e);
    }

    private final Features features;
    private final Collection<PackBiome> possible;
    private final FeatureOrder order;

    public Decorator(Features features, Source source) {
        this(features, source.biomes);
    }

    public Decorator(Features features, Collection<PackBiome> possible) {
        this.features = features;
        this.possible = possible;
        this.order = new FeatureOrder(possible, features);
    }

    /** @param structures or null for none */
    public void decorate(Region r, Structures structures, Failures failures) {
        Rng.Decor random = new Rng.Decor(new Rng.Xoro(0L));
        int x = r.chunkX << 4;
        int z = r.chunkZ << 4;
        Pos origin = new Pos(x, r.minY >> 4 << 4, z);
        long seed = random.decoration(r.seed, x, z);
        Set<PackBiome> biomes = new LinkedHashSet<PackBiome>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                r.biomes.mark(r.chunkX + dx, r.chunkZ + dz, biomes);
            }
        }
        biomes.retainAll(this.possible);
        int count = this.order.steps.size();
        for (int step = 0; step < Math.max(STEPS, count); step++) {
            if (structures != null) {
                structures.place(r, random, seed, step);
            }
            if (step >= count) {
                continue;
            }
            TreeSet<Integer> numbers = new TreeSet<Integer>();
            for (PackBiome biome : biomes) {
                List<List<Placed>> own = this.features.of(biome);
                if (step < own.size()) {
                    for (Placed p : own.get(step)) {
                        numbers.add(this.order.number(step, p));
                    }
                }
            }
            for (int number : numbers) {
                Placed p = this.order.steps.get(step).get(number);
                random.feature(seed, number, step);
                try {
                    p.placeForBiome(r, random, origin);
                } catch (RuntimeException e) {
                    if (failures == null) {
                        throw e;
                    }
                    failures.failed(p, e);
                }
            }
        }
    }
}
