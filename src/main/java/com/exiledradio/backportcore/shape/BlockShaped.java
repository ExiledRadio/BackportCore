package com.exiledradio.backportcore.shape;

import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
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
 * A block with a {@link ShapedBlock} shape and 1.12.2's six shape methods already routed through {@link ShapedBlocks}.
 * Not a full cube and not opaque (override both for a shaped block that fills its space). Implement
 * {@link #getShape}, and {@link #getCollisionShape} where it differs.
 */
public abstract class BlockShaped extends Block implements ShapedBlock {

    protected BlockShaped(Material material) {
        super(material);
    }

    protected BlockShaped(Material material, MapColor color) {
        super(material, color);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB area, List<AxisAlignedBB> out,
                                      @Nullable Entity entity, boolean isActualState) {
        ShapedBlocks.addCollisionBoxes(this, state, world, pos, area, out, entity, isActualState);
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return ShapedBlocks.collisionBounds(this, state, world, pos);
    }

    @Override
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return ShapedBlocks.bounds(this, state, world, pos);
    }

    @Override
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World world, BlockPos pos) {
        return ShapedBlocks.selectedBounds(this, state, world, pos);
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation")
    public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
        return ShapedBlocks.rayTrace(this, state, world, pos, start, end);
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return ShapedBlocks.faceShape(this, world, state, pos, face);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }
}
