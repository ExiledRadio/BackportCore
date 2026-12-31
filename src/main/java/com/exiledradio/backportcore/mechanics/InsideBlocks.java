package com.exiledradio.backportcore.mechanics;

import com.exiledradio.backportcore.pose.Poses;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/** Patch P271's hooks. */
public final class InsideBlocks {

    /** The moving player's box before the move. */
    private static final ThreadLocal<AxisAlignedBB> FROM = new ThreadLocal<AxisAlignedBB>();

    private InsideBlocks() {
    }

    public static List<AxisAlignedBB> before(World world, Entity e, AxisAlignedBB box) {
        FROM.set(e.getEntityBoundingBox());
        return world.getCollisionBoxes(e, box);
    }

    /** @return the boxes in the way that the player was not in before */
    public static List<AxisAlignedBB> after(World world, Entity e, AxisAlignedBB box) {
        List<AxisAlignedBB> all = world.getCollisionBoxes(e, box);
        AxisAlignedBB from = FROM.get();
        FROM.remove();
        if (all.isEmpty() || from == null || Poses.turnedBox(e, from)) { // turned gravity: that mod's box, vanilla's rule
            return all;
        }
        AxisAlignedBB was = from.shrink(1.0E-5D);
        List<AxisAlignedBB> fresh = new ArrayList<AxisAlignedBB>();
        for (AxisAlignedBB b : all) {
            if (!b.intersects(was)) {
                fresh.add(b);
            }
        }
        return fresh;
    }
}
