package com.exiledradio.backportcore.entity;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;

/**
 * Patch P336: 1.12.2 looks for entities in a box chunk by chunk, every chunk position in it, loaded or not. Today's game
 * visits only loaded sections, so a mod's huge or endless box (Alex's Caves' ferrouslime, whose size is log 0 for a
 * moment) costs it nothing, while 1.12.2 never finishes. A box wider than any loaded area is cut to where entities are.
 */
public final class EntityBoxes {

    private EntityBoxes() {
    }

    /** At the start of {@code World.getEntitiesInAABBexcluding} and {@code getEntitiesWithinAABB(Class, box, filter)}. */
    public static AxisAlignedBB reach(World w, AxisAlignedBB b) {
        if (b == null || w == null || b.maxX - b.minX < 1024 && b.maxZ - b.minZ < 1024) {
            return b;
        }
        double x0 = Double.POSITIVE_INFINITY, z0 = Double.POSITIVE_INFINITY;
        double x1 = Double.NEGATIVE_INFINITY, z1 = Double.NEGATIVE_INFINITY;
        for (Entity e : w.loadedEntityList) {
            x0 = Math.min(x0, e.posX);
            z0 = Math.min(z0, e.posZ);
            x1 = Math.max(x1, e.posX);
            z1 = Math.max(z1, e.posZ);
        }
        // 1.12.2 looks this far past the box for entities standing across a chunk edge.
        double minX = Math.max(b.minX, x0 - World.MAX_ENTITY_RADIUS - 16);
        double minZ = Math.max(b.minZ, z0 - World.MAX_ENTITY_RADIUS - 16);
        double maxX = Math.min(b.maxX, x1 + World.MAX_ENTITY_RADIUS + 16);
        double maxZ = Math.min(b.maxZ, z1 + World.MAX_ENTITY_RADIUS + 16);
        if (!(minX <= maxX && minZ <= maxZ)) {
            return new AxisAlignedBB(0, 0, 0, 0, 0, 0); // no entity in reach: a box with no inside
        }
        return new AxisAlignedBB(minX, b.minY, minZ, maxX, b.maxY, maxZ);
    }
}
