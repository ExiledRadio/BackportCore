package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.worldgen.pack.density.Compiler;
import com.exiledradio.backportcore.worldgen.pack.density.Fn;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.noise.Noise;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Everything a dimension's terrain draws from its world's seed. Safe for several threads. */
public final class Seeds implements Compiler.World {
    public final long seed;
    public final Numbers.Heights heights;
    private final Fns fns;
    private final boolean legacy;
    private final boolean old;
    private final Rng.Positional random;
    private final Map<String, Noise> noises = new ConcurrentHashMap<String, Noise>();
    private final Map<String, Rng.Positional> randoms = new ConcurrentHashMap<String, Rng.Positional>();
    private final Compiler compiler;

    public Seeds(Fns fns, long seed, boolean legacy, boolean old, Numbers.Heights heights) {
        this.fns = fns;
        this.seed = seed;
        this.legacy = legacy;
        this.old = old && legacy;
        this.heights = heights;
        this.random = (legacy ? new Rng.Legacy(seed) : new Rng.Xoro(seed)).positional();
        this.compiler = new Compiler(this);
    }

    /** A noise as density functions hear it: the nether's two climate noises are made the old way. */
    @Override
    public Noise noise(String id) {
        if (this.old) {
            // Before 26.1 the nether listened to the overworld's noises, and the game swapped them under it.
            if (id.equals("minecraft:offset")) {
                return Noise.NONE;
            }
            if (id.equals("minecraft:temperature") || id.equals("minecraft:vegetation")) {
                id = id.replace("minecraft:", "minecraft:nether/");
            }
        }
        boolean heat = id.equals("minecraft:nether/temperature");
        if (heat || id.equals("minecraft:nether/vegetation")) {
            Noise known = this.noises.get("old " + id);
            if (known == null) {
                known = this.fns.noise(id).createNether(new Rng.Legacy(this.seed + (heat ? 0L : 1L)));
                this.noises.put("old " + id, known);
            }
            return known;
        }
        return this.plainNoise(id);
    }

    /** A noise as surface rules hear it. */
    public Noise plainNoise(String id) {
        Noise known = this.noises.get(id);
        if (known == null) {
            known = this.fns.noise(id).create(this.random.named(id));
            this.noises.put(id, known);
        }
        return known;
    }

    /** The source each block's own random numbers come from. */
    public Rng.Positional blocks() {
        return this.random;
    }

    /** A source for one purpose, by its name. */
    public Rng.Positional blocks(String name) {
        Rng.Positional known = this.randoms.get(name);
        if (known == null) {
            known = this.random.named(name).positional();
            this.randoms.put(name, known);
        }
        return known;
    }

    public Sampler sampler(Fn f) {
        return this.compiler.sampler(f);
    }

    @Override
    public Rng terrainRandom() {
        return this.legacy ? new Rng.Legacy(this.seed) : this.random.named("minecraft:terrain");
    }

    @Override
    public Rng endIslandRandom() {
        return new Rng.Legacy(this.seed);
    }

    @Override
    public int minY() {
        return this.heights.minY;
    }

    @Override
    public int height() {
        return this.heights.height;
    }

    @Override
    public int seaLevel() {
        return this.heights.seaLevel;
    }
}
