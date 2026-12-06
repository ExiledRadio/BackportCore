package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.world.chunk.Chunk;

import java.lang.reflect.Field;

/**
 * Whether a chunk is being populated right now: Forge's {@code Chunk.populating}, which {@code Chunk.populate} sets
 * around the generator's {@code populate} and every {@code IWorldGenerator} (where OTG, Recurrent Complex and the
 * other structure and feature mods place their blocks). Server thread only, as population is.
 */
final class Population {

    private static Field field;
    private static boolean missing;

    private Population() {
    }

    /** @return true while a chunk is populated; false when Forge's field cannot be read (never stops water then) */
    static boolean active() {
        if (missing) {
            return false;
        }
        try {
            Field f = field;
            if (f == null) {
                f = Chunk.class.getDeclaredField("populating");
                f.setAccessible(true);
                field = f;
            }
            return f.get(null) != null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            missing = true;
            BackportCore.LOGGER.warn("Waterlogging: Chunk.populating is missing, so blocks world generation places into "
                    + "water keep it as a player's placement does.");
            return false;
        }
    }
}
