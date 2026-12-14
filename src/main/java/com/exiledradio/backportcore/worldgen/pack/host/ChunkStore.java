package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.worldgen.pack.world.Pipeline;
import net.minecraft.world.chunk.storage.RegionFile;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** The chunks a pack's dimension has begun but not finished, in region files of their own beside its {@code region}. */
final class ChunkStore implements Pipeline.Store {
    private final File folder;
    private final Map<Long, RegionFile> open = new HashMap<Long, RegionFile>();

    ChunkStore(File folder) {
        this.folder = folder;
    }

    private RegionFile region(int x, int z, boolean make) {
        long key = (long) (x >> 5) << 32 | (long) (z >> 5) & 4294967295L;
        RegionFile r = this.open.get(key);
        if (r == null) {
            File file = new File(this.folder, "r." + (x >> 5) + "." + (z >> 5) + ".mca");
            if (!make && !file.isFile()) {
                return null;
            }
            this.folder.mkdirs();
            if (this.open.size() >= 64) {
                this.close();
            }
            r = new RegionFile(file);
            this.open.put(key, r);
        }
        return r;
    }

    @Override
    public byte[] load(int x, int z) {
        RegionFile r = this.region(x, z, false);
        if (r == null || !r.isChunkSaved(x & 31, z & 31)) {
            return null;
        }
        try (DataInputStream in = r.getChunkDataInputStream(x & 31, z & 31)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 15);
            byte[] part = new byte[8192];
            for (int n = in.read(part); n > 0; n = in.read(part)) {
                out.write(part, 0, n);
            }
            return out.size() <= 1 ? null : out.toByteArray();
        } catch (IOException e) {
            BackportCore.LOGGER.warn("Chunk {} {} of {} can't be read; it is made anew.", x, z, this.folder, e);
            return null;
        }
    }

    @Override
    public void save(int x, int z, byte[] data) {
        try (DataOutputStream out = this.region(x, z, true).getChunkDataOutputStream(x & 31, z & 31)) {
            out.write(data);
        } catch (IOException e) {
            BackportCore.LOGGER.error("Chunk {} {} can't be saved to {}.", x, z, this.folder, e);
        }
    }

    @Override
    public void done(int x, int z) {
        RegionFile r = this.region(x, z, false);
        if (r != null && r.isChunkSaved(x & 31, z & 31)) {
            this.save(x, z, new byte[1]);
        }
    }

    void close() {
        for (RegionFile r : this.open.values()) {
            try {
                r.close();
            } catch (IOException e) {
                BackportCore.LOGGER.debug("Closing a region of {}", this.folder, e);
            }
        }
        this.open.clear();
    }
}
