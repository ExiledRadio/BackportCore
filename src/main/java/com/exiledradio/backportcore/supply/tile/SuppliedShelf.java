package com.exiledradio.backportcore.supply.tile;

import java.util.Locale;

import com.exiledradio.backportcore.supply.SuppliedSounds;
import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Core's shelves (Tricky Trials': facing, powered; side chain from the tile): three items shown on the front; using a
 * slot swaps the held item with it. The redstone hotbar swap is Tricky Trials'.
 */
public final class SuppliedShelf extends SuppliedFurniture.Facing implements Waterloggable {

    public static final PropertyBool POWERED = PropertyBool.create("powered");
    public static final PropertyEnum<SideChain> SIDE_CHAIN = PropertyEnum.create("side_chain", SideChain.class);
    /** By horizontal index (south, west, north, east): the shelf against the block behind its front. */
    private static final AxisAlignedBB[] BOXES = {
            new AxisAlignedBB(0, 0, 0, 1, 1, 5 / 16D), new AxisAlignedBB(11 / 16D, 0, 0, 1, 1, 1),
            new AxisAlignedBB(0, 0, 11 / 16D, 1, 1, 1), new AxisAlignedBB(0, 0, 0, 5 / 16D, 1, 1)};

    public SuppliedShelf() {
        super(Material.WOOD, MapColor.WOOD);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(POWERED, false)
                .withProperty(SIDE_CHAIN, SideChain.UNCONNECTED));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING, POWERED, SIDE_CHAIN);
    }

    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(POWERED, (meta & 4) != 0);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex() | (state.getValue(POWERED) ? 4 : 0);
    }

    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof Tile && state.getValue(POWERED) ? state.withProperty(SIDE_CHAIN, ((Tile) te).sideChain) : state;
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

    @Override
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return BOXES[state.getValue(FACING).getHorizontalIndex()];
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return face == state.getValue(FACING).getOpposite() ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getRenderLayer() {
        return BlockRenderLayer.CUTOUT;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing side, float hitX, float hitY, float hitZ) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof Tile) || side != state.getValue(FACING)) {
            return false;
        }
        Tile shelf = (Tile) te;
        float x = side == EnumFacing.NORTH ? 1.0F - hitX : side == EnumFacing.SOUTH ? hitX : side == EnumFacing.WEST ? hitZ : 1.0F - hitZ;
        int slot = Math.min(2, (int) (x * 3.0F));
        ItemStack held = player.getHeldItem(hand);
        ItemStack in = shelf.items.get(slot);
        if (held.isEmpty() && in.isEmpty()) {
            return false;
        }
        if (!world.isRemote) {
            shelf.items.set(slot, held.isEmpty() ? ItemStack.EMPTY : held.copy());
            player.setHeldItem(hand, in);
            String sound = held.isEmpty() ? "block.shelf.take_item" : in.isEmpty() ? "block.shelf.place_item" : "block.shelf.single_swap";
            world.playSound(null, pos, SuppliedSounds.sound(sound), SoundCategory.BLOCKS, 1.0F, 1.0F);
            SuppliedFurniture.sync(shelf);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof Tile) {
            for (ItemStack s : ((Tile) te).items) {
                if (!s.isEmpty()) {
                    InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), s);
                }
            }
        }
        super.breakBlock(world, pos, state);
    }

    // ---- shelves

    public enum SideChain implements IStringSerializable {
        UNCONNECTED, RIGHT, CENTER, LEFT;

        @Override
        public String getName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Tricky Trials' keys: {@code Items} (three, written even when empty), {@code align_items_to_bottom}, {@code side_chain}. */
    public static final class Tile extends SuppliedFurniture.Synced {
        public final NonNullList<ItemStack> items = NonNullList.withSize(3, ItemStack.EMPTY);
        public boolean alignToBottom;
        SideChain sideChain = SideChain.UNCONNECTED;

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            for (int i = 0; i < 3; i++) {
                this.items.set(i, ItemStack.EMPTY);
            }
            ItemStackHelper.loadAllItems(tag, this.items);
            this.alignToBottom = tag.getBoolean("align_items_to_bottom");
            this.sideChain = SideChain.UNCONNECTED;
            for (SideChain c : SideChain.values()) {
                if (c.getName().equals(tag.getString("side_chain"))) {
                    this.sideChain = c;
                }
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            ItemStackHelper.saveAllItems(tag, this.items, true);
            tag.setBoolean("align_items_to_bottom", this.alignToBottom);
            tag.setString("side_chain", this.sideChain.getName());
            return tag;
        }
    }
}
