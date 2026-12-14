package com.exiledradio.backportcore.waterlog.fluidlogged;

import git.jbredwards.fluidlogged_api.api.util.FluidState;
import git.jbredwards.fluidlogged_api.mod.common.capability.FluidStateCapabilityVanilla;
import git.jbredwards.fluidlogged_api.mod.common.capability.util.FluidStateLayer;

/**
 * Patch P211: reads of Fluidlogged API's chunk store that hold up while another thread changes it. The store is two
 * fields, {@code layers} and {@code lowestYPos}, changed by the client thread with no lock; its own reads take each
 * several times over, so a render thread could see a position in the store and then look for it in an emptied one
 * ({@code ArrayIndexOutOfBoundsException: -65527}). These take each once and check what they took. On a store nobody is
 * changing they answer exactly as Fluidlogged API does.
 */
public final class FluidReads {

    private FluidReads() {
    }

    /** In place of {@code FluidStateCapabilityVanilla.hasFluidState(char)}. */
    public static boolean has(FluidStateCapabilityVanilla store, char pos) {
        return get(store, pos, null) != null;
    }

    /** In place of {@code FluidStateCapabilityVanilla.getFluidState(char, FluidState)}. */
    public static FluidState get(FluidStateCapabilityVanilla store, char pos, FluidState none) {
        FluidStateLayer[] layers = store.layers;
        int i = (pos >> 8) - store.lowestYPos;
        if (i < 0 || i >= layers.length) {
            return none;
        }
        FluidStateLayer layer = layers[i];
        // A layer another thread has only just made can be seen before its array is.
        FluidState[] data = layer == null ? null : layer.data;
        FluidState state = data == null ? null : data[pos & 255];
        return state == null ? none : state;
    }
}
