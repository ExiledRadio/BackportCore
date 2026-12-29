package com.exiledradio.backportcore.supply.tile;

import java.util.List;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.shape.ShapedBlock;
import com.exiledradio.backportcore.shape.ShapedBlocks;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/** What Core's supplied furniture shares: the lectern, bell, beehive, chiseled bookshelf and shelf are blocks with a tile that face a player. */
public final class SuppliedFurniture {

    private SuppliedFurniture() {
    }

    static void sync(TileEntity te) {
        te.markDirty();
        World w = te.getWorld();
        if (w != null) {
            IBlockState s = w.getBlockState(te.getPos());
            w.notifyBlockUpdate(te.getPos(), s, s, 3);
            w.updateComparatorOutputLevel(te.getPos(), s.getBlock());
        }
    }

    /** A tile whose whole save is its update packet, as every one here is. */
    abstract static class Synced extends TileEntity {
        @Override
        public NBTTagCompound getUpdateTag() {
            return writeToNBT(new NBTTagCompound());
        }

        @Nullable
        @Override
        public SPacketUpdateTileEntity getUpdatePacket() {
            return new SPacketUpdateTileEntity(this.pos, 0, getUpdateTag());
        }

        @Override
        public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
            readFromNBT(pkt.getNbtCompound());
        }

        @Override
        public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
            return oldState.getBlock() != newState.getBlock();
        }
    }

    /** A block with a tile, drawn by its model, facing horizontally. */
    abstract static class Facing extends BlockContainer {
        public static final PropertyDirection FACING = BlockHorizontal.FACING;

        Facing(Material material, MapColor color) {
            super(material, color);
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) {
            return EnumBlockRenderType.MODEL;
        }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ,
                                                int meta, EntityLivingBase placer) {
            return getStateFromMeta(meta).withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState state, Rotation rotation) {
            return state.withProperty(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withMirror(IBlockState state, Mirror mirror) {
            return state.withRotation(mirror.toRotation(state.getValue(FACING)));
        }
    }

    /**
     * A {@link Facing} block with today's multi-box shape ({@code shape.ShapedBlock}, Core 1.6.0): 1.12.2's six shape
     * methods answered from it.
     */
    abstract static class ShapedFacing extends Facing implements ShapedBlock {

        ShapedFacing(Material material, MapColor color) {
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
    }
}
