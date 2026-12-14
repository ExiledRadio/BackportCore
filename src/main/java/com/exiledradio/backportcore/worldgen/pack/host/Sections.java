package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Blocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BitArray;
import net.minecraft.world.chunk.BlockStateContainer;
import net.minecraft.world.chunk.IBlockStatePalette;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Writes a finished chunk's blocks into 1.12.2's sections: each state goes into a section's palette once, through the
 * game's own {@code set}, and the rest of the blocks straight into its bits. Where those can't be reached, every block
 * goes through {@code set}. One thread.
 */
final class Sections {
    private static final Field STORAGE = field(BlockStateContainer.class, "field_186021_b");
    private static final Field PALETTE = field(BlockStateContainer.class, "field_186022_c");
    private static final Field BLOCKS = field(ExtendedBlockStorage.class, "field_76682_b");
    private static final Field TICKS = field(ExtendedBlockStorage.class, "field_76683_c");
    private static final boolean FAST = STORAGE != null && PALETTE != null && BLOCKS != null && TICKS != null;

    /** A state in the section being written. */
    private static final class Use {
        final IBlockState state;
        final boolean air;
        final boolean ticks;
        int stamp;
        int id;

        Use(IBlockState state) {
            this.state = state;
            this.air = state.getBlock() == net.minecraft.init.Blocks.AIR;
            this.ticks = state.getBlock().getTickRandomly();
        }
    }

    private final Map<State, Use> uses = new IdentityHashMap<State, Use>();
    private final Use[] cells = new Use[4096];
    private int stamp;

    private static Field field(Class<?> c, String srg) {
        try {
            return ObfuscationReflectionHelper.findField(c, srg);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Data pack worlds: {}.{} not found; sections are written block by block.", c.getSimpleName(), srg);
            return null;
        }
    }

    /** @return the section from {@code base} up, or null when it is all air */
    ExtendedBlockStorage write(Blocks blocks, int base, boolean sky) {
        if (blocks.empty(base)) {
            return null;
        }
        boolean any = false;
        State last = null;
        Use use = null;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 16; y++) {
                    State s = blocks.at(x << 4 | z, base - blocks.minY + y);
                    if (s != last) {
                        last = s;
                        use = this.uses.get(s);
                        if (use == null) {
                            use = new Use(States.to(s).state);
                            this.uses.put(s, use);
                        }
                    }
                    this.cells[y << 8 | z << 4 | x] = use;
                    any |= !use.air;
                }
            }
        }
        if (!any) {
            return null;
        }
        ExtendedBlockStorage section = new ExtendedBlockStorage(base, sky);
        if (!FAST) {
            for (int i = 0; i < 4096; i++) {
                if (!this.cells[i].air) {
                    section.set(i & 15, i >> 8, i >> 4 & 15, this.cells[i].state);
                }
            }
            return section;
        }
        BlockStateContainer data = section.getData();
        int now = ++this.stamp;
        for (int i = 0; i < 4096; i++) {
            Use u = this.cells[i];
            if (u.stamp != now) {
                u.stamp = now;
                u.id = -1;
                if (!u.air) {
                    data.set(i & 15, i >> 8, i >> 4 & 15, u.state);
                }
            }
        }
        try {
            // The palette may have grown on the way, so the numbers are asked for only now.
            IBlockStatePalette palette = (IBlockStatePalette) PALETTE.get(data);
            BitArray bits = (BitArray) STORAGE.get(data);
            int full = 0;
            int ticking = 0;
            for (int i = 0; i < 4096; i++) {
                Use u = this.cells[i];
                if (u.id < 0) {
                    u.id = palette.idFor(u.state);
                }
                bits.setAt(i, u.id);
                if (!u.air) {
                    full++;
                    ticking += u.ticks ? 1 : 0;
                }
            }
            BLOCKS.setInt(section, full);
            TICKS.setInt(section, ticking);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        return section;
    }
}
