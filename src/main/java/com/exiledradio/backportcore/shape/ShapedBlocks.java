package com.exiledradio.backportcore.shape;

import net.minecraft.block.Block;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 1.12.2's block methods answered from a {@link ShapedBlock}'s shapes. {@link BlockShaped} overrides all six; a block
 * with another base class overrides them itself, each one line:
 *
 * <pre>{@code
 * public void addCollisionBoxToList(IBlockState s, World w, BlockPos p, AxisAlignedBB box, List<AxisAlignedBB> list,
 *         @Nullable Entity e, boolean actual) { ShapedBlocks.addCollisionBoxes(this, s, w, p, box, list, e, actual); }
 * public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return ShapedBlocks.collisionBounds(this, s, w, p); }
 * public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return ShapedBlocks.bounds(this, s, w, p); }
 * public AxisAlignedBB getSelectedBoundingBox(IBlockState s, World w, BlockPos p) { return ShapedBlocks.selectedBounds(this, s, w, p); }
 * public RayTraceResult collisionRayTrace(IBlockState s, World w, BlockPos p, Vec3d a, Vec3d b) { return ShapedBlocks.rayTrace(this, s, w, p, a, b); }
 * public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return ShapedBlocks.faceShape(this, w, s, p, f); }
 * }</pre>
 *
 * <p>What each reaches in 1.12.2: {@code addCollisionBoxToList} is all movement (entities walking, falling and
 * stepping, a piston's push of entities and of the moving block); {@code collisionRayTrace} is the crosshair, arrows
 * and thrown items; the outline is drawn by Core from {@link ShapedBlock#getShape}. The single boxes
 * ({@code getBoundingBox}, {@code getCollisionBoundingBox}, {@code getSelectedBoundingBox}) are the shapes' bounds, for
 * the code that still wants one box (path finding, light, mods).
 */
public final class ShapedBlocks {

    /** A box with no size at the block's corner: 1.12.2 callers of {@code getBoundingBox} never expect {@code null}. */
    private static final AxisAlignedBB NOTHING = new AxisAlignedBB(0, 0, 0, 0, 0, 0);

    private ShapedBlocks() {
    }

    static IBlockState actual(IBlockState state, @Nullable IBlockAccess world, BlockPos pos) {
        return world == null ? state : state.getActualState(world, pos);
    }

    /** The outline of the block's actual state. */
    public static Shape shape(ShapedBlock block, IBlockState state, IBlockAccess world, BlockPos pos) {
        IBlockState a = actual(state, world, pos);
        return orEmpty(block.getShape(a, world, pos));
    }

    /** The collision shape of the block's actual state. */
    public static Shape collisionShape(ShapedBlock block, IBlockState state, IBlockAccess world, BlockPos pos, @Nullable Entity entity) {
        IBlockState a = actual(state, world, pos);
        return orEmpty(block.getCollisionShape(a, world, pos, entity));
    }

    /** For {@code addCollisionBoxToList}: every collision box that meets {@code area}. */
    public static void addCollisionBoxes(ShapedBlock block, IBlockState state, World world, BlockPos pos, AxisAlignedBB area,
                                         List<AxisAlignedBB> out, @Nullable Entity entity, boolean isActualState) {
        IBlockState a = isActualState ? state : actual(state, world, pos);
        orEmpty(block.getCollisionShape(a, world, pos, entity)).addBoxes(pos, area, out);
    }

    /** For {@code getCollisionBoundingBox}: the collision shape's bounds, or {@code NULL_AABB} (null) when it has none. */
    @Nullable
    public static AxisAlignedBB collisionBounds(ShapedBlock block, IBlockState state, IBlockAccess world, BlockPos pos) {
        return collisionShape(block, state, world, pos, null).bounds();
    }

    /** For {@code getBoundingBox}: the outline's bounds (a box with no size when the outline is empty). */
    public static AxisAlignedBB bounds(ShapedBlock block, IBlockState state, IBlockAccess world, BlockPos pos) {
        AxisAlignedBB b = shape(block, state, world, pos).bounds();
        return b == null ? NOTHING : b;
    }

    /** For {@code getSelectedBoundingBox}: the outline's bounds in world coordinates. */
    public static AxisAlignedBB selectedBounds(ShapedBlock block, IBlockState state, World world, BlockPos pos) {
        return bounds(block, state, world, pos).offset(pos);
    }

    /**
     * For {@code collisionRayTrace}: the nearest box hit. The crosshair traces {@link ShapedBlock#getRaytraceShape}; an
     * arrow (patch P99) traces {@link ShapedBlock#getCollisionShape}. The result's {@code subHit} is the box's index.
     */
    @Nullable
    public static RayTraceResult rayTrace(ShapedBlock block, IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
        IBlockState a = actual(state, world, pos);
        Shape shape = ShapeHooks.projectileTrace() ? block.getCollisionShape(a, world, pos, ShapeHooks.projectile())
                : block.getRaytraceShape(a, world, pos);
        return orEmpty(shape).clip(start, end, pos);
    }

    /** For {@code getBlockFaceShape}: {@code SOLID} where the collision shape covers the whole face, else {@code UNDEFINED}. */
    public static BlockFaceShape faceShape(ShapedBlock block, IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return collisionShape(block, state, world, pos, null).faceShape(face);
    }

    /** The outline of whatever is at {@code pos} when it is a {@link ShapedBlock}, else {@code null}. */
    @Nullable
    public static Shape outlineAt(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        Block b = state.getBlock();
        return b instanceof ShapedBlock ? shape((ShapedBlock) b, state, world, pos) : null;
    }

    private static Shape orEmpty(@Nullable Shape s) {
        return s == null ? Shapes.empty() : s;
    }
}
