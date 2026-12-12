package com.exiledradio.backportcore.shape;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;

/**
 * Patch P99's hooks in {@code EntityArrow.onUpdate} (docs/PATCHES.md). For any block that is not a {@link ShapedBlock}
 * both do exactly what 1.12.2 does.
 *
 * <ul>
 * <li>{@link #arrowTraceStart} and {@link #arrowTraceEnd}, around the arrow's {@code world.rayTraceBlocks} (which
 * stays in place, so another mod's redirect of it still applies): a flag set while it runs so
 * {@link ShapedBlocks#rayTrace} traces the collision shape, as today's projectiles do
 * ({@code ClipContext.Block.COLLIDER}).</li>
 * <li>{@link #arrowStuckBox}: 1.12.2 sticks an arrow when its position is inside the block's one collision box. For a
 * shaped block that box is the bounds of all its boxes, so an arrow flying through a gap (a lectern's open front)
 * would stop in the air. The hook answers with the one collision box holding the arrow, or none.</li>
 * </ul>
 */
public final class ShapeHooks {

    private static final ThreadLocal<Entity> PROJECTILE = new ThreadLocal<Entity>();

    private ShapeHooks() {
    }

    /** True while an arrow's block trace runs on this thread. */
    static boolean projectileTrace() {
        return PROJECTILE.get() != null;
    }

    @Nullable
    static Entity projectile() {
        return PROJECTILE.get();
    }

    /**
     * P99: just before {@code world.rayTraceBlocks(start, end, stopOnLiquid, ignoreNoBox, returnLast)} in
     * {@code EntityArrow.onUpdate}. Every block trace until {@link #arrowTraceEnd} is the arrow's, including one a
     * mixin put in that call's place.
     */
    public static void arrowTraceStart(EntityArrow arrow) {
        PROJECTILE.set(arrow);
    }

    /** P99: just after that call, given its result, which it returns unchanged. */
    @Nullable
    public static RayTraceResult arrowTraceEnd(@Nullable RayTraceResult result) {
        PROJECTILE.remove();
        return result;
    }

    /** The arrow's block trace as P99 makes it, for a caller outside {@code EntityArrow.onUpdate}. */
    @Nullable
    public static RayTraceResult arrowTrace(World world, Vec3d start, Vec3d end, boolean stopOnLiquid, boolean ignoreNoBox,
                                            boolean returnLast, EntityArrow arrow) {
        Entity before = PROJECTILE.get();
        PROJECTILE.set(arrow);
        try {
            return world.rayTraceBlocks(start, end, stopOnLiquid, ignoreNoBox, returnLast);
        } finally {
            PROJECTILE.set(before);
        }
    }

    /** P99: in place of {@code state.getCollisionBoundingBox(world, pos)} in {@code EntityArrow.onUpdate}'s stuck check. */
    @Nullable
    public static AxisAlignedBB arrowStuckBox(IBlockState state, IBlockAccess world, BlockPos pos, EntityArrow arrow) {
        Block block = state.getBlock();
        if (!(block instanceof ShapedBlock)) {
            return state.getCollisionBoundingBox(world, pos);
        }
        Shape shape = ShapedBlocks.collisionShape((ShapedBlock) block, state, world, pos, arrow);
        double x = arrow.posX - pos.getX();
        double y = arrow.posY - pos.getY();
        double z = arrow.posZ - pos.getZ();
        for (AxisAlignedBB box : shape.toBoxes()) {
            // 1.12.2's own test: AxisAlignedBB.contains (strictly inside).
            if (box.contains(new Vec3d(x, y, z))) {
                return box;
            }
        }
        return Block.NULL_AABB;
    }
}
