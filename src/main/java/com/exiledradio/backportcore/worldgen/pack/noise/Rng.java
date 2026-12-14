package com.exiledradio.backportcore.worldgen.pack.noise;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Random;

/**
 * The random sources today's world generation draws from, as one {@link Random} so 1.12.2's and the backports' code
 * takes them too: {@link Legacy} (the 48-bit one), {@link Xoro} (xoroshiro128++), and {@link Decor}, the one features
 * and carvers draw from, which turns another source's bits into numbers the 48-bit way.
 */
public abstract class Rng extends Random {

    private static final float FLOAT_UNIT = 0x1.0p-24F;
    private static final double DOUBLE_UNIT = 0x1.0p-53;

    private double spare;
    private boolean hasSpare;

    Rng() {
        super(0L);
    }

    /** A new source seeded from this one. */
    public abstract Rng fork();

    /** A maker of sources by position or name, seeded from this one. */
    public abstract Positional positional();

    @Override
    public abstract void setSeed(long seed);

    final void forgetSpare() {
        this.hasSpare = false;
    }

    @Override
    public double nextGaussian() {
        if (this.hasSpare) {
            this.hasSpare = false;
            return this.spare;
        }
        double x;
        double y;
        double r;
        do {
            x = 2.0D * this.nextDouble() - 1.0D;
            y = 2.0D * this.nextDouble() - 1.0D;
            r = x * x + y * y;
        } while (r >= 1.0D || r == 0.0D);
        double m = Math.sqrt(-2.0D * Math.log(r) / r);
        this.spare = y * m;
        this.hasSpare = true;
        return x * m;
    }

    /** Draws and forgets. */
    public void skip(int draws) {
        for (int i = 0; i < draws; i++) {
            this.nextInt();
        }
    }

    public final int between(int min, int maxInclusive) {
        return this.nextInt(maxInclusive - min + 1) + min;
    }

    /** Makes sources by position, name or seed. */
    public abstract static class Positional {
        public abstract Rng at(int x, int y, int z);

        public abstract Rng named(String name);

        public abstract Rng seeded(long seed);

        /** The first float of {@link #at}. */
        public float floatAt(int x, int y, int z) {
            return this.at(x, y, z).nextFloat();
        }
    }

    /** A position's own seed. */
    public static long seedAt(int x, int y, int z) {
        long seed = (long) (x * 3129871) ^ (long) z * 116129781L ^ (long) y;
        seed = seed * seed * 42317861L + seed * 11L;
        return seed >> 16;
    }

    /** The 48-bit source. */
    public static class Legacy extends Rng {
        private long state;

        public Legacy(long seed) {
            this.setSeed(seed);
        }

        @Override
        public void setSeed(long seed) {
            this.state = (seed ^ 25214903917L) & 281474976710655L;
            this.forgetSpare();
        }

        @Override
        protected int next(int bits) {
            this.state = this.state * 25214903917L + 11L & 281474976710655L;
            return (int) (this.state >> 48 - bits);
        }

        @Override
        public Rng fork() {
            return new Legacy(this.nextLong());
        }

        @Override
        public Positional positional() {
            final long seed = this.nextLong();
            return new Positional() {
                @Override
                public Rng at(int x, int y, int z) {
                    return new Legacy(seedAt(x, y, z) ^ seed);
                }

                @Override
                public Rng named(String name) {
                    return new Legacy((long) name.hashCode() ^ seed);
                }

                @Override
                public Rng seeded(long s) {
                    return new Legacy(s);
                }
            };
        }
    }

    /** xoroshiro128++. */
    public static final class Xoro extends Rng {
        private long lo;
        private long hi;

        public Xoro(long seed) {
            this.setSeed(seed);
        }

        public Xoro(long lo, long hi) {
            this.state(lo, hi);
        }

        private void state(long lo, long hi) {
            this.lo = lo;
            this.hi = hi;
            if ((lo | hi) == 0L) {
                this.lo = -7046029254386353131L;
                this.hi = 7640891576956012809L;
            }
        }

        @Override
        public void setSeed(long seed) {
            long l = seed ^ 7640891576956012809L;
            this.state(mix(l), mix(l + -7046029254386353131L));
            this.forgetSpare();
        }

        private static long mix(long z) {
            z = (z ^ z >>> 30) * -4658895280553007687L;
            z = (z ^ z >>> 27) * -7723592293110705685L;
            return z ^ z >>> 31;
        }

        @Override
        public long nextLong() {
            long s0 = this.lo;
            long s1 = this.hi;
            long out = Long.rotateLeft(s0 + s1, 17) + s0;
            s1 ^= s0;
            this.lo = Long.rotateLeft(s0, 49) ^ s1 ^ s1 << 21;
            this.hi = Long.rotateLeft(s1, 28);
            return out;
        }

        @Override
        protected int next(int bits) {
            return (int) (this.nextLong() >>> 64 - bits);
        }

        @Override
        public int nextInt() {
            return (int) this.nextLong();
        }

        @Override
        public int nextInt(int bound) {
            if (bound <= 0) {
                throw new IllegalArgumentException("Bound must be positive");
            }
            long product = (this.nextLong() & 4294967295L) * (long) bound;
            long fraction = product & 4294967295L;
            if (fraction < (long) bound) {
                int start = Integer.remainderUnsigned(~bound + 1, bound);
                while (fraction < (long) start) {
                    product = (this.nextLong() & 4294967295L) * (long) bound;
                    fraction = product & 4294967295L;
                }
            }
            return (int) (product >> 32);
        }

        @Override
        public boolean nextBoolean() {
            return (this.nextLong() & 1L) != 0L;
        }

        @Override
        public float nextFloat() {
            return (float) (this.nextLong() >>> 40) * FLOAT_UNIT;
        }

        @Override
        public double nextDouble() {
            return (double) (this.nextLong() >>> 11) * DOUBLE_UNIT;
        }

        @Override
        public void skip(int draws) {
            for (int i = 0; i < draws; i++) {
                this.nextLong();
            }
        }

        @Override
        public Rng fork() {
            long a = this.nextLong();
            return new Xoro(a, this.nextLong());
        }

        @Override
        public Positional positional() {
            final long l = this.nextLong();
            final long h = this.nextLong();
            return new Positional() {
                @Override
                public Rng at(int x, int y, int z) {
                    return new Xoro(seedAt(x, y, z) ^ l, h);
                }

                @Override
                public float floatAt(int x, int y, int z) {
                    long a = seedAt(x, y, z) ^ l;
                    long b = h;
                    if ((a | b) == 0L) {
                        a = -7046029254386353131L;
                        b = 7640891576956012809L;
                    }
                    return (float) (Long.rotateLeft(a + b, 17) + a >>> 40) * FLOAT_UNIT;
                }

                @Override
                public Rng named(String name) {
                    long[] hash = md5(name);
                    return new Xoro(hash[0] ^ l, hash[1] ^ h);
                }

                @Override
                public Rng seeded(long s) {
                    return new Xoro(s ^ l, s ^ h);
                }
            };
        }
    }

    private static long[] md5(String text) {
        byte[] b;
        try {
            b = MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        long[] out = new long[2];
        for (int i = 0; i < 16; i++) {
            out[i >> 3] = out[i >> 3] << 8 | (long) (b[i] & 255);
        }
        return out;
    }

    /** The source of features and carvers: another source's bits, made into numbers the 48-bit way. */
    public static final class Decor extends Rng {
        private final Rng source;

        public Decor(Rng source) {
            this.source = source;
        }

        @Override
        public void setSeed(long seed) {
            if (this.source != null) {
                this.source.setSeed(seed);
            }
            // Today's keeps the spare gaussian over a new seed here; nothing in world generation draws one after.
        }

        @Override
        protected int next(int bits) {
            return this.source instanceof Legacy ? this.source.next(bits) : (int) (this.source.nextLong() >>> 64 - bits);
        }

        @Override
        public Rng fork() {
            return this.source.fork();
        }

        @Override
        public Positional positional() {
            return this.source.positional();
        }

        /** Seeds it for a chunk's features. */
        public long decoration(long seed, int blockX, int blockZ) {
            this.setSeed(seed);
            long x = this.nextLong() | 1L;
            long z = this.nextLong() | 1L;
            long out = (long) blockX * x + (long) blockZ * z ^ seed;
            this.setSeed(out);
            return out;
        }

        /** Seeds it for one feature of a chunk. */
        public void feature(long decoration, int index, int step) {
            this.setSeed(decoration + (long) index + (long) (10000 * step));
        }

        /** Seeds it for something larger than a chunk: a carver or a structure. */
        public void large(long seed, int chunkX, int chunkZ) {
            this.setSeed(seed);
            long x = this.nextLong();
            long z = this.nextLong();
            this.setSeed((long) chunkX * x ^ (long) chunkZ * z ^ seed);
        }
    }
}
