package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.biome.ChunkBiomes;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.gen.Tags;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * The piece of a world features are put into: the chunk being decorated and the eight around it. Everything outside is
 * air and can't be changed, as in today's game.
 */
public abstract class Region {
    /** Blocks whose data is of another sort than that of others with the same last word. */
    private static final Set<String> ALONE = new HashSet<String>(Arrays.asList("trapped_chest", "ender_chest", "blast_furnace",
            "trial_spawner", "calibrated_sculk_sensor", "structure_block", "test_block", "test_instance_block"));

    /** Something else in the game that grows a kind of plant itself, so a pack's own would stand in it. */
    public interface Grower {
        /** One of the constants here. */
        boolean grows(int plant, PackBiome biome);
    }

    public static final int TREE = 0;
    public static final int CACTUS = 1;
    public static final int FUNGUS = 2;

    /** Null for nothing. */
    protected Grower grower;
    /** While a tree that comes with its own roots is placed: nothing else grows one of those. */
    boolean rooted;

    /** What is above and below the world: air, but not the same block. */
    private static final State VOID = State.of("minecraft:void_air");
    /** The heights the dimension's generator counts from. */
    public final Numbers.Heights heights;
    /** The dimension's own. */
    public final int minY;
    public final int height;
    public final int seaLevel;
    public final long seed;
    public final Tags tags;
    public final Tags fluids;
    public final ChunkBiomes biomes;
    public final int chunkX;
    public final int chunkZ;
    /** The region's own random source, which a few blocks draw from instead of the feature's. */
    public final Rng own;

    protected Region(Numbers.Heights heights, int minY, int height, int seaLevel, long seed, Tags tags, Tags fluids, ChunkBiomes biomes, int chunkX,
            int chunkZ, Rng own) {
        this.heights = heights;
        this.minY = minY;
        this.height = height;
        this.seaLevel = seaLevel;
        this.seed = seed;
        this.tags = tags;
        this.fluids = fluids;
        this.biomes = biomes;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.own = own;
    }

    /** A chunk by its place, or null when it is not one of the nine. */
    protected abstract Blocks blocks(int chunkX, int chunkZ);

    protected abstract Heightmap heightmap(int chunkX, int chunkZ);

    /** What a block entity holds, in the words of today's save files. */
    protected abstract void tile(Pos at, JsonObject tag);

    /** An entity to come with the chunk: its name in today's game and what it saves beside its place. Does nothing by itself. */
    protected void entity(String id, double x, double y, double z, float yaw, JsonObject tag) {
    }

    /** An entity the host made itself, handed to the chunk it stands in. */
    public final void bring(String id, double x, double y, double z, float yaw, JsonObject tag) {
        if (this.canWrite((int) Math.floor(x), (int) Math.floor(z))) {
            this.entity(id, x, y, z, yaw, tag);
        }
    }

    /** A block to look over again once every chunk around is done: water to flow, shapes to join. */
    protected abstract void again(int x, int y, int z);

    /**
     * An entity of a structure template. Its tag still says how it was saved: the host gives it the new place, mirrors
     * and turns it as {@link Turn} does.
     *
     * @param block the block it hangs in, for those that do
     */
    protected void entity(double x, double y, double z, Pos block, JsonObject tag, int mirror, int turns) {
    }

    /** Called after a block has changed. */
    protected void wrote(int x, int y, int z) {
    }

    /** Water or lava that has to flow from here. */
    protected void flow(Pos p) {
        this.again(p.x, p.y, p.z);
    }

    public final State get(int x, int y, int z) {
        Blocks b = this.blocks(x >> 4, z >> 4);
        return this.outside(y) ? VOID : b == null ? State.AIR : b.get(x, y, z);
    }

    public final State get(Pos p) {
        return this.get(p.x, p.y, p.z);
    }

    public final boolean canWrite(int x, int z) {
        return Math.abs((x >> 4) - this.chunkX) <= 1 && Math.abs((z >> 4) - this.chunkZ) <= 1;
    }

    public final boolean set(int x, int y, int z, State state) {
        return this.set(x, y, z, state, true);
    }

    /** @param shapes false to leave the block as it is, whatever comes next to it */
    public final boolean set(int x, int y, int z, State state, boolean shapes) {
        if (!this.canWrite(x, z)) {
            return false;
        }
        if (!this.outside(y)) {
            Blocks b = this.blocks(x >> 4, z >> 4);
            State was = b.get(x, y, z);
            if (state != State.AIR || !was.air || was == state || !clear(b, y)) {
                b.set(x, y, z, state);
            }
            this.heightmap(x >> 4, z >> 4).set(x, y, z, state);
            if (was.hasTile() && !(state.hasTile() && kind(was).equals(kind(state)))) {
                this.tile(new Pos(x, y, z), null);
            }
            this.wrote(x, y, z);
        }
        if (shapes && state.again() != 9) {
            this.again(x, y + state.again(), z);
        }
        return true;
    }

    /** What sort of data a block keeps: one that becomes another of the same sort keeps what is in it. */
    private static String kind(State s) {
        String id = s.block.substring(s.block.indexOf(':') + 1);
        if (id.endsWith("hanging_sign")) {
            return "hanging_sign";
        }
        if (id.endsWith("_skull") || id.endsWith("_head")) {
            return "skull";
        }
        if (id.startsWith("suspicious_")) {
            return "brushable";
        }
        if (id.equals("bee_nest")) {
            return "beehive";
        }
        return ALONE.contains(id) ? id : id.substring(id.lastIndexOf('_') + 1);
    }

    /** Whether the 16 blocks high cube of its chunk a height is in has nothing but air; plain air doesn't replace cave air there. */
    private static boolean clear(Blocks b, int y) {
        for (int i = 0; i < 4096; i++) {
            if (!b.get(i & 15, (y & -16) + (i >> 8), i >> 4 & 15).air) {
                return false;
            }
        }
        return true;
    }

    /** Puts a block straight into its chunk: no heights, no second look, as ores are. The place has to be writable. */
    final void raw(int x, int y, int z, State state) {
        this.blocks(x >> 4, z >> 4).set(x, y, z, state);
        this.wrote(x, y, z);
    }

    public final boolean set(Pos p, State state) {
        return this.set(p.x, p.y, p.z, state, true);
    }

    /** Marks a block to be looked over again. */
    public final void mark(Pos p) {
        if (this.canWrite(p.x, p.z)) {
            this.again(p.x, p.y, p.z);
        }
    }

    /** Marks up to two blocks above, until one is air. */
    public final void markAbove(Pos p) {
        for (int i = 1; i <= 2; i++) {
            Pos up = p.up(i);
            if (this.get(up).air) {
                return;
            }
            this.mark(up);
        }
    }

    /** Gives a block entity its data. */
    public final void data(Pos p, JsonObject tag) {
        if (this.canWrite(p.x, p.z) && !this.outside(p.y)) {
            this.tile(p, tag);
        }
    }

    public final boolean empty(int x, int y, int z) {
        return this.get(x, y, z).air;
    }

    public final boolean empty(Pos p) {
        return this.get(p).air;
    }

    public final boolean outside(int y) {
        return y < this.minY || y >= this.minY + this.height;
    }

    public final int maxY() {
        return this.minY + this.height - 1;
    }

    /** One above the highest block of a kind; see {@link Heightmap}. */
    public final int top(int type, int x, int z) {
        Heightmap h = this.heightmap(x >> 4, z >> 4);
        return h == null ? this.minY : h.get(type, x, z);
    }

    public final PackBiome biome(int x, int y, int z) {
        return this.biomes.at(x, y, z);
    }

    /** Whether another mod grows this kind of plant at a place, so that the pack's isn't placed. */
    final boolean grown(int plant, Pos p) {
        return this.grower != null && !this.rooted && this.grower.grows(plant, this.biome(p));
    }

    public final PackBiome biome(Pos p) {
        return this.biomes.at(p.x, p.y, p.z);
    }

    /** Whether a block is in a tag, {@code minecraft:}'s by its short name. */
    public final boolean in(State state, String tag) {
        return this.tags.blocks(tag).has(state);
    }

    /** Whether a block's fluid is in a tag of fluids. */
    public final boolean fluidIn(State state, String tag) {
        return !state.dry() && this.fluids.get(tag).contains(state.fluid);
    }
}
