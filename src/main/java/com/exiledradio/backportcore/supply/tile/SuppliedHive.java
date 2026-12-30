package com.exiledradio.backportcore.supply.tile;

import javax.annotation.Nullable;

import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

/**
 * Core's beehive and bee nest (Buzzy Bees': facing; honey level from the tile's {@code HoneyLevel}): keep their
 * {@code Bees} and {@code FlowerPos} for Buzzy Bees. No bees come out and there is no honey to take.
 */
public final class SuppliedHive extends SuppliedFurniture.Facing {

    public static final PropertyInteger HONEY_LEVEL = PropertyInteger.create("honey_level", 0, 5);

    public SuppliedHive() {
        super(Material.WOOD, MapColor.WOOD);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(HONEY_LEVEL, 0));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING, HONEY_LEVEL);
    }

    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex();
    }

    /** The honey level is the tile's, as Buzzy Bees keeps it. */
    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        int level = te instanceof Tile ? Math.max(0, Math.min(5, ((Tile) te).honey)) : 0;
        return state.withProperty(HONEY_LEVEL, level);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean hasComparatorInputOverride(IBlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof Tile ? Math.max(0, Math.min(5, ((Tile) te).honey)) : 0;
    }

    /** Buzzy Bees' keys: {@code Bees}, {@code FlowerPos} and {@code HoneyLevel}, kept as they are. */
    public static final class Tile extends SuppliedFurniture.Synced {
        public NBTTagList bees = new NBTTagList();
        @Nullable
        private NBTTagCompound flowerPos;
        public int honey;

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.bees = tag.getTagList("Bees", Constants.NBT.TAG_COMPOUND).copy();
            this.flowerPos = tag.hasKey("FlowerPos", Constants.NBT.TAG_COMPOUND) ? tag.getCompoundTag("FlowerPos").copy() : null;
            this.honey = tag.getInteger("HoneyLevel");
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setTag("Bees", this.bees.copy());
            if (this.flowerPos != null) {
                tag.setTag("FlowerPos", this.flowerPos.copy());
            }
            tag.setInteger("HoneyLevel", this.honey);
            return tag;
        }
    }
}
