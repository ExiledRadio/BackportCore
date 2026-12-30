package com.exiledradio.backportcore.structure;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * The file's blocks in its order, 12 bytes each, and those with data apart: as objects they took 50, and a pack can
 * have tens of millions.
 */
final class PackedBlocks implements Iterable<PackedBlocks.Entry> {
    private long[] positions = new long[16];
    private int[] states = new int[16];
    private final Map<Integer, NBTTagCompound> data = new HashMap<Integer, NBTTagCompound>();
    private int size;

    void add(BlockPos pos, int state, @Nullable NBTTagCompound nbt) {
        if (this.size == this.states.length) {
            resize(this.size * 2);
        }
        this.positions[this.size] = pos.toLong();
        this.states[this.size] = state;
        if (nbt != null) {
            this.data.put(this.size, nbt);
        }
        this.size++;
    }

    private void resize(int length) {
        this.positions = Arrays.copyOf(this.positions, length);
        this.states = Arrays.copyOf(this.states, length);
    }

    /** The last block is in. */
    void trim() {
        resize(Math.max(1, this.size));
    }

    int size() {
        return this.size;
    }

    boolean isEmpty() {
        return this.size == 0;
    }

    @Override
    public Iterator<Entry> iterator() {
        return new Iterator<Entry>() {
            private int at;

            @Override
            public boolean hasNext() {
                return this.at < PackedBlocks.this.size;
            }

            @Override
            public Entry next() {
                if (this.at >= PackedBlocks.this.size) {
                    throw new NoSuchElementException();
                }
                int i = this.at++;
                return new Entry(BlockPos.fromLong(PackedBlocks.this.positions[i]), PackedBlocks.this.states[i], PackedBlocks.this.data.get(i));
            }
        };
    }

    /** One block: where, which entry of the palette, and its data. */
    static final class Entry {
        final BlockPos pos;
        final int state;
        @Nullable
        final NBTTagCompound nbt;

        Entry(BlockPos pos, int state, @Nullable NBTTagCompound nbt) {
            this.pos = pos;
            this.state = state;
            this.nbt = nbt;
        }
    }
}
