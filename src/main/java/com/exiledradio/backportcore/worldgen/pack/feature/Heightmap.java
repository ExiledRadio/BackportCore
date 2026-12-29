package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * A chunk's heights: of its highest block of any kind, of its ground under water, of what stops a body, with and
 * without leaves. The two {@code _WG} ones stay what they were before any feature.
 */
public final class Heightmap {
    public static final int WORLD_SURFACE_WG = 0;
    public static final int WORLD_SURFACE = 1;
    public static final int OCEAN_FLOOR_WG = 2;
    public static final int OCEAN_FLOOR = 3;
    public static final int MOTION_BLOCKING = 4;
    public static final int MOTION_BLOCKING_NO_LEAVES = 5;
    private static final String[] NAMES = {"WORLD_SURFACE_WG", "WORLD_SURFACE", "OCEAN_FLOOR_WG", "OCEAN_FLOOR", "MOTION_BLOCKING",
            "MOTION_BLOCKING_NO_LEAVES"};

    private final Blocks blocks;
    private final BlockSet body;
    private final BlockSet bodyNoLeaves;
    private final int[][] heights = new int[6][256];

    public Heightmap(Blocks blocks, Tags tags) {
        this.blocks = blocks;
        this.body = tags.blocks("minecraft:blocks_motion_in_heightmap");
        this.bodyNoLeaves = tags.blocks("minecraft:blocks_motion_in_heightmap_no_leaves");
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int type = 1; type < 6; type++) {
                    if (type != OCEAN_FLOOR_WG) {
                        this.heights[type][x << 4 | z] = this.find(type, x, z, blocks.minY + blocks.height - 1);
                    }
                }
            }
        }
        this.heights[WORLD_SURFACE_WG] = this.heights[WORLD_SURFACE].clone();
        this.heights[OCEAN_FLOOR_WG] = this.heights[OCEAN_FLOOR].clone();
    }

    private Heightmap(Blocks blocks, BlockSet body, BlockSet bodyNoLeaves) {
        this.blocks = blocks;
        this.body = body;
        this.bodyNoLeaves = bodyNoLeaves;
    }

    /** These heights over a copy of their blocks. */
    public Heightmap copy(Blocks blocks) {
        Heightmap out = new Heightmap(blocks, this.body, this.bodyNoLeaves);
        for (int i = 0; i < this.heights.length; i++) {
            System.arraycopy(this.heights[i], 0, out.heights[i], 0, 256);
        }
        return out;
    }

    public void write(DataOutput out) throws IOException {
        for (int[] map : this.heights) {
            for (int v : map) {
                out.writeShort(v);
            }
        }
    }

    public static Heightmap read(DataInput in, Blocks blocks, Tags tags) throws IOException {
        Heightmap out = new Heightmap(blocks, tags.blocks("minecraft:blocks_motion_in_heightmap"),
                tags.blocks("minecraft:blocks_motion_in_heightmap_no_leaves"));
        for (int[] map : out.heights) {
            for (int i = 0; i < 256; i++) {
                map[i] = in.readShort();
            }
        }
        return out;
    }

    public static int of(String name) {
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("no such heightmap: " + name);
    }

    private boolean counts(int type, State state) {
        switch (type) {
            case WORLD_SURFACE:
                return !state.air;
            case OCEAN_FLOOR:
                return this.body.has(state);
            case MOTION_BLOCKING:
                return !state.dry() || this.body.has(state);
            default:
                return !state.dry() || this.bodyNoLeaves.has(state);
        }
    }

    private int find(int type, int x, int z, int from) {
        for (int y = from; y >= this.blocks.minY; y--) {
            if (this.blocks.empty(y)) {
                y -= y - this.blocks.minY & 15;
                continue;
            }
            State state = this.blocks.get(x, y, z);
            if (state != State.AIR && this.counts(type, state)) {
                return y + 1;
            }
        }
        return this.blocks.minY;
    }

    /** One above the highest block that counts. */
    public int get(int type, int x, int z) {
        return this.heights[type][(x & 15) << 4 | z & 15];
    }

    void set(int x, int y, int z, State state) {
        int i = (x & 15) << 4 | z & 15;
        for (int type = 1; type < 6; type++) {
            if (type == OCEAN_FLOOR_WG) {
                continue;
            }
            int top = this.heights[type][i];
            if (y <= top - 2) {
                continue;
            }
            if (this.counts(type, state)) {
                if (y >= top) {
                    this.heights[type][i] = y + 1;
                }
            } else if (top - 1 == y) {
                this.heights[type][i] = this.find(type, x, z, y - 1);
            }
        }
    }
}
