package com.exiledradio.backportcore.join;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.Entity;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializer;
import net.minecraft.network.datasync.DataSerializers;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Entity data as it goes over the wire: each entry's index, serializer and bytes, read without an entity.
 *
 * @since 1.9.0
 */
final class Metadata {

    static final int BYTE = 0;
    static final int VARINT = 1;
    static final int STRING = 3;
    static final int BOOLEAN = 6;
    static final int BLOCK_STATE = 12;

    static final class Entry {
        final int type;
        /** The value as {@link DataSerializer#read} gives it. */
        final Object value;
        final byte[] bytes;

        Entry(int type, Object value, byte[] bytes) {
            this.type = type;
            this.value = value;
            this.bytes = bytes;
        }
    }

    final Map<Integer, Entry> entries = new LinkedHashMap<Integer, Entry>();

    /** @param in read up to and with the closing 255 */
    static Metadata read(PacketBuffer in) throws IOException {
        Metadata out = new Metadata();
        int index;
        while ((index = in.readUnsignedByte()) != 255) {
            int type = in.readVarInt();
            DataSerializer<?> serializer = DataSerializers.getSerializer(type);
            if (serializer == null) {
                throw new IOException("unknown entity data serializer " + type);
            }
            int start = in.readerIndex();
            Object value = serializer.read(in);
            byte[] bytes = new byte[in.readerIndex() - start];
            in.getBytes(start, bytes);
            out.entries.put(index, new Entry(type, value, bytes));
        }
        return out;
    }

    /** Exchanges the block states, and leaves out what the client has no reader for. */
    Metadata translate(ClientView view) {
        Metadata out = new Metadata();
        for (Map.Entry<Integer, Entry> e : this.entries.entrySet()) {
            Entry x = e.getValue();
            if (x.type > 13 && !view.serializer(x.type)) {
                continue;
            }
            if (x.type == BLOCK_STATE) {
                int id = new PacketBuffer(Unpooled.wrappedBuffer(x.bytes)).readVarInt();
                if (id != 0) {
                    x = varint(BLOCK_STATE, view.stateId(id));
                }
            }
            out.entries.put(e.getKey(), x);
        }
        return out;
    }

    /** Leaves out every entry past an index: what a nearest entity does not have. */
    Metadata upTo(int last) {
        Iterator<Integer> it = this.entries.keySet().iterator();
        while (it.hasNext()) {
            if (it.next() > last) {
                it.remove();
            }
        }
        return this;
    }

    Metadata put(int index, Entry e) {
        this.entries.put(index, e);
        return this;
    }

    void write(PacketBuffer out) {
        for (Map.Entry<Integer, Entry> e : this.entries.entrySet()) {
            out.writeByte(e.getKey());
            out.writeVarInt(e.getValue().type);
            out.writeBytes(e.getValue().bytes);
        }
        out.writeByte(255);
    }

    static Entry varint(int type, int value) {
        PacketBuffer b = new PacketBuffer(Unpooled.buffer(5));
        b.writeVarInt(value);
        return new Entry(type, value, bytes(b));
    }

    static Entry bits(int value) {
        return new Entry(BYTE, (byte) value, new byte[] {(byte) value});
    }

    static Entry yes() {
        return new Entry(BOOLEAN, true, new byte[] {1});
    }

    static Entry string(String s) {
        PacketBuffer b = new PacketBuffer(Unpooled.buffer());
        b.writeString(s);
        return new Entry(STRING, s, bytes(b));
    }

    private static byte[] bytes(ByteBuf b) {
        byte[] out = new byte[b.readableBytes()];
        b.readBytes(out);
        return out;
    }

    // ---- which entries a class has

    private static final Map<Class<?>, Integer> LAST = new HashMap<Class<?>, Integer>();

    /** @return the last index an entity class (with what it extends) registers, from its {@code DataParameter} fields */
    static synchronized int last(Class<?> c) {
        Integer known = LAST.get(c);
        if (known == null) {
            int last = 5;
            for (Class<?> k = c; k != null && Entity.class.isAssignableFrom(k); k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) && DataParameter.class.isAssignableFrom(f.getType())) {
                        try {
                            f.setAccessible(true);
                            DataParameter<?> p = (DataParameter<?>) f.get(null);
                            if (p != null) {
                                last = Math.max(last, p.getId());
                            }
                        } catch (IllegalAccessException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                }
            }
            known = last;
            LAST.put(c, known);
        }
        return known;
    }
}
