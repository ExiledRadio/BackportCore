package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

/**
 * One chunk's built-in waterlogging: which positions hold a liquid beside their block. Without Fluidlogged API only (see
 * {@link BuiltinWater}).
 *
 * <p>Water sources, nearly all there is, take a bit per position, a 4096-bit set per 16-block section, for y -64 to 319 (Caves &amp; Cliffs Backport's extended
 * height; a plain world only uses y 0-255). Sections are made when first written. The server thread writes; the
 * client's chunk render threads read while the client thread writes, which a word read tolerates (a stale answer is
 * redrawn when the change's render update arrives). Any other liquid (lava, another mod's fluid, water that flows) is in
 * a map by position, and only where the settings let blocks keep it ({@link LiquidSettings}).
 *
 * <p><b>Saving.</b> Saved as Fluidlogged API saves its own chunk store, under its own key ({@link WaterStore#KEY}), in
 * its version 2 format: {@code data} lists y 0-255 as whole block positions (longs, which Fluidlogged API reads too)
 * with {@code id} {@code minecraft:water}; other heights go in {@value #EXTENDED}, as Backport Core's per-section
 * Fluidlogged API store has saved them since 1.3.0. So a world saved with Fluidlogged API loads here with its water,
 * and a world saved here loads in Fluidlogged API again. Entries this store does not use (a liquid
 * the settings leave out, a position outside its heights) are kept as they were read and saved again unchanged.
 */
public final class ChunkWater {

    /** The NBT list of positions outside y 0-255, beside Fluidlogged API's own {@code data}. */
    public static final String EXTENDED = "backportcore:extended";

    public static final int MIN_Y = -64;
    public static final int MAX_Y = 320;
    private static final int SECTIONS = (MAX_Y - MIN_Y) >> 4;

    final int chunkX;
    final int chunkZ;
    private final long[][] sections = new long[SECTIONS][];
    /** Entries read but not used, saved again as they were. */
    private final List<NBTTagCompound> kept = new ArrayList<NBTTagCompound>();
    private volatile int count;
    /** Every other liquid, by {@code BlockPos.toLong}; null until there is one. Read from any thread. */
    private volatile Map<Long, IBlockState> liquids;
    /** Whether any chunk of this game has held one: until then nothing has to look for them. */
    private static volatile boolean anyLiquid;
    /** Water still to flow ({@link WaterTicks}), saved with the chunk as 26.3 saves its fluid ticks. Server thread. */
    final Set<BlockPos> ticks = new LinkedHashSet<BlockPos>();

    /** The NBT list of those positions. */
    public static final String TICKS = "backportcore:ticks";

    /**
     * Client: positions whose water this client changed ahead of the server (its player placed or broke a block), each
     * with what the server last said. Only the client's main thread touches it.
     */
    private Map<BlockPos, IBlockState> predicted;

    public ChunkWater(int chunkX, int chunkZ) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
    }

    /** @return true for a y this store can hold */
    public static boolean inRange(int y) {
        return y >= MIN_Y && y < MAX_Y;
    }

    private static int index(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | (x & 15);
    }

    /** @return whether the position (any block position inside this chunk) holds water */
    public boolean has(int x, int y, int z) {
        if (this.count == 0 || !inRange(y)) {
            return false;
        }
        long[] bits = this.sections[(y - MIN_Y) >> 4];
        if (bits == null) {
            return false;
        }
        int i = index(x, y, z);
        return (bits[i >> 6] & (1L << (i & 63))) != 0;
    }

    public boolean has(BlockPos pos) {
        return has(pos.getX(), pos.getY(), pos.getZ());
    }

    /** @return true if it changed; false outside the heights this store holds, or when it already was so */
    public boolean set(int x, int y, int z, boolean water) {
        if (!inRange(y)) {
            return false;
        }
        int s = (y - MIN_Y) >> 4;
        long[] bits = this.sections[s];
        if (bits == null) {
            if (!water) {
                return false;
            }
            bits = new long[64];
            this.sections[s] = bits;
        }
        int i = index(x, y, z);
        long mask = 1L << (i & 63);
        boolean had = (bits[i >> 6] & mask) != 0;
        if (had == water) {
            return false;
        }
        if (water) {
            bits[i >> 6] |= mask;
            this.count++;
        } else {
            bits[i >> 6] &= ~mask;
            this.count--;
        }
        return true;
    }

    public boolean set(BlockPos pos, boolean water) {
        return set(pos.getX(), pos.getY(), pos.getZ(), water);
    }

    static boolean anyLiquidKept() {
        return anyLiquid;
    }

    /** @return the liquid kept at the position ({@link LiquidStates}), or null */
    @Nullable
    public IBlockState get(BlockPos pos) {
        if (has(pos)) {
            return LiquidStates.WATER;
        }
        Map<Long, IBlockState> others = this.liquids;
        return others == null ? null : others.get(pos.toLong());
    }

    /**
     * Keeps this liquid at the position in place of whatever it held.
     *
     * @param liquid as {@link LiquidStates#of} gives it, or null for none
     * @return true if it changed
     */
    public boolean put(BlockPos pos, @Nullable IBlockState liquid) {
        if (!inRange(pos.getY())) {
            return false;
        }
        boolean source = liquid == LiquidStates.WATER;
        Map<Long, IBlockState> others = this.liquids;
        boolean changed = false;
        if (liquid != null && !source) {
            if (others == null) {
                others = new ConcurrentHashMap<Long, IBlockState>();
                this.liquids = others;
                anyLiquid = true;
            }
            changed = others.put(pos.toLong(), liquid) != liquid;
        } else if (others != null) {
            changed = others.remove(pos.toLong()) != null;
        }
        return set(pos, source) | changed;
    }

    /** @return whether no position holds any liquid */
    public boolean isDry() {
        return this.count == 0 && liquidCount() == 0;
    }

    /** @return how many positions hold a liquid other than a water source */
    public int liquidCount() {
        Map<Long, IBlockState> others = this.liquids;
        return others == null ? 0 : others.size();
    }

    /** @return the positions holding a liquid other than a water source, with that liquid */
    public Map<BlockPos, IBlockState> liquids() {
        Map<BlockPos, IBlockState> out = new HashMap<BlockPos, IBlockState>();
        Map<Long, IBlockState> others = this.liquids;
        if (others != null) {
            for (Map.Entry<Long, IBlockState> e : others.entrySet()) {
                out.put(BlockPos.fromLong(e.getKey()), e.getValue());
            }
        }
        return out;
    }

    /** Client: forgets every liquid but the water sources (the server is about to say them all). */
    void clearLiquids() {
        this.liquids = null;
    }

    /** Client: changes a position's liquid ahead of the server, remembering what the server last said. */
    void predict(BlockPos pos, @Nullable IBlockState liquid) {
        if (this.predicted == null) {
            this.predicted = new HashMap<BlockPos, IBlockState>();
        }
        if (!this.predicted.containsKey(pos)) {
            this.predicted.put(pos.toImmutable(), get(pos));
        }
        put(pos, liquid);
    }

    /** Client: the server sent this position's block, so its own word on the water counts again. @return true if it changed */
    boolean answered(BlockPos pos) {
        return this.predicted != null && this.predicted.containsKey(pos) && put(pos, this.predicted.remove(pos));
    }

    /** Client: {@link #answered} for every position (the server sent the whole chunk). */
    void answeredAll() {
        if (this.predicted != null) {
            for (Map.Entry<BlockPos, IBlockState> e : this.predicted.entrySet()) {
                put(e.getKey(), e.getValue());
            }
            this.predicted = null;
        }
    }

    /** Client: the server's word on one position. @return true if it changed */
    public boolean fromServer(BlockPos pos, @Nullable IBlockState liquid) {
        if (this.predicted != null) {
            this.predicted.remove(pos);
        }
        return put(pos, liquid);
    }

    /** @return how many positions hold a water source */
    public int size() {
        return this.count;
    }

    /** Takes another store's water (the same chunk's), replacing what this one held. */
    public void copyFrom(ChunkWater other) {
        for (int s = 0; s < SECTIONS; s++) {
            long[] bits = other.sections[s];
            this.sections[s] = bits == null ? null : bits.clone();
        }
        this.count = other.count;
        Map<Long, IBlockState> others = other.liquids;
        this.liquids = others == null ? null : new ConcurrentHashMap<Long, IBlockState>(others);
    }

    public void clear() {
        for (int s = 0; s < SECTIONS; s++) {
            this.sections[s] = null;
        }
        this.count = 0;
        this.liquids = null;
        this.predicted = null;
    }

    /** @return every position holding a water source, as block positions */
    public List<BlockPos> positions() {
        List<BlockPos> out = new ArrayList<BlockPos>(this.count);
        if (this.count == 0) {
            return out;
        }
        for (int s = 0; s < SECTIONS; s++) {
            long[] bits = this.sections[s];
            if (bits == null) {
                continue;
            }
            int baseY = MIN_Y + (s << 4);
            for (int w = 0; w < 64; w++) {
                long word = bits[w];
                while (word != 0) {
                    int b = Long.numberOfTrailingZeros(word);
                    word &= word - 1;
                    int i = w << 6 | b;
                    out.add(new BlockPos(this.chunkX << 4 | (i & 15), baseY + (i >> 8), this.chunkZ << 4 | (i >> 4 & 15)));
                }
            }
        }
        return out;
    }

    // ---- saving ----

    public NBTBase serialize() {
        NBTTagList inside = new NBTTagList();
        NBTTagList outside = new NBTTagList();
        String water = String.valueOf(Blocks.WATER.getRegistryName());
        for (BlockPos pos : positions()) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("pos", pos.toLong());
            tag.setString("id", water);
            (pos.getY() >= 0 && pos.getY() < 256 ? inside : outside).appendTag(tag);
        }
        for (Map.Entry<BlockPos, IBlockState> e : liquids().entrySet()) {
            Block block = e.getValue().getBlock();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("pos", e.getKey().toLong());
            tag.setString("id", String.valueOf(block.getRegistryName()));
            tag.setInteger("meta", block.getMetaFromState(e.getValue()));
            (e.getKey().getY() >= 0 && e.getKey().getY() < 256 ? inside : outside).appendTag(tag);
        }
        for (NBTTagCompound tag : this.kept) {
            long pos = tag.getTag("pos") instanceof NBTTagLong ? tag.getLong("pos") : 0L;
            int y = tag.getTag("pos") instanceof NBTTagLong ? BlockPos.fromLong(pos).getY() : 0;
            (y >= 0 && y < 256 ? inside : outside).appendTag(tag.copy());
        }
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("data", inside);
        if (!outside.isEmpty()) {
            nbt.setTag(EXTENDED, outside);
        }
        if (!this.ticks.isEmpty()) {
            NBTTagList waiting = new NBTTagList();
            for (BlockPos pos : this.ticks) {
                waiting.appendTag(new NBTTagLong(pos.toLong()));
            }
            nbt.setTag(TICKS, waiting);
        }
        nbt.setInteger("version", 2);
        return nbt;
    }

    public void deserialize(NBTBase nbtIn) {
        clear();
        this.kept.clear();
        this.unreadable = null;
        this.ticks.clear();
        if (nbtIn instanceof NBTTagCompound) {
            NBTTagCompound nbt = (NBTTagCompound) nbtIn;
            if (nbt.hasKey(UNREADABLE, Constants.NBT.TAG_COMPOUND)) {
                this.unreadable = nbt.getCompoundTag(UNREADABLE).copy();
            }
            int version = nbt.getInteger("version");
            if (version != 1 && version != 2) {
                BackportCore.LOGGER.warn("Chunk [{}, {}]: unknown Fluidlogged API data version {}; its water is kept "
                        + "for Fluidlogged API but not used.", this.chunkX, this.chunkZ, version);
                this.unreadable = nbt.copy();
                return;
            }
            read(nbt.getTagList("data", Constants.NBT.TAG_COMPOUND));
            read(nbt.getTagList(EXTENDED, Constants.NBT.TAG_COMPOUND));
            for (NBTBase tick : nbt.getTagList(TICKS, Constants.NBT.TAG_LONG)) {
                BlockPos pos = BlockPos.fromLong(((NBTTagLong) tick).getLong());
                if (get(pos) != null && (pos.getX() >> 4) == this.chunkX && (pos.getZ() >> 4) == this.chunkZ) {
                    this.ticks.add(pos);
                }
            }
        } else if (nbtIn instanceof NBTTagList) {
            // Fluidlogged API's oldest format: a list of {id, pos (long)}.
            read((NBTTagList) nbtIn);
        }
    }

    /** Where an unreadable entry rides along once this store saves water of its own. */
    public static final String UNREADABLE = "backportcore:unreadable";

    /** A whole entry this store cannot read (an unknown version), saved again in place of its own data. */
    private NBTTagCompound unreadable;

    /**
     * @return what to save: the unreadable entry when there was one and nothing was added since; else this store's
     * data, with the unreadable entry under {@value #UNREADABLE} so it is never lost
     */
    public NBTBase serializeForSave() {
        if (this.unreadable != null && isDry() && this.kept.isEmpty()) {
            return this.unreadable.copy();
        }
        NBTBase out = serialize();
        if (this.unreadable != null) {
            ((NBTTagCompound) out).setTag(UNREADABLE, this.unreadable.copy());
        }
        return out;
    }

    private void read(NBTTagList list) {
        for (int n = 0; n < list.tagCount(); n++) {
            NBTBase base = list.get(n);
            if (!(base instanceof NBTTagCompound)) {
                continue;
            }
            NBTTagCompound tag = (NBTTagCompound) base;
            if (!tag.hasKey("id", Constants.NBT.TAG_STRING) || !tag.hasKey("pos", Constants.NBT.TAG_ANY_NUMERIC)) {
                continue;
            }
            NBTPrimitive posTag = (NBTPrimitive) tag.getTag("pos");
            int x;
            int y;
            int z;
            if (posTag instanceof NBTTagLong) {
                BlockPos pos = BlockPos.fromLong(posTag.getLong());
                x = pos.getX();
                y = pos.getY();
                z = pos.getZ();
            } else {
                // Fluidlogged API's own store: x in bits 0-3, z in 4-7, y (0-255) in 8-15.
                char c = (char) posTag.getInt();
                x = this.chunkX << 4 | c & 15;
                y = c >> 8;
                z = this.chunkZ << 4 | c >> 4 & 15;
            }
            IBlockState liquid = LiquidStates.read(tag.getString("id"), tag.getInteger("meta"));
            if (liquid != null && LiquidSettings.ownAllows(liquid) && inRange(y) && (x >> 4) == this.chunkX && (z >> 4) == this.chunkZ) {
                put(new BlockPos(x, y, z), liquid);
            } else {
                NBTTagCompound copy = tag.copy();
                // Kept with a whole position, which Fluidlogged API reads at any height.
                copy.setLong("pos", new BlockPos(x, y, z).toLong());
                this.kept.add(copy);
            }
        }
    }

    /** @return how many 16-high sections hold a bit set (512 bytes each) */
    public int sectionCount() {
        int n = 0;
        for (long[] bits : this.sections) {
            if (bits != null) {
                n++;
            }
        }
        return n;
    }

    /** @return how many entries were kept unread (a liquid the settings leave out) */
    public int keptCount() {
        return this.kept.size();
    }

    /** @return copies of the entries kept unread for Fluidlogged API (a liquid the settings leave out) */
    public List<NBTTagCompound> keptEntries() {
        List<NBTTagCompound> out = new ArrayList<NBTTagCompound>(this.kept.size());
        for (NBTTagCompound tag : this.kept) {
            out.add(tag.copy());
        }
        return out;
    }

    /** Drops a kept entry at this position: the block there changed, so another fluid's entry no longer applies. */
    public void dropKept(BlockPos pos) {
        if (this.kept.isEmpty()) {
            return;
        }
        long p = pos.toLong();
        for (int i = this.kept.size() - 1; i >= 0; i--) {
            if (this.kept.get(i).getLong("pos") == p) {
                this.kept.remove(i);
            }
        }
    }
}
