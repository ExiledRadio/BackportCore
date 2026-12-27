package com.exiledradio.backportcore.presentation.client;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.world.World;

/** Counts of the server's mobs for the debug screen, which asks from the client thread. */
public final class MobCounts {

    private MobCounts() {
    }

    /**
     * {@code World.countEntities(type, true)}, from a copy of the list: the server adds and removes mobs meanwhile, and
     * reading the list itself then finds an empty slot now and then, which closed the game.
     */
    public static int count(World world, EnumCreatureType type) {
        int n = 0;
        // One array copy; a mob removed during it leaves a null.
        for (Object e : world.loadedEntityList.toArray()) {
            if (e != null && ((Entity) e).isCreatureType(type, true)) {
                n++;
            }
        }
        return n;
    }
}
