package com.exiledradio.backportcore.shape;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import javax.annotation.Nullable;

/**
 * A block whose shape is made of several boxes, as today's blocks have ({@code getShape}, {@code getCollisionShape}).
 * Every method gets the <em>actual</em> state ({@code getActualState} already applied). Shapes are in block units,
 * relative to the block's own corner.
 *
 * <p>Implementing this is enough for the outline: Core draws every edge of {@link #getShape} round the block the
 * player looks at (client {@code shape.client.ShapeOutlines}). For collision, the crosshair and projectiles, the block
 * also routes 1.12.2's methods through {@link ShapedBlocks}: extend {@link BlockShaped}, or, with another base class,
 * override the six methods {@link ShapedBlocks} lists.
 */
public interface ShapedBlock {

    /** The outline: drawn round the block when the player looks at it, and what the crosshair picks (today's {@code getShape}). */
    Shape getShape(IBlockState state, IBlockAccess world, BlockPos pos);

    /**
     * What entities stand on and bump into (today's {@code getCollisionShape}); the outline unless overridden.
     * {@code entity} is the entity moving, or {@code null} (a piston's push, a spawn check, a ray).
     */
    default Shape getCollisionShape(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable Entity entity) {
        return getShape(state, world, pos);
    }

    /**
     * What the player's crosshair picks; the outline unless overridden. Arrows trace the collision shape instead,
     * as today's projectiles do (patch P99).
     */
    default Shape getRaytraceShape(IBlockState state, IBlockAccess world, BlockPos pos) {
        return getShape(state, world, pos);
    }
}
