package com.exiledradio.backportcore.entity;

import net.minecraft.entity.EntityLiving;
import net.minecraft.pathfinding.NodeProcessor;
import net.minecraft.pathfinding.PathNodeType;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.pathfinding.WalkNodeProcessor;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Today's path points in water for mobs that cannot swim (patch P184): the point goes down to the lowest water above the
 * floor ({@code WalkNodeEvaluator.tryFindFirstNonWaterBelow}), where the mob really walks. Mobs that swim, and node
 * processors of their own (turtles, frogs), are left alone.
 *
 * @since 1.9.0
 */
public final class WaterFloorPath {

    /** Off for a self-test's comparison with 1.12.2. */
    private static volatile boolean on = true;

    private static final Field VIEW = field(IBlockAccess.class);
    private static final Field ENTITY = field(EntityLiving.class);

    private WaterFloorPath() {
    }

    @Nullable
    private static Field field(Class<?> type) {
        for (Field f : NodeProcessor.class.getDeclaredFields()) {
            if (f.getType() == type && !Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    @Nullable
    public static PathPoint lower(@Nullable PathPoint point, WalkNodeProcessor self) {
        if (point == null || point.nodeType != PathNodeType.WATER || !on || self.getClass() != WalkNodeProcessor.class
                || self.getCanSwim() || VIEW == null || ENTITY == null) {
            return point;
        }
        try {
            IBlockAccess view = (IBlockAccess) VIEW.get(self);
            EntityLiving mob = (EntityLiving) ENTITY.get(self);
            int w = MathHelper.floor(mob.width + 1.0F);
            int h = MathHelper.floor(mob.height + 1.0F);
            int y = point.y;
            while (y > point.y - 64 && self.getPathNodeType(view, point.x, y - 1, point.z, mob, w, h, w, self.getCanOpenDoors(),
                    self.getCanEnterDoors()) == PathNodeType.WATER) {
                y--;
            }
            if (y == point.y) {
                return point;
            }
            PathPoint floor = self.getPathPointToCoords(point.x, y, point.z);
            floor.nodeType = PathNodeType.WATER;
            floor.costMalus = Math.max(floor.costMalus, point.costMalus);
            return floor;
        } catch (IllegalAccessException e) {
            return point;
        }
    }

    public static void setOn(boolean value) {
        on = value;
    }
}
