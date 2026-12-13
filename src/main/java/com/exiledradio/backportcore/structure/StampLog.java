package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Collections;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The chunks of a world whose structures went in as they were decorated ({@link StructureSteps#stamp}): they must not
 * be built again when the chunk is populated, which can be after a restart. Only chunks a structure reaches, eight
 * bytes each, appended to {@code data/backportcore_structure_chunks.dat} before the chunk gets its first block, so a
 * crash can leave a chunk listed and not yet written (it is decorated, and listed, again), never the reverse.
 */
final class StampLog {

    private final Set<Long> chunks = Collections.newSetFromMap(new ConcurrentHashMap<Long, Boolean>());
    private final File file;
    @Nullable
    private FileOutputStream out;
    private boolean failed;
    /** Regions no thread is using: each decorating thread takes one for a chunk and puts it back. */
    private final Queue<DecorationRegion> regions = new ConcurrentLinkedQueue<DecorationRegion>();
    private final AtomicInteger made = new AtomicInteger();

    StampLog(WorldServer world) {
        this(new File(new File(world.getChunkSaveLocation(), "data"), "backportcore_structure_chunks.dat"));
    }

    StampLog(File file) {
        this.file = file;
        if (file.isFile()) {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
                while (true) {
                    this.chunks.add(in.readLong());
                }
            } catch (EOFException end) {
                // All read; a half-written last entry is cut off before the next one (add).
            } catch (IOException e) {
                BackportCore.LOGGER.error("Could not read {}; structures at the edge of the explored land may be built twice.", file, e);
            }
        }
    }

    DecorationRegion region(WorldServer world, DecorationRegion.Target target) {
        DecorationRegion region = this.regions.poll();
        if (region == null) {
            this.made.incrementAndGet();
            return new DecorationRegion(world, target);
        }
        region.aim(target);
        return region;
    }

    void giveBack(DecorationRegion region) {
        region.aim(null);
        this.regions.add(region);
    }

    int regionsMade() {
        return this.made.get();
    }

    boolean contains(int cx, int cz) {
        return this.chunks.contains(ChunkPos.asLong(cx, cz));
    }

    void add(int cx, int cz) {
        long key = ChunkPos.asLong(cx, cz);
        if (!this.chunks.add(key)) {
            return;
        }
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) {
            b[i] = (byte) (key >>> (56 - 8 * i));
        }
        synchronized (this) {
            if (this.failed) {
                return;
            }
            try {
                if (this.out == null) {
                    this.file.getParentFile().mkdirs();
                    long length = this.file.length();
                    if (length % 8L != 0L) {
                        try (RandomAccessFile f = new RandomAccessFile(this.file, "rw")) {
                            f.setLength(length - length % 8L);
                        }
                    }
                    this.out = new FileOutputStream(this.file, true);
                }
                this.out.write(b);
            } catch (IOException e) {
                this.failed = true;
                BackportCore.LOGGER.error("Could not write {}.", this.file, e);
            }
        }
    }

    synchronized void close() {
        this.regions.clear();
        if (this.out != null) {
            try {
                this.out.close();
            } catch (IOException e) {
                BackportCore.LOGGER.debug("Closing {}", this.file, e);
            }
            this.out = null;
        }
    }
}
