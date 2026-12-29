package com.exiledradio.backportcore.light;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.IntIdentityHashBiMap;
import net.minecraft.world.chunk.BlockStateContainer;
import net.minecraft.world.chunk.BlockStatePaletteHashMap;
import net.minecraft.world.chunk.BlockStatePaletteLinear;
import net.minecraft.world.chunk.IBlockStatePalette;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.function.Predicate;

/**
 * A chunk section's palette: every block state the section can hold (1.12 never shrinks it, so it may also list states
 * no longer there). If none of them can give light, the section has no light source and the 4,096-block scan for
 * sources can be skipped with the same result. A palette of a kind not known here (the global one, or another mod's)
 * answers "maybe" and the section is scanned as before.
 */
final class SectionPalettes {

    // Method handles, not Fields: reading through Field was 5% of the server thread flying into new chunks (2026-12-14).
    private static final MethodHandle PALETTE = getter(BlockStateContainer.class, "field_186022_c", IBlockStatePalette.class);
    private static final MethodHandle LINEAR_STATES = getter(BlockStatePaletteLinear.class, "field_186042_a", IBlockState[].class);
    private static final MethodHandle LINEAR_SIZE = getter(BlockStatePaletteLinear.class, "field_186045_d", int.class);
    private static final MethodHandle HASH_MAP = getter(BlockStatePaletteHashMap.class, "field_186046_a", IntIdentityHashBiMap.class);
    private static final boolean READY = PALETTE != null && LINEAR_STATES != null && LINEAR_SIZE != null && HASH_MAP != null;

    private SectionPalettes() {
    }

    private static MethodHandle getter(Class<?> c, String srg, Class<?> type) {
        try {
            return MethodHandles.lookup().unreflectGetter(ObfuscationReflectionHelper.findField(c, srg)).asType(MethodType.methodType(type, c));
        } catch (RuntimeException | IllegalAccessException e) {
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
            IBlockStatePalette p = (IBlockStatePalette) PALETTE.invokeExact(s.getData());
            if (p != null && p.getClass() == BlockStatePaletteLinear.class) {
                IBlockState[] states = (IBlockState[]) LINEAR_STATES.invokeExact((BlockStatePaletteLinear) p);
                int n = (int) LINEAR_SIZE.invokeExact((BlockStatePaletteLinear) p);
                for (int i = 0; i < n; i++) {
                    if (states[i] != null && emits.test(states[i])) {
                        return true;
                    }
                }
                return false;
            }
            if (p != null && p.getClass() == BlockStatePaletteHashMap.class) {
                IntIdentityHashBiMap<IBlockState> map = (IntIdentityHashBiMap<IBlockState>) (IntIdentityHashBiMap)
                        HASH_MAP.invokeExact((BlockStatePaletteHashMap) p);
                for (IBlockState state : map) {
                    if (state != null && emits.test(state)) {
                        return true;
                    }
                }
                return false;
            }
        } catch (Error e) {
            throw e;
        } catch (Throwable e) {
            return true; // not readable: the caller asks the blocks themselves
        }
        return true;
    }
}
