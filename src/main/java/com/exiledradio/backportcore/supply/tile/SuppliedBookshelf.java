package com.exiledradio.backportcore.supply.tile;

import com.exiledradio.backportcore.supply.SuppliedSounds;

import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

/**
 * Core's chiseled bookshelf (Trails &amp; Tales': facing; the six slots from the tile): books go in and come out by the
 * slot used, with today's sounds and comparator signal. Its {@code Items} are Trails &amp; Tales' (an item handler's
 * compound); today's list from a structure reads too.
 */
public final class SuppliedBookshelf extends SuppliedFurniture.Facing {

    public static final PropertyBool[] SLOTS = new PropertyBool[6];

    static {
        for (int i = 0; i < 6; i++) {
            SLOTS[i] = PropertyBool.create("slot_" + i + "_occupied");
        }
    }

    public SuppliedBookshelf() {
        super(Material.WOOD, MapColor.WOOD);
        IBlockState s = this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH);
        for (PropertyBool p : SLOTS) {
            s = s.withProperty(p, false);
        }
        setDefaultState(s);
    }

    @Override
    protected BlockStateContainer createBlockState() {
        IProperty<?>[] all = new IProperty<?>[7];
        all[0] = FACING;
        System.arraycopy(SLOTS, 0, all, 1, 6);
        return new BlockStateContainer(this, all);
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

    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof Tile) {
            for (int i = 0; i < 6; i++) {
                state = state.withProperty(SLOTS[i], !((Tile) te).items.get(i).isEmpty());
            }
        }
        return state;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new Tile();
    }

    /** Today's {@code #bookshelf_books}. */
    static boolean isBook(ItemStack s) {
        Item i = s.getItem();
        return i == Items.BOOK || i == Items.WRITABLE_BOOK || i == Items.WRITTEN_BOOK || i == Items.ENCHANTED_BOOK
                || i == Items.KNOWLEDGE_BOOK;
    }

    /** Today's {@code getHitSlot}: three columns, two rows, as the front is seen. */
    static int slot(EnumFacing face, float hitX, float hitY, float hitZ) {
        float x;
        switch (face) {
            case NORTH:
                x = 1.0F - hitX;
                break;
            case SOUTH:
                x = hitX;
                break;
            case WEST:
                x = hitZ;
                break;
            default:
                x = 1.0F - hitZ;
                break;
        }
        int col = x < 0.375F ? 0 : x < 0.6875F ? 1 : 2;
        return col + (hitY >= 0.5F ? 0 : 3);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing side, float hitX, float hitY, float hitZ) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof Tile) || side != state.getValue(FACING)) {
            return false;
        }
        Tile shelf = (Tile) te;
        int slot = slot(side, hitX, hitY, hitZ);
        ItemStack held = player.getHeldItem(hand);
        ItemStack in = shelf.items.get(slot);
        if (in.isEmpty()) {
            if (!isBook(held)) {
                return false;
            }
            if (!world.isRemote) {
                boolean enchanted = held.getItem() == Items.ENCHANTED_BOOK;
                shelf.items.set(slot, player.capabilities.isCreativeMode ? copyOne(held) : held.splitStack(1));
                shelf.last = slot;
                world.playSound(null, pos, SuppliedSounds.sound(enchanted ? "block.chiseled_bookshelf.insert.enchanted"
                        : "block.chiseled_bookshelf.insert"), SoundCategory.BLOCKS, 1.0F, 1.0F);
                SuppliedFurniture.sync(shelf);
            }
            return true;
        }
        if (!world.isRemote) {
            boolean enchanted = in.getItem() == Items.ENCHANTED_BOOK;
            shelf.items.set(slot, ItemStack.EMPTY);
            shelf.last = slot;
            if (!player.inventory.addItemStackToInventory(in)) {
                player.dropItem(in, false);
            }
            world.playSound(null, pos, SuppliedSounds.sound(enchanted ? "block.chiseled_bookshelf.pickup.enchanted"
                    : "block.chiseled_bookshelf.pickup"), SoundCategory.BLOCKS, 1.0F, 1.0F);
            SuppliedFurniture.sync(shelf);
        }
        return true;
    }

    private static ItemStack copyOne(ItemStack s) {
        ItemStack c = s.copy();
        c.setCount(1);
        return c;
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

    @Override
    @SuppressWarnings("deprecation")
    public boolean hasComparatorInputOverride(IBlockState state) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof Tile ? ((Tile) te).last + 1 : 0;
    }

    /**
     * Trails &amp; Tales' keys: {@code Items} as an item handler's compound ({@code {Items: [{Slot: int, ...}], Size}}) and
     * {@code last_interacted_slot}. Today's {@code Items} list (byte {@code Slot}) from a structure reads too.
     */
    public static final class Tile extends SuppliedFurniture.Synced {
        public final NonNullList<ItemStack> items = NonNullList.withSize(6, ItemStack.EMPTY);
        int last = -1;

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            for (int i = 0; i < 6; i++) {
                this.items.set(i, ItemStack.EMPTY);
            }
            NBTTagList list = tag.hasKey("Items", Constants.NBT.TAG_COMPOUND)
                    ? tag.getCompoundTag("Items").getTagList("Items", Constants.NBT.TAG_COMPOUND)
                    : tag.getTagList("Items", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound s = list.getCompoundTagAt(i);
                int slot = s.getInteger("Slot");
                if (slot >= 0 && slot < 6) {
                    this.items.set(slot, new ItemStack(s));
                }
            }
            this.last = tag.hasKey("last_interacted_slot") ? tag.getInteger("last_interacted_slot") : -1;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            NBTTagList list = new NBTTagList();
            for (int i = 0; i < 6; i++) {
                if (!this.items.get(i).isEmpty()) {
                    NBTTagCompound s = this.items.get(i).writeToNBT(new NBTTagCompound());
                    s.setInteger("Slot", i);
                    list.appendTag(s);
                }
            }
            NBTTagCompound handler = new NBTTagCompound();
            handler.setTag("Items", list);
            handler.setInteger("Size", 6);
            tag.setTag("Items", handler);
            tag.setInteger("last_interacted_slot", this.last);
            return tag;
        }
    }
}
