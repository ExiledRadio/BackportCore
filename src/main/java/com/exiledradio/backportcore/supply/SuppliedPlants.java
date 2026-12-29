package com.exiledradio.backportcore.supply;

import java.util.Random;

import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Core's decorative leaves, plants and saplings. They look like today's and nothing more: no leaf decays and no sapling grows.
 */
public final class SuppliedPlants {

    private SuppliedPlants() {
    }

    /**
     * Leaves that never decay here. They remember today's {@code persistent} as 1.12.2 does (meta 4 is "not decayable",
     * 8 "to be checked"), so those of a tree decay once their owner is installed and those of a build do not.
     */
    public static class Leaves extends SuppliedShapes.Cube implements Waterloggable {
        Leaves(SuppliedTable.Row row) {
            super(row);
            setLightOpacity(1);
            setDefaultState(this.blockState.getBaseState().withProperty(BlockLeaves.DECAYABLE, false));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, BlockLeaves.DECAYABLE);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(BlockLeaves.DECAYABLE, (meta & 4) == 0);
        }

        /** A player's are persistent. */
        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta,
                                                EntityLivingBase placer) {
            return getDefaultState();
        }

        /** A full collision box: water neither runs out of waterlogged leaves nor in. */
        @Override
        public Boolean waterFlowsThrough(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
            return false;
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(BlockLeaves.DECAYABLE) ? 0 : 4;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState state) {
            return false;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getRenderLayer() {
            return BlockRenderLayer.CUTOUT_MIPPED;
        }

        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings("deprecation")
        public boolean shouldSideBeRendered(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
            return !world.getBlockState(pos.offset(side)).doesSideBlockRendering(world, pos.offset(side), side.getOpposite());
        }
    }

    /** A plant drawn as a cross: no collision, today's outline, stays wherever a structure puts it. */
    public static class Plant extends BlockBush {
        final SuppliedTable.Row row;

        Plant(SuppliedTable.Row row) {
            super(SuppliedShapes.material(row.material), SuppliedShapes.color(row.mapColor));
            this.row = row;
            setSoundType(SuppliedShapes.sound(row));
        }

        @Override
        public boolean canBlockStay(World world, BlockPos pos, IBlockState state) {
            return true;
        }

        @Override
        public boolean canPlaceBlockAt(World world, BlockPos pos) {
            return world.getBlockState(pos).getBlock().isReplaceable(world, pos);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return SuppliedShapes.box(this.row);
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) {
            return SuppliedShapes.drop(this.row, this);
        }
    }

    /** Today's hanging roots hold water. */
    public static class WetPlant extends Plant implements Waterloggable {
        WetPlant(SuppliedTable.Row row) {
            super(row);
        }
    }

    /** A sapling that does not grow; it keeps its stage for its owner. */
    public static class Sapling extends Plant {
        Sapling(SuppliedTable.Row row) {
            super(row);
            setDefaultState(this.blockState.getBaseState().withProperty(BlockSapling.STAGE, 0));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, BlockSapling.STAGE);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(BlockSapling.STAGE, meta & 1);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(BlockSapling.STAGE);
        }
    }
}
