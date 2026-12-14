package com.exiledradio.backportcore.worldgen.pack.density;

import com.exiledradio.backportcore.worldgen.pack.noise.Noise;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Turns density functions into samplers for one seed. References are put in place, every {@code cache} of the same
 * input shares one cell, and a function that does not vary along an axis is worked out once along it. All three change
 * the last bits of values, so they are done where today's game does them.
 */
public final class Compiler {

    /** What depends on the world: its noises, its random source and its heights. */
    public interface World {
        Noise noise(String id);

        Rng terrainRandom();

        Rng endIslandRandom();

        int minY();

        int height();

        int seaLevel();
    }

    private static final class Cached extends Fn {
        final Fn in;
        final Sampler sampler;

        Cached(Fn in, Sampler sampler) {
            this.in = in;
            this.sampler = sampler;
        }

        @Override
        Range findRange() {
            return this.in.range();
        }

        @Override
        int findAxes() {
            return this.in.axes();
        }

        @Override
        Sampler compile(Compiler c) {
            return this.sampler;
        }
    }

    private static final class CacheSampler extends Sampler {
        final int id;
        final Sampler in;

        CacheSampler(int id, Sampler in) {
            this.id = id;
            this.in = in;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            c.cachedFill(this.id, this.in, out, v);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return c.cachedAt(this.id, this.in, x, y, z);
        }
    }

    final World world;
    private final Map<Fn, Sampler> ready = new IdentityHashMap<Fn, Sampler>();
    private final Map<Fn, Sampler> compiled = new IdentityHashMap<Fn, Sampler>();
    private final Map<Fn, Fn> prepared = new IdentityHashMap<Fn, Fn>();
    private final Map<Fn, Fn> inlined = new IdentityHashMap<Fn, Fn>();
    private final Map<Integer, Map<Fn, Fn>> sliced = new HashMap<Integer, Map<Fn, Fn>>();
    private int nextCache;

    private final Fn.Rule inline = new Fn.Rule() {
        @Override
        public Fn rewrite(Fn f) {
            Fn done = Compiler.this.inlined.get(f);
            if (done == null) {
                Fn at = f;
                while (at instanceof Ops.Ref) {
                    at = ((Ops.Ref) at).target();
                }
                done = at instanceof Ops.Cache ? Compiler.this.prepare((Ops.Cache) at) : at.rewriteInside(this);
                Compiler.this.inlined.put(f, done);
            }
            return done;
        }
    };

    public Compiler(World world) {
        this.world = world;
    }

    public synchronized Sampler sampler(Fn f) {
        Sampler s = this.ready.get(f);
        if (s == null) {
            s = this.compile(this.optimize(f));
            this.ready.put(f, s);
        }
        return s;
    }

    /** Compiles a part of a function; the same part once. */
    Sampler compile(Fn f) {
        Sampler s = this.compiled.get(f);
        if (s == null) {
            s = f.compile(this);
            this.compiled.put(f, s);
        }
        return s;
    }

    private Fn optimize(Fn f) {
        return this.slice(Fn.ALL).rewrite(this.inline.rewrite(f));
    }

    private Fn prepare(Ops.Cache cache) {
        Fn done = this.prepared.get(cache.of[0]);
        if (done == null) {
            int id = this.nextCache++;
            Fn in = this.optimize(cache.of[0]);
            done = new Cached(in, new CacheSampler(id, this.compile(in)));
            this.prepared.put(cache.of[0], done);
        }
        return done;
    }

    private Fn.Rule slice(final int parent) {
        return new Fn.Rule() {
            @Override
            public Fn rewrite(Fn f) {
                if (f.isConstant()) {
                    return f;
                }
                Map<Fn, Fn> known = Compiler.this.sliced.get(parent);
                if (known == null) {
                    known = new IdentityHashMap<Fn, Fn>();
                    Compiler.this.sliced.put(parent, known);
                }
                Fn done = known.get(f);
                if (done == null) {
                    int axes = f.axes();
                    if (axes == parent) {
                        done = f.rewriteInside(this);
                    } else {
                        done = without(f.rewriteInside(Compiler.this.slice(axes)), parent & ~axes);
                    }
                    known.put(f, done);
                }
                return done;
            }
        };
    }

    private static Fn without(Fn f, int axes) {
        for (Fn at = f; at instanceof Ops.Slice; at = ((Ops.Slice) at).of[0]) {
            axes &= ~((Ops.Slice) at).axis;
        }
        if ((axes & Fn.X) != 0) {
            f = new Ops.Slice(Fn.X, 0, f);
        }
        if ((axes & Fn.Z) != 0) {
            f = new Ops.Slice(Fn.Z, 0, f);
        }
        if ((axes & Fn.Y) != 0) {
            f = new Ops.Slice(Fn.Y, 0, f);
        }
        return f;
    }
}
