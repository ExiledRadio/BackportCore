package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.ModernExport;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Today's block states as this game's, and back. A block nothing installed has becomes stone where it is a full cube
 * and air elsewhere; a block of this game today's has no name for is a {@link State#foreign} one.
 */
final class States {

    /** What stands in the world for one of today's states. */
    static final class Entry {
        final IBlockState state;
        final boolean water;
        @Nullable
        final NBTTagCompound tile;
        /** Whether it needs more than its state: water, or a block entity. */
        final boolean special;
        /** Whether it only stands for a block nothing installed has. */
        final boolean instead;

        Entry(IBlockState state, boolean water, @Nullable NBTTagCompound tile) {
            this(state, water, tile, false);
        }

        Entry(IBlockState state, boolean water, @Nullable NBTTagCompound tile, boolean instead) {
            this.instead = instead;
            this.state = state;
            this.water = water;
            this.tile = tile;
            this.special = water || tile != null || state.getBlock().hasTileEntity(state);
        }
    }

    /** A block with the water in it. */
    private static final class Key {
        final IBlockState state;
        final boolean water;

        Key(IBlockState state, boolean water) {
            this.state = state;
            this.water = water;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key && ((Key) o).state == this.state && ((Key) o).water == this.water;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this.state) * 2 + (this.water ? 1 : 0);
        }
    }

    /** Nothing around a block. */
    private static final IBlockAccess AIR = new IBlockAccess() {
        @Nullable
        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            return null;
        }

        @Override
        public int getCombinedLight(BlockPos pos, int block) {
            return 0;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return Blocks.AIR.getDefaultState();
        }

        @Override
        public boolean isAirBlock(BlockPos pos) {
            return true;
        }

        @Override
        public Biome getBiome(BlockPos pos) {
            return net.minecraft.init.Biomes.PLAINS;
        }

        @Override
        public int getStrongPower(BlockPos pos, EnumFacing side) {
            return 0;
        }

        @Override
        public WorldType getWorldType() {
            return WorldType.DEFAULT;
        }

        @Override
        public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean otherwise) {
            return otherwise;
        }
    };

    private static final Map<State, Entry> TO = new ConcurrentHashMap<State, Entry>();
    private static final Map<Key, State> FROM = new ConcurrentHashMap<Key, State>();
    private static final Set<String> MISSING = new HashSet<String>();

    static {
        State.foreigners(States::foreignFacts);
    }

    private States() {
    }

    /** Another world: other packs may supply other blocks. */
    static void clear() {
        com.exiledradio.backportcore.structure.ModernPalette.forget();
        TO.clear();
        FROM.clear();
        synchronized (MISSING) {
            MISSING.clear();
        }
    }

    static Entry to(State state) {
        Entry e = TO.get(state);
        if (e == null) {
            e = find(state);
            TO.put(state, e);
            if (e.tile == null && !state.air && !e.instead) {
                FROM.putIfAbsent(new Key(e.state, e.water), state);
            }
        }
        return e;
    }

    private static Entry find(State state) {
        if (state.air) {
            return new Entry(Blocks.AIR.getDefaultState(), false, null);
        }
        if (state.block.startsWith(State.FOREIGN)) {
            return foreign(state.block);
        }
        ModernPalette.Resolved r = ModernPalette.resolve(state.block, state.props, Integer.MAX_VALUE);
        if (r.state != null) {
            return new Entry(r.state, state.wet() && !state.water && !state.lava, r.tile);
        }
        // What stands for it where its own block is missing: the same ore in stone, snow for powder snow.
        String near = state.is("minecraft:powder_snow") ? "minecraft:snow_block"
                : state.block.startsWith("minecraft:deepslate_") && state.block.endsWith("_ore") ? "minecraft:" + state.block.substring(20) : null;
        if (near != null) {
            r = ModernPalette.resolve(near, Collections.<String, String>emptyMap(), Integer.MAX_VALUE);
            if (r.state != null) {
                return new Entry(r.state, false, null, true);
            }
        }
        boolean first;
        synchronized (MISSING) {
            first = MISSING.add(state.block);
        }
        IBlockState instead = state.opaque() ? Blocks.STONE.getDefaultState() : state.wet() ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState();
        if (first) {
            BackportCore.LOGGER.info("Data pack worlds: nothing installed has {}, so {} takes its place.", state.block, instead.getBlock().getRegistryName());
        }
        return new Entry(instead, false, null, true);
    }

    /** The state that stands for a block of this game. */
    static State from(IBlockState state, boolean water) {
        if (state.getMaterial() == Material.AIR) {
            return State.AIR;
        }
        Key key = new Key(state, water);
        State known = FROM.get(key);
        if (known == null) {
            known = name(state, water);
            FROM.put(key, known);
        }
        return known;
    }

    private static State name(IBlockState state, boolean water) {
        try {
            State named = State.parse(ModernExport.modernStateText(state, state));
            if (water) {
                named = named.with("waterlogged", "true");
            }
            Entry back = to(named);
            if (back.state == state && back.water == water && back.tile == null) {
                return named;
            }
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("No name of today's for {}", state, e);
        }
        return State.foreign(State.FOREIGN + (water ? "~" : "") + NBTUtil.writeBlockState(new NBTTagCompound(), state));
    }

    private static Entry foreign(String text) {
        String tag = text.substring(State.FOREIGN.length());
        boolean water = tag.startsWith("~");
        try {
            return new Entry(NBTUtil.readBlockState(JsonToNBT.getTagFromJson(water ? tag.substring(1) : tag)), water, null);
        } catch (NBTException e) {
            return new Entry(Blocks.AIR.getDefaultState(), false, null);
        }
    }

    /** {@code block_facts.txt}'s number for a block of this game. */
    private static long foreignFacts(String text) {
        IBlockState s = foreign(text).state;
        Material m = s.getMaterial();
        Block b = s.getBlock();
        long f = 0L;
        f |= m.isSolid() ? 1L << 1 : 0L;
        f |= m.isReplaceable() ? 1L << 2 : 0L;
        f |= s.isOpaqueCube() ? 1L << 3 | 15L << 38 : 0L;
        boolean cube = s.isFullCube() && m.blocksMovement();
        f |= cube ? 1L << 4 | 1L << 30 | 1L << 31 | 1L << 37 : 0L;
        f |= b.hasTileEntity(s) ? 1L << 5 : 0L;
        f |= m.blocksMovement() ? 0L : 1L << 36;
        f |= m.getCanBurn() ? 1L << 45 : 0L;
        f |= (long) (s.getLightValue() & 15) << 32;
        for (EnumFacing side : EnumFacing.VALUES) {
            boolean full = cube;
            if (!full) {
                try {
                    full = s.getBlockFaceShape(AIR, BlockPos.ORIGIN, side) == BlockFaceShape.SOLID;
                } catch (RuntimeException e) {
                    full = false;
                }
            }
            if (full) {
                int i = side.getIndex();
                f |= 1L << 6 + i | 1L << 12 + i | 1L << 18 + i | 1L << 24 + i;
                if (side == EnumFacing.UP) {
                    f |= 1L << 30 | 1L << 31;
                }
            }
        }
        return f;
    }
}
