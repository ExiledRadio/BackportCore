package com.exiledradio.backportcore.supply.tile;

import java.util.Map;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.shape.Shape;
import com.exiledradio.backportcore.shape.Shapes;
import com.exiledradio.backportcore.supply.SuppliedSounds;

import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

/**
 * Core's lectern (Village &amp; Pillage's: facing, has_book, powered): holds a book ({@code Book}, {@code Page}), drawn open
 * on it. A book and quill or written book is put on it; using it takes the book back (there is no reading screen, page
 * turning or redstone without Village &amp; Pillage).
 */
public final class SuppliedLectern extends SuppliedFurniture.ShapedFacing {

    public static final PropertyBool HAS_BOOK = PropertyBool.create("has_book");
    public static final PropertyBool POWERED = PropertyBool.create("powered");
    /** Today's {@code LecternBlock} shapes: the base and post, and the sloped top by facing (drawn facing north). */
    public static final Shape COMMON = Shapes.or(Shapes.pixels(0, 0, 0, 16, 2, 16), Shapes.pixels(4, 2, 4, 12, 14, 12));
    public static final Map<EnumFacing, Shape> OUTLINE = Shapes.rotateHorizontal(Shapes.or(COMMON,
            Shapes.pixels(0, 10, 1, 16, 14, 5.333333), Shapes.pixels(0, 12, 5.333333, 16, 16, 9.666667),
            Shapes.pixels(0, 14, 9.666667, 16, 18, 14)));

    public SuppliedLectern() {
        super(Material.WOOD, MapColor.WOOD);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(HAS_BOOK, false)
                .withProperty(POWERED, false));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING, HAS_BOOK, POWERED);
    }

    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(HAS_BOOK, (meta & 4) != 0)
                .withProperty(POWERED, (meta & 8) != 0);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex() | (state.getValue(HAS_BOOK) ? 4 : 0) | (state.getValue(POWERED) ? 8 : 0);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    /** Today's outline: the sloped top by facing over the base and post. */
    @Override
    public Shape getShape(IBlockState state, IBlockAccess world, BlockPos pos) {
        return OUTLINE.get(state.getValue(FACING));
    }

    /** Today's collision: the base and post only (its top plate has no height, so is empty). */
    @Override
    public Shape getCollisionShape(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable Entity entity) {
        return COMMON;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    static boolean isBook(ItemStack s) {
        return s.getItem() == Items.WRITABLE_BOOK || s.getItem() == Items.WRITTEN_BOOK;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof Tile)) {
            return false;
        }
        Tile lectern = (Tile) te;
        ItemStack held = player.getHeldItem(hand);
        if (lectern.book.isEmpty()) {
            if (!isBook(held)) {
                return false;
            }
            if (!world.isRemote) {
                lectern.book = held.splitStack(1);
                lectern.page = 0;
                world.setBlockState(pos, state.withProperty(HAS_BOOK, true), 3);
                world.playSound(null, pos, SuppliedSounds.sound("item.book.put"), SoundCategory.BLOCKS, 1.0F, 1.0F);
                SuppliedFurniture.sync(lectern);
            }
            return true;
        }
        if (!world.isRemote) {
            ItemStack book = lectern.book;
            lectern.book = ItemStack.EMPTY;
            world.setBlockState(pos, state.withProperty(HAS_BOOK, false), 3);
            if (!player.inventory.addItemStackToInventory(book)) {
                player.dropItem(book, false);
            }
            SuppliedFurniture.sync(lectern);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof Tile && !((Tile) te).book.isEmpty()) {
            spawnAsEntity(world, pos.up(), ((Tile) te).book);
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean hasComparatorInputOverride(IBlockState state) {
        return true;
    }

    /** Today's: 1 with a book, rising to 15 on its last page. */
    @Override
    @SuppressWarnings("deprecation")
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof Tile) || ((Tile) te).book.isEmpty()) {
            return 0;
        }
        Tile l = (Tile) te;
        NBTTagCompound tag = l.book.getTagCompound();
        int pages = tag == null ? 1 : Math.max(1, tag.getTagList("pages", Constants.NBT.TAG_STRING).tagCount());
        float f = pages > 1 ? l.page / (pages - 1.0F) : 1.0F;
        return (int) Math.floor(f * 14.0F) + 1;
    }

    /** Village &amp; Pillage's keys: {@code Book} and {@code Page}, only while it holds a book. */
    public static final class Tile extends SuppliedFurniture.Synced {
        public ItemStack book = ItemStack.EMPTY;
        public int page;

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.book = tag.hasKey("Book", Constants.NBT.TAG_COMPOUND) ? new ItemStack(tag.getCompoundTag("Book")) : ItemStack.EMPTY;
            this.page = tag.getInteger("Page");
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (!this.book.isEmpty()) {
                tag.setTag("Book", this.book.writeToNBT(new NBTTagCompound()));
                tag.setInteger("Page", this.page);
            }
            return tag;
        }
    }
}
