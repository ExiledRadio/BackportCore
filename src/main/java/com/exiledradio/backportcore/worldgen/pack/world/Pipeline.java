package com.exiledradio.backportcore.worldgen.pack.world;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.feature.Decorator;
import com.exiledradio.backportcore.worldgen.pack.feature.Heightmap;
import com.exiledradio.backportcore.worldgen.pack.feature.Region;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import com.google.gson.JsonObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/**
 * Makes a dimension's chunks. Terrain is made by worker threads, ahead of what is asked for; the thread that asks
 * decorates. A chunk is done when it and the eight around it are decorated, so nothing is ever written into a chunk
 * already in the world.
 *
 * <p>Chunks some neighbor has been decorated into wait here for the rest. {@link #save} keeps them for the next start;
 * without that a chunk is made anew from the seed, and what its decorated neighbors had put into it is put in again.
 */
public final class Pipeline {

    /** Keeps waiting chunks on disk. Called by the thread that asks for chunks. */
    public interface Store {
        /** @return what was saved, or null */
        byte[] load(int chunkX, int chunkZ);

        void save(int chunkX, int chunkZ, byte[] data);

        /** The chunk is in the world now. */
        void done(int chunkX, int chunkZ);
    }

    /** What structures there are, as a chunk is decorated and as its terrain is made. */
    public interface Structures extends Decorator.Structures {
        /** @return what they add to the ground of a chunk, or null; asked by the thread that asks for chunks */
        Sampler beard(int chunkX, int chunkZ);
    }

    private final Level level;
    private final ExecutorService workers;
    private final Structures structures;
    private final Decorator.Failures failures;
    private final Store store;
    private final int most;
    private final Map<Long, Future<Proto>> held = new HashMap<Long, Future<Proto>>();

    /** @param most how many chunks may wait in memory */
    public Pipeline(Level level, ExecutorService workers, Structures structures, Decorator.Failures failures, Store store, int most) {
        this.level = level;
        this.workers = workers;
        this.structures = structures;
        this.failures = failures;
        this.store = store;
        this.most = most;
    }

    static long key(int x, int z) {
        return (long) x << 32 | (long) z & 4294967295L;
    }

    private Future<Proto> ask(final int x, final int z) {
        long key = key(x, z);
        Future<Proto> f = this.held.get(key);
        if (f == null) {
            final byte[] saved = this.store == null ? null : this.store.load(x, z);
            final Sampler beard = saved != null || this.structures == null ? null : this.structures.beard(x, z);
            f = this.workers.submit(new Callable<Proto>() {
                @Override
                public Proto call() throws IOException {
                    return Pipeline.this.make(x, z, saved, beard);
                }
            });
            this.held.put(key, f);
        }
        return f;
    }

    private Proto make(int x, int z, byte[] saved, Sampler beard) throws IOException {
        if (saved != null) {
            Proto p = Proto.read(new DataInputStream(new ByteArrayInputStream(saved)), x, z, this.level.minY, this.level.height, this.level.features.blocks);
            if (p != null) {
                return p;
            }
        }
        return new Proto(this.level.ground().chunk(x, z, beard), this.level.features.blocks);
    }

    private Proto get(int x, int z) {
        try {
            return this.ask(x, z).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            this.held.remove(key(x, z));
            throw new IllegalStateException("chunk " + x + " " + z + " of " + this.level.id, e.getCause());
        }
    }

    /** Starts on the terrain around a chunk, the nearest first. */
    public void ahead(int x, int z, int radius) {
        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz += Math.abs(dx) == r || r == 0 ? 1 : 2 * r) {
                    this.ask(x + dx, z + dz);
                }
            }
        }
    }

    /** @return the finished chunk, which is the caller's from now on */
    public Proto finish(int x, int z) {
        this.ahead(x, z, 2);
        Proto p = this.get(x, z);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((p.applied & Proto.bit(dx, dz)) == 0) {
                    this.decorate(x + dx, z + dz);
                }
            }
        }
        this.held.remove(key(x, z));
        if (this.store != null) {
            this.store.done(x, z);
        }
        this.trim(x, z);
        return p;
    }

    private void decorate(int x, int z) {
        Proto[] around = new Proto[9];
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Proto p = this.get(x + dx, z + dz);
                // This decoration is in there already: let it run again for the others' sake.
                around[(dx + 1) * 3 + dz + 1] = (p.applied & Proto.bit(-dx, -dz)) != 0 ? p.copy() : p;
            }
        }
        this.level.decorator.decorate(new Area(this.level, around, x, z), this.structures, this.failures);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Proto p = around[(dx + 1) * 3 + dz + 1];
                p.applied |= Proto.bit(-dx, -dz);
                p.changed = true;
            }
        }
    }

    /** Puts the chunks that wait on disk as they are now. */
    public void save() {
        if (this.store == null) {
            return;
        }
        for (Map.Entry<Long, Future<Proto>> e : this.held.entrySet()) {
            this.save(e.getKey(), e.getValue());
        }
    }

    private void save(long key, Future<Proto> f) {
        Proto p = done(f);
        if (p == null || !p.changed || this.store == null) {
            return;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(1 << 15);
        try {
            p.write(new DataOutputStream(bytes));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        this.store.save((int) (key >> 32), (int) key, bytes.toByteArray());
        p.changed = false;
    }

    private static Proto done(Future<Proto> f) {
        if (!f.isDone()) {
            return null;
        }
        try {
            return f.get();
        } catch (InterruptedException e) {
            return null;
        } catch (ExecutionException e) {
            return null;
        }
    }

    /** Lets the farthest chunks go when too many wait. */
    private void trim(final int x, final int z) {
        if (this.held.size() <= this.most) {
            return;
        }
        List<Long> far = new ArrayList<Long>(this.held.keySet());
        Collections.sort(far, new Comparator<Long>() {
            private int away(long key) {
                return Math.max(Math.abs((int) (key >> 32) - x), Math.abs((int) key - z));
            }

            @Override
            public int compare(Long a, Long b) {
                return Integer.compare(this.away(b), this.away(a));
            }
        });
        for (int i = 0; i < far.size() && this.held.size() > this.most * 3 / 4; i++) {
            Future<Proto> f = this.held.get(far.get(i));
            if (f.isDone() && (this.store != null || done(f) == null || !done(f).changed)) {
                this.save(far.get(i), f);
                this.held.remove(far.get(i));
            }
        }
    }

    /** Lets every chunk go that can be read or made again: nobody is near. Called by the thread that asks for chunks. */
    public void rest() {
        for (Long key : new ArrayList<Long>(this.held.keySet())) {
            Future<Proto> f = this.held.get(key);
            if (f.isDone() && (this.store != null || done(f) == null || !done(f).changed)) {
                this.save(key, f);
                this.held.remove(key);
            }
        }
    }

    /** About what the waiting chunks take in memory. */
    public long bytes() {
        long n = 0L;
        for (Future<Proto> f : this.held.values()) {
            Proto p = done(f);
            n += p == null ? 50000L : p.bytes();
        }
        return n;
    }

    public int waiting() {
        return this.held.size();
    }

    /** The nine chunks a decoration sees. */
    private static final class Area extends Region {
        private final Proto[] around;

        Area(Level level, Proto[] around, int x, int z) {
            super(level.ground().heights(), level.minY, level.height, level.seaLevel(), level.seed, level.features.blocks, level.features.fluids,
                    level.ground().biomes(), x, z, level.ground().region(x, z));
            this.around = around;
            this.grower = level.grower;
        }

        private Proto proto(int x, int z) {
            int dx = x - this.chunkX + 1;
            int dz = z - this.chunkZ + 1;
            return dx < 0 || dx > 2 || dz < 0 || dz > 2 ? null : this.around[dx * 3 + dz];
        }

        @Override
        protected Blocks blocks(int x, int z) {
            Proto p = this.proto(x, z);
            return p == null ? null : p.blocks;
        }

        @Override
        protected Heightmap heightmap(int x, int z) {
            Proto p = this.proto(x, z);
            return p == null ? null : p.heights;
        }

        @Override
        protected void tile(Pos at, JsonObject tag) {
            Proto p = this.proto(at.x >> 4, at.z >> 4);
            if (tag == null) {
                p.tiles.remove(at);
            } else {
                p.tiles.put(at, tag);
            }
        }

        @Override
        protected void entity(String id, double x, double y, double z, float yaw, JsonObject tag) {
            JsonObject e = new JsonObject();
            e.addProperty("id", id);
            e.addProperty("yaw", yaw);
            e.add("tag", tag);
            this.entity(x, y, z, e);
        }

        @Override
        protected void entity(double x, double y, double z, Pos block, JsonObject tag, int mirror, int turns) {
            JsonObject e = new JsonObject();
            e.addProperty("block_x", block.x);
            e.addProperty("block_y", block.y);
            e.addProperty("block_z", block.z);
            e.addProperty("mirror", mirror);
            e.addProperty("turns", turns);
            e.add("tag", tag);
            this.entity(x, y, z, e);
        }

        private void entity(double x, double y, double z, JsonObject e) {
            e.addProperty("x", x);
            e.addProperty("y", y);
            e.addProperty("z", z);
            Proto p = this.proto((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
            if (p != null) {
                p.entities.add(e);
            }
        }

        @Override
        protected void again(int x, int y, int z) {
            if (!this.outside(y)) {
                this.proto(x >> 4, z >> 4).again.add(new Pos(x, y, z));
            }
        }
    }
}
