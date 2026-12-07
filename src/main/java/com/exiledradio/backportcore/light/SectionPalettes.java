package com.exiledradio.backportcore.light;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.IntIdentityHashBiMap;
import net.minecraft.world.chunk.BlockStateContainer;
import net.minecraft.world.chunk.BlockStatePaletteHashMap;
import net.minecraft.world.chunk.BlockStatePaletteLinear;
import net.minecraft.world.chunk.IBlockStatePalette;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.util.function.Predicate;

/**
 * A chunk section's palette: every block state the section can hold (1.12 never shrinks it, so it may also list states
 * no longer there). If none of them can give light, the section has no light source and the 4,096-block scan for
 * sources can be skipped with the same result. A palette of a kind not known here (the global one, or another mod's)
 * answers "maybe" and the section is scanned as before.
 */
final class SectionPalettes {

    private static final Field PALETTE = field(BlockStateContainer.class, "field_186022_c");
    private static final Field LINEAR_STATES = field(BlockStatePaletteLinear.class, "field_186042_a");
    private static final Field LINEAR_SIZE = field(BlockStatePaletteLinear.class, "field_186045_d");
    private static final Field HASH_MAP = field(BlockStatePaletteHashMap.class, "field_186046_a");
    private static final boolean READY = PALETTE != null && LINEAR_STATES != null && LINEAR_SIZE != null && HASH_MAP != null;

    private SectionPalettes() {
    }

    private static Field field(Class<?> c, String srg) {
        try {
            return ObfuscationReflectionHelper.findField(c, srg);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** @return false only when no state in the section's palette passes {@code emits} */
    @SuppressWarnings("unchecked")
    static boolean mayHave(ExtendedBlockStorage s, Predicate<IBlockState> emits) {
        if (!READY) {
            return true;
        }
        try {
            IBlockStatePalette p = (IBlockStatePalette) PALETTE.get(s.getData());
            if (p != null && p.getClass() == BlockStatePaletteLinear.class) {
                IBlockState[] states = (IBlockState[]) LINEAR_STATES.get(p);
                int n = LINEAR_SIZE.getInt(p);
                for (int i = 0; i < n; i++) {
                    if (states[i] != null && emits.test(states[i])) {
                        return true;
                    }
                }
                return false;
            }
            if (p != null && p.getClass() == BlockStatePaletteHashMap.class) {
                for (IBlockState state : (IntIdentityHashBiMap<IBlockState>) HASH_MAP.get(p)) {
                    if (state != null && emits.test(state)) {
                        return true;
                    }
                }
                return false;
            }
        } catch (IllegalAccessException | RuntimeException e) {
            return true;
        }
        return true;
    }
}
