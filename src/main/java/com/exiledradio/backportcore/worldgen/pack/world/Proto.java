package com.exiledradio.backportcore.worldgen.pack.world;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.feature.Heightmap;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A chunk on its way into the world: its blocks, and what the decoration of the nine chunks around put into it. */
public final class Proto {
    /** Every chunk around, and itself, has been decorated. */
    static final int ALL = 511;

    public final Blocks blocks;
    final Heightmap heights;
    /** Block entities' data, as today's save files write it. */
    public final Map<Pos, JsonObject> tiles = new LinkedHashMap<Pos, JsonObject>();
    public final List<JsonObject> entities = new ArrayList<JsonObject>();
    /** Blocks to look over once the chunks around are in the world. */
    public final List<Pos> again = new ArrayList<Pos>();
    /** A bit for each chunk around whose decoration is in here; see {@link #bit}. */
    int applied;
    /** Whether it differs from what is on disk. */
    boolean changed;

    Proto(Blocks blocks, Tags tags) {
        this(blocks, new Heightmap(blocks, tags));
        BitSet flows = blocks.flowing();
        for (int i = flows.nextSetBit(0); i >= 0; i = flows.nextSetBit(i + 1)) {
            int column = i / blocks.height;
            this.again.add(new Pos((blocks.chunkX << 4) + (column >> 4), blocks.minY + i % blocks.height, (blocks.chunkZ << 4) + (column & 15)));
        }
    }

    private Proto(Blocks blocks, Heightmap heights) {
        this.blocks = blocks;
        this.heights = heights;
    }

    /** The bit of the chunk {@code dx}, {@code dz} (-1 to 1) from this one. */
    static int bit(int dx, int dz) {
        return 1 << (dx + 1) * 3 + dz + 1;
    }

    /** About what it takes in memory, its block entities left out. */
    long bytes() {
        return this.blocks.bytes() + 6500L;
    }

    /** The same blocks, for a decoration that may read but not change them. */
    Proto copy() {
        Blocks b = this.blocks.copy();
        return new Proto(b, this.heights.copy(b));
    }

    void write(DataOutputStream out) throws IOException {
        out.writeShort(this.applied);
        Map<State, Integer> palette = new LinkedHashMap<State, Integer>();
        Blocks b = this.blocks;
        int[] runs = new int[1024];
        int n = 0;
        State last = null;
        int count = 0;
        for (int i = 0; i <= 256 * b.height; i++) {
            State s = i == 256 * b.height ? null : b.at(i / b.height, i % b.height);
            if (s == last) {
                count++;
                continue;
            }
            if (last != null) {
                Integer id = palette.get(last);
                if (id == null) {
                    id = palette.size();
                    palette.put(last, id);
                }
                if (n + 2 > runs.length) {
                    runs = Arrays.copyOf(runs, n * 2);
                }
                runs[n++] = id;
                runs[n++] = count;
            }
            last = s;
            count = 1;
        }
        out.writeInt(b.minY);
        out.writeInt(b.height);
        out.writeInt(palette.size());
        for (State s : palette.keySet()) {
            out.writeUTF(s.toString());
        }
        out.writeInt(n);
        for (int i = 0; i < n; i++) {
            var(out, runs[i]);
        }
        this.heights.write(out);
        out.writeInt(this.tiles.size());
        for (Map.Entry<Pos, JsonObject> e : this.tiles.entrySet()) {
            pos(out, e.getKey());
            text(out, e.getValue().toString());
        }
        out.writeInt(this.entities.size());
        for (JsonObject e : this.entities) {
            text(out, e.toString());
        }
        out.writeInt(this.again.size());
        for (Pos p : this.again) {
            pos(out, p);
        }
    }

    /** One above the highest block a heightmap counts; x and z from 0 to 15. */
    public int top(int type, int x, int z) {
        return this.heights.get(type, x, z);
    }

    /** @return null where the world's heights are no longer those it was made with */
    static Proto read(DataInputStream in, int chunkX, int chunkZ, int minY, int height, Tags tags) throws IOException {
        int applied = in.readShort();
        if (in.readInt() != minY || in.readInt() != height) {
            return null;
        }
        State[] palette = new State[in.readInt()];
        for (int i = 0; i < palette.length; i++) {
            palette[i] = State.parse(in.readUTF());
        }
        Blocks b = new Blocks(chunkX, chunkZ, minY, height);
        int n = in.readInt();
        int at = 0;
        for (int i = 0; i < n; i += 2) {
            State s = palette[var(in)];
            int count = var(in);
            for (int end = at + count; at < end; at++) {
                b.put(at / height, at % height, s);
            }
        }
        Proto out = new Proto(b, Heightmap.read(in, b, tags));
        out.applied = applied;
        JsonParser json = new JsonParser();
        for (int i = in.readInt(); i > 0; i--) {
            Pos p = pos(in);
            out.tiles.put(p, json.parse(text(in)).getAsJsonObject());
        }
        for (int i = in.readInt(); i > 0; i--) {
            out.entities.add(json.parse(text(in)).getAsJsonObject());
        }
        for (int i = in.readInt(); i > 0; i--) {
            out.again.add(pos(in));
        }
        return out;
    }

    private static void var(DataOutputStream out, int v) throws IOException {
        while ((v & ~127) != 0) {
            out.writeByte(v & 127 | 128);
            v >>>= 7;
        }
        out.writeByte(v);
    }

    private static int var(DataInputStream in) throws IOException {
        int v = 0;
        for (int shift = 0; ; shift += 7) {
            int b = in.readByte();
            v |= (b & 127) << shift;
            if (b >= 0) {
                return v;
            }
        }
    }

    private static void pos(DataOutputStream out, Pos p) throws IOException {
        out.writeInt(p.x);
        out.writeInt(p.y);
        out.writeInt(p.z);
    }

    private static Pos pos(DataInputStream in) throws IOException {
        int x = in.readInt();
        int y = in.readInt();
        return new Pos(x, y, in.readInt());
    }

    private static void text(DataOutputStream out, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        out.writeInt(b.length);
        out.write(b);
    }

    private static String text(DataInputStream in) throws IOException {
        byte[] b = new byte[in.readInt()];
        in.readFully(b);
        return new String(b, StandardCharsets.UTF_8);
    }
}
