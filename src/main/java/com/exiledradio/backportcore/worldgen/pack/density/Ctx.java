package com.exiledradio.backportcore.worldgen.pack.density;

import java.util.Arrays;

/** One piece of work's caches and scratch arrays. Not for two threads at once. */
public final class Ctx {

    private static final class Cell {
        Volume volume;
        float[] values;
        long key;
        float value = Float.NaN;
    }

    private final boolean caching;
    private Cell[] cells = new Cell[0];
    private final float[][][] spare = new float[32][][];
    private final int[] spares = new int[32];

    /** What structures add to the terrain, or null. */
    public Sampler beard;

    public Ctx() {
        this(true);
    }

    public Ctx(boolean caching) {
        this.caching = caching;
    }

    float[] take(int size) {
        int bits = size <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros(size - 1);
        int left = this.spares[bits];
        if (left > 0) {
            this.spares[bits] = left - 1;
            float[] out = this.spare[bits][left - 1];
            this.spare[bits][left - 1] = null;
            return out;
        }
        return new float[1 << bits];
    }

    void give(float[] array) {
        int bits = 31 - Integer.numberOfLeadingZeros(array.length);
        if (bits > 20) {
            return;
        }
        float[][] row = this.spare[bits];
        int n = this.spares[bits];
        if (row == null) {
            row = this.spare[bits] = new float[8][];
        } else if (n == row.length) {
            if (n >= 1024) {
                return;
            }
            row = this.spare[bits] = Arrays.copyOf(row, n * 2);
        }
        row[n] = array;
        this.spares[bits] = n + 1;
    }

    private Cell cell(int id) {
        if (id >= this.cells.length) {
            int was = this.cells.length;
            this.cells = Arrays.copyOf(this.cells, (id + 16) & ~15);
            for (int i = was; i < this.cells.length; i++) {
                this.cells[i] = new Cell();
            }
        }
        return this.cells[id];
    }

    void cachedFill(int id, Sampler in, float[] out, Volume v) {
        if (!this.caching) {
            in.fill(this, out, v);
            return;
        }
        Cell cell = this.cell(id);
        if (cell.values == null || !v.same(cell.volume)) {
            if (cell.values != null) {
                this.give(cell.values);
            }
            cell.volume = v;
            cell.values = this.take(v.size);
            in.fill(this, cell.values, v);
        }
        System.arraycopy(cell.values, 0, out, 0, v.size);
    }

    float cachedAt(int id, Sampler in, int x, int y, int z) {
        if (!this.caching) {
            return in.at(this, x, y, z);
        }
        Cell cell = this.cell(id);
        long key = ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (long) y & 0xFFFL;
        if (cell.key == key && !Float.isNaN(cell.value)) {
            return cell.value;
        }
        if (cell.values != null) {
            int i = cell.volume.indexOf(x, y, z);
            if (i >= 0) {
                return cell.values[i];
            }
        }
        float value = in.at(this, x, y, z);
        cell.key = key;
        cell.value = value;
        return value;
    }

    public void clear() {
        for (Cell cell : this.cells) {
            if (cell.values != null) {
                this.give(cell.values);
                cell.values = null;
            }
            cell.value = Float.NaN;
        }
    }
}
