package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.asm.StartTick;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import net.minecraft.util.math.MathHelper;
import net.minecraftforge.common.util.Constants.NBT;

/**
 * What a structure file says of its blocks' names, read straight through: the palette, how often each entry is placed
 * and the blocks jigsaws turn into. Nothing else is kept. A file of 14 MB takes hundreds of MB as tags, and packs
 * have thousands of files, which several threads read.
 */
final class StructureNames {
    private static final int MOST_STATES = 1 << 20;

    /** One palette entry. */
    static final class Entry {
        String name = "";
        Map<String, String> props = new LinkedHashMap<String, String>();
    }

    int dataVersion;
    /** {@code palettes}, or the one {@code palette}. */
    final List<List<Entry>> palettes = new ArrayList<List<Entry>>();
    /** By palette index: how many blocks. */
    int[] placed = new int[64];
    /** Jigsaws' {@code final_state}s. */
    final List<String> finalStates = new ArrayList<String>();

    private final DataInputStream in;

    /** @param in the file, gzipped; not closed */
    StructureNames(InputStream in) throws IOException {
        StartTick.poll();
        this.in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(in), 1 << 15));
        if (this.in.readByte() != NBT.TAG_COMPOUND) {
            throw new IOException("Root tag must be a named compound tag");
        }
        skipString();
        List<List<Entry>> one = new ArrayList<List<Entry>>();
        boolean several = false;
        for (int type = this.in.readByte(); type != NBT.TAG_END; type = this.in.readByte()) {
            String name = this.in.readUTF();
            if (type == NBT.TAG_LIST && "blocks".equals(name)) {
                blocks();
            } else if (type == NBT.TAG_LIST && "palette".equals(name)) {
                one.add(palette());
            } else if (type == NBT.TAG_LIST && "palettes".equals(name)) {
                several = true;
                int of = this.in.readByte();
                for (int i = 0, n = this.in.readInt(); i < n; i++) {
                    if (of == NBT.TAG_LIST) {
                        this.palettes.add(palette());
                    } else {
                        skip(of);
                    }
                }
            } else if ("DataVersion".equals(name)) {
                this.dataVersion = number(type);
            } else {
                skip(type);
            }
        }
        if (!several) {
            this.palettes.addAll(one);
        }
    }

    private void blocks() throws IOException {
        int of = this.in.readByte();
        for (int i = 0, n = this.in.readInt(); i < n; i++) {
            if (of != NBT.TAG_COMPOUND) {
                skip(of);
                continue;
            }
            int state = 0;
            for (int type = this.in.readByte(); type != NBT.TAG_END; type = this.in.readByte()) {
                String name = this.in.readUTF();
                if ("state".equals(name)) {
                    state = number(type);
                } else if (type == NBT.TAG_COMPOUND && "nbt".equals(name)) {
                    for (int t = this.in.readByte(); t != NBT.TAG_END; t = this.in.readByte()) {
                        if ("final_state".equals(this.in.readUTF()) && t == NBT.TAG_STRING) {
                            this.finalStates.add(this.in.readUTF());
                        } else {
                            skip(t);
                        }
                    }
                } else {
                    skip(type);
                }
            }
            if (state >= 0 && state < MOST_STATES) {
                if (state >= this.placed.length) {
                    this.placed = Arrays.copyOf(this.placed, Math.max(state + 1, this.placed.length * 2));
                }
                this.placed[state]++;
            }
        }
    }

    private List<Entry> palette() throws IOException {
        int of = this.in.readByte();
        int n = this.in.readInt();
        List<Entry> out = new ArrayList<Entry>();
        for (int i = 0; i < n; i++) {
            Entry e = new Entry();
            if (of == NBT.TAG_COMPOUND) {
                entry(e);
            } else {
                skip(of);
            }
            out.add(e);
        }
        return out;
    }

    /** Some tools write lower-case keys ({@link ModernTemplate} reads both); the usual ones win. */
    private void entry(Entry e) throws IOException {
        boolean named = false;
        boolean usual = false;
        for (int type = this.in.readByte(); type != NBT.TAG_END; type = this.in.readByte()) {
            String key = this.in.readUTF();
            if (type == NBT.TAG_STRING && ("Name".equals(key) || "id".equals(key) && !named)) {
                named |= "Name".equals(key);
                e.name = this.in.readUTF();
            } else if (type == NBT.TAG_COMPOUND && ("Properties".equals(key) || "properties".equals(key) && !usual)) {
                usual |= "Properties".equals(key);
                e.props.clear();
                for (int t = this.in.readByte(); t != NBT.TAG_END; t = this.in.readByte()) {
                    String k = this.in.readUTF();
                    if (t == NBT.TAG_STRING) {
                        e.props.put(k, this.in.readUTF());
                    } else {
                        skip(t);
                        e.props.put(k, "");
                    }
                }
            } else {
                skip(type);
            }
        }
    }

    private int number(int type) throws IOException {
        switch (type) {
            case NBT.TAG_BYTE:
                return this.in.readByte();
            case NBT.TAG_SHORT:
                return this.in.readShort();
            case NBT.TAG_INT:
                return this.in.readInt();
            case NBT.TAG_LONG:
                return (int) this.in.readLong();
            case NBT.TAG_FLOAT:
                return MathHelper.floor(this.in.readFloat());
            case NBT.TAG_DOUBLE:
                return MathHelper.floor(this.in.readDouble());
            default:
                skip(type);
                return 0;
        }
    }

    private void skipString() throws IOException {
        skipBytes(this.in.readUnsignedShort());
    }

    private void skipBytes(long n) throws IOException {
        while (n > 0) {
            int step = this.in.skipBytes((int) Math.min(n, 1 << 20));
            if (step <= 0) {
                // skipBytes may stop early; one read tells whether the file has ended.
                if (this.in.read() < 0) {
                    throw new EOFException();
                }
                step = 1;
            }
            n -= step;
        }
    }

    private void skip(int type) throws IOException {
        switch (type) {
            case NBT.TAG_BYTE:
                skipBytes(1);
                break;
            case NBT.TAG_SHORT:
                skipBytes(2);
                break;
            case NBT.TAG_INT:
            case NBT.TAG_FLOAT:
                skipBytes(4);
                break;
            case NBT.TAG_LONG:
            case NBT.TAG_DOUBLE:
                skipBytes(8);
                break;
            case NBT.TAG_BYTE_ARRAY:
                skipBytes(this.in.readInt());
                break;
            case NBT.TAG_STRING:
                skipString();
                break;
            case NBT.TAG_LIST: {
                int of = this.in.readByte();
                for (int i = 0, n = this.in.readInt(); i < n; i++) {
                    skip(of);
                }
                break;
            }
            case NBT.TAG_COMPOUND:
                for (int t = this.in.readByte(); t != NBT.TAG_END; t = this.in.readByte()) {
                    skipString();
                    skip(t);
                }
                break;
            case NBT.TAG_INT_ARRAY:
                skipBytes(4L * this.in.readInt());
                break;
            case 12: // an array of longs
                skipBytes(8L * this.in.readInt());
                break;
            case NBT.TAG_END:
                break;
            default:
                throw new IOException("No tag of type " + type);
        }
    }
}
