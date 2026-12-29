package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Self-test only: the blocks the waterlogging tests place. Never in a release jar. */
public final class TestBlocks {

    public static HandDoor handDoor;
    public static Post optional;
    public static Post required;
    public static Post dry;
    /** As {@link #optional}, of plant material (nothing stops movement): kelp's and seagrass's shape for spawning. */
    static Post plant;
    public static Legacy legacy;
    public static Slab slab;
    public static Slab doubleSlab;
    /** A family stair that is not Waterloggable (WaterRules refuses it water) and one that is. */
    public static Stairs dryStairs;
    public static Stairs waterStairs;

    /** P84: a block with a tile entity whose contents live in its state (Village & Pillage's composter), and one that is not allowed. */
    public static Bin bin;
    public static Bin lockedBin;

    /** Every onWaterChanged call: "optional@x,y,z=true". */
    public static final List<String> CHANGES = new ArrayList<String>();

    private TestBlocks() {
    }

    /**
     * A slab in the family's 1.12.2 convention: {@code test_slab} (a half, {@code half=bottom|top}) and
     * {@code test_double_slab}. Structure tests read 1.16 slabs from this mod as a palette source.
     */
    public abstract static class Slab extends net.minecraft.block.BlockSlab {
        static final net.minecraft.block.properties.PropertyEnum<Variant> VARIANT =
                net.minecraft.block.properties.PropertyEnum.create("variant", Variant.class);

        enum Variant implements net.minecraft.util.IStringSerializable {
            DEFAULT;

            @Override
            public String getName() {
                return "default";
            }
        }

        static final class Half extends Slab {
            Half() {
                super("test_slab");
            }

            @Override
            public boolean isDouble() {
                return false;
            }
        }

        static final class Double extends Slab {
            Double() {
                super("test_double_slab");
            }

            @Override
            public boolean isDouble() {
                return true;
            }
        }

        Slab(String name) {
            super(Material.ROCK);
            IBlockState state = this.blockState.getBaseState().withProperty(VARIANT, Variant.DEFAULT);
            if (!isDouble()) {
                state = state.withProperty(HALF, EnumBlockHalf.BOTTOM);
            }
            setDefaultState(state);
            setRegistryName(SelfTestMod.MOD_ID, name);
            setTranslationKey(SelfTestMod.MOD_ID + "." + name);
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return isDouble() ? new BlockStateContainer(this, VARIANT) : new BlockStateContainer(this, HALF, VARIANT);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            IBlockState state = getDefaultState();
            return isDouble() ? state : state.withProperty(HALF, (meta & 8) != 0 ? EnumBlockHalf.TOP : EnumBlockHalf.BOTTOM);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return isDouble() || state.getValue(HALF) == EnumBlockHalf.BOTTOM ? 0 : 8;
        }

        @Override
        public String getTranslationKey(int meta) {
            return getTranslationKey();
        }

        @Override
        public net.minecraft.block.properties.IProperty<?> getVariantProperty() {
            return VARIANT;
        }

        @Override
        public Comparable<?> getTypeForItem(net.minecraft.item.ItemStack stack) {
            return Variant.DEFAULT;
        }
    }

    /** A stair of this mod (which requires Backport Core): not waterloggable. */
    public static class Stairs extends net.minecraft.block.BlockStairs {
        Stairs(String name) {
            super(net.minecraft.init.Blocks.PLANKS.getDefaultState());
            setRegistryName(SelfTestMod.MOD_ID, name);
            setTranslationKey(SelfTestMod.MOD_ID + "." + name);
        }
    }

    /** A stair of this mod that 1.13 made waterloggable. */
    public static final class WaterStairs extends Stairs implements Waterloggable {
        WaterStairs() {
            super("test_water_stairs");
        }
    }

    /** A thin post water can flow through and mobs can stand in. */
    public static class Post extends Block implements Waterloggable {
        private final Need need;
        private final boolean holds;

        Post(String name, Need need, boolean holds) {
            this(name, need, holds, Material.WOOD);
        }

        Post(String name, Need need, boolean holds, Material material) {
            super(material);
            this.need = need;
            this.holds = holds;
            setRegistryName(SelfTestMod.MOD_ID, name);
            setTranslationKey(SelfTestMod.MOD_ID + "." + name);
        }

        @Override
        public Need waterNeed(IBlockState state) {
            return this.need;
        }

        @Override
        public boolean canHoldWater(IBlockState state, IBlockAccess world, BlockPos pos) {
            return this.holds;
        }

        @Override
        public void onWaterChanged(World world, BlockPos pos, IBlockState state, boolean hasWater) {
            if (!world.isRemote) {
                CHANGES.add(getRegistryName().getPath() + "@" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + "=" + hasWater);
            }
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) {
            return false;
        }

        @Override
        public boolean isFullCube(IBlockState state) {
            return false;
        }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
            return BlockFaceShape.UNDEFINED;
        }

        @Nullable
        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return NULL_AABB;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
            return new AxisAlignedBB(0.375D, 0.0D, 0.375D, 0.625D, 1.0D, 0.625D);
        }
    }

    /** A block released with its own {@code waterlogged} property, for the migration. */
    public static final class Legacy extends Post {
        public static final PropertyBool WATERLOGGED = PropertyBool.create("waterlogged");

        Legacy() {
            super("legacy", Need.OPTIONAL, true);
            setDefaultState(this.blockState.getBaseState().withProperty(WATERLOGGED, Boolean.FALSE));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, WATERLOGGED);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(WATERLOGGED) ? 1 : 0;
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(WATERLOGGED, (meta & 1) != 0);
        }
    }

    /** A composter-like block: a level in its state, a tile entity only as an adapter. */
    public static final class Bin extends net.minecraft.block.Block {
        public static final net.minecraft.block.properties.PropertyInteger LEVEL = net.minecraft.block.properties.PropertyInteger.create("level", 0, 3);

        Bin(String name) {
            super(net.minecraft.block.material.Material.WOOD);
            setRegistryName(SelfTestMod.MOD_ID, name);
            setDefaultState(this.blockState.getBaseState().withProperty(LEVEL, 0));
        }

        @Override
        protected net.minecraft.block.state.BlockStateContainer createBlockState() {
            return new net.minecraft.block.state.BlockStateContainer(this, LEVEL);
        }

        @Override
        public net.minecraft.block.state.IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(LEVEL, meta & 3);
        }

        @Override
        public int getMetaFromState(net.minecraft.block.state.IBlockState state) {
            return state.getValue(LEVEL);
        }

        @Override
        public boolean hasTileEntity(net.minecraft.block.state.IBlockState state) {
            return true;
        }

        @Override
        public net.minecraft.tileentity.TileEntity createTileEntity(net.minecraft.world.World world, net.minecraft.block.state.IBlockState state) {
            return new BinTile();
        }
    }

    public static final class BinTile extends net.minecraft.tileentity.TileEntity {
    }

    /** A door of metal that opens by hand, as a copper one. */
    public static final class HandDoor extends net.minecraft.block.BlockDoor implements com.exiledradio.backportcore.entity.HandOpenedDoor {
        HandDoor() {
            super(net.minecraft.block.material.Material.IRON);
            setRegistryName("test_hand_door");
            setTranslationKey("backportcore_selftest.test_hand_door");
        }
    }
}
