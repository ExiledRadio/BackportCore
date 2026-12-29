package com.exiledradio.backportcore.supply.tile;

import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.supply.SuppliedSounds;
import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.item.ItemTool;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Core's decorated pot and suspicious sand and gravel, with Trails &amp; Tales' metadata and tile keys.
 * <ul>
 * <li><b>Decorated pot</b> (facing, cracked): today's model and four faces ({@code sherds}: back, left, right, front;
 * a face's pattern by the sherd's name), holding one stack ({@code item}) or a loot table, which fills when it is
 * used or broken. Using it with an item puts one in (the same item only, up to a stack); it wobbles and plays
 * today's sounds. A sword, axe, pickaxe, shovel or hoe shatters it into bricks (no sherd items without Trails &amp;
 * Tales); anything else breaks it into a pot with its faces. What it holds spills either way.</li>
 * <li><b>Suspicious sand and gravel</b> (dusted): keep their {@code LootTable}, {@code LootTableSeed}, {@code item} and
 * {@code hit_direction}. Without Trails &amp; Tales there is no brush: broken, they drop their loot (today's drop
 * nothing; their loot is the point of the block). With nothing below they break, dropping nothing, as today's do
 * when they land.</li>
 * </ul>
 *
 * @since 1.6.0
 */
public final class SuppliedArchaeology {

    private SuppliedArchaeology() {
    }

    // ---- the decorated pot

    public static final class Pot extends BlockContainer implements Waterloggable {
        public static final PropertyDirection FACING = BlockHorizontal.FACING;
        public static final PropertyBool CRACKED = PropertyBool.create("cracked");
        private static final AxisAlignedBB BOX = new AxisAlignedBB(1 / 16D, 0, 1 / 16D, 15 / 16D, 1, 15 / 16D);
        Item item;

        public Pot() {
            super(Material.ROCK, MapColor.RED_STAINED_HARDENED_CLAY);
            setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(CRACKED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACING, CRACKED);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(CRACKED, (meta & 4) != 0);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(FACING).getHorizontalIndex() | (state.getValue(CRACKED) ? 4 : 0);
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new PotTile();
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) {
            return EnumBlockRenderType.ENTITYBLOCK_ANIMATED;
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
            return BOX;
        }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
            return BlockFaceShape.UNDEFINED;
        }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ,
                                                int meta, EntityLivingBase placer) {
            return getDefaultState().withProperty(FACING, placer.getHorizontalFacing());
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                        EnumFacing facing, float hitX, float hitY, float hitZ) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof PotTile)) {
                return false;
            }
            if (world.isRemote) {
                return true;
            }
            PotTile pot = (PotTile) te;
            pot.unpack(player);
            ItemStack held = player.getHeldItem(hand);
            ItemStack in = pot.item;
            if (!held.isEmpty() && (in.isEmpty() || ItemStack.areItemsEqual(in, held) && ItemStack.areItemStackTagsEqual(in, held)
                    && in.getCount() < in.getMaxStackSize())) {
                if (in.isEmpty()) {
                    pot.item = held.copy();
                    pot.item.setCount(1);
                } else {
                    in.grow(1);
                }
                if (!player.capabilities.isCreativeMode) {
                    held.shrink(1);
                }
                float fill = (float) pot.item.getCount() / pot.item.getMaxStackSize();
                world.playSound(null, pos, SuppliedSounds.sound("block.decorated_pot.insert"), SoundCategory.BLOCKS, 1.0F, 0.7F + 0.5F * fill);
                world.addBlockEvent(pos, this, 1, 0);
                pot.changed();
            } else {
                world.playSound(null, pos, SuppliedSounds.sound("block.decorated_pot.insert_fail"), SoundCategory.BLOCKS, 1.0F, 1.0F);
                world.addBlockEvent(pos, this, 1, 1);
            }
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean eventReceived(IBlockState state, World world, BlockPos pos, int id, int param) {
            TileEntity te = world.getTileEntity(pos);
            if (id == 1 && te instanceof PotTile) {
                ((PotTile) te).wobble = param;
                ((PotTile) te).wobbleStart = world.getTotalWorldTime();
                return true;
            }
            return super.eventReceived(state, world, pos, id, param);
        }

        /** Today's {@code #breaks_decorated_pots}: the player's tool decides between shattering and the pot itself. */
        static boolean shatters(ItemStack tool) {
            Item i = tool.getItem();
            return i instanceof ItemSword || i instanceof ItemTool || i instanceof ItemHoe;
        }

        @Override
        public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, @Nullable TileEntity te, ItemStack tool) {
            player.addExhaustion(0.005F);
            if (world.isRemote || !(te instanceof PotTile)) {
                return;
            }
            PotTile pot = (PotTile) te;
            pot.unpack(player);
            if (shatters(tool)) {
                for (String s : pot.sherds) {
                    spawnAsEntity(world, pos, sherd(s));
                }
                world.playSound(null, pos, SuppliedSounds.sound("block.decorated_pot.shatter"), SoundCategory.BLOCKS, 1.0F, 1.0F);
            } else {
                spawnAsEntity(world, pos, potItem(this.item, pot.sherds));
            }
            if (!pot.item.isEmpty()) {
                spawnAsEntity(world, pos, pot.item);
                pot.item = ItemStack.EMPTY;
            }
            // removedByPlayer left the block for this (its tile was still needed).
            world.setBlockToAir(pos);
        }

        /** Broken without a player (an explosion, a piston): the pot itself and what it holds. */
        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof PotTile && !world.isRemote && ((PotTile) te).byPlayer == null) {
                PotTile pot = (PotTile) te;
                pot.unpack(null);
                if (!pot.item.isEmpty()) {
                    spawnAsEntity(world, pos, pot.item);
                    pot.item = ItemStack.EMPTY;
                }
            }
            super.breakBlock(world, pos, state);
        }

        @Override
        public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof PotTile) {
                ((PotTile) te).byPlayer = player;
            }
            return willHarvest || super.removedByPlayer(state, world, pos, player, false);
        }

        @Override
        public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
            TileEntity te = world.getTileEntity(pos);
            drops.add(potItem(this.item, te instanceof PotTile ? ((PotTile) te).sherds : PotTile.BRICKS));
        }

        @Override
        public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos,
                                      EntityPlayer player) {
            TileEntity te = world.getTileEntity(pos);
            return potItem(this.item, te instanceof PotTile ? ((PotTile) te).sherds : PotTile.BRICKS);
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
            if (!(te instanceof PotTile) || ((PotTile) te).item.isEmpty()) {
                return 0;
            }
            ItemStack s = ((PotTile) te).item;
            return 1 + (int) ((float) s.getCount() / s.getMaxStackSize() * 14.0F);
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

    /** A face's item when the pot shatters: today's sherd if this game has one, a brick otherwise. */
    static ItemStack sherd(String id) {
        if (!"minecraft:brick".equals(id)) {
            ItemStack s = ModernItems.stack(id);
            if (!s.isEmpty()) {
                return s;
            }
        }
        return new ItemStack(Items.BRICK);
    }

    /** The pot's item, its faces under {@code BlockEntityTag} (copied into the tile when it is placed), as Trails &amp; Tales'. */
    public static ItemStack potItem(Item pot, String[] sherds) {
        ItemStack stack = new ItemStack(pot);
        if (!PotTile.allBricks(sherds)) {
            NBTTagCompound be = new NBTTagCompound();
            be.setTag("sherds", PotTile.list(sherds));
            stack.setTagInfo("BlockEntityTag", be);
        }
        return stack;
    }

    /** @return the faces of a pot item, back, left, right, front */
    public static String[] sherds(ItemStack stack) {
        NBTTagCompound be = stack.getSubCompound("BlockEntityTag");
        return be == null ? PotTile.BRICKS.clone() : PotTile.read(be);
    }

    /**
     * Trails &amp; Tales' pot keys: {@code sherds} (four item ids, left out when all are bricks), {@code item}, or
     * {@code LootTable} and {@code LootTableSeed}. Sherd ids are kept as written, so a face Core cannot show (an
     * unknown pattern) is still there for Trails &amp; Tales.
     */
    public static final class PotTile extends TileEntity {
        static final String[] BRICKS = {"minecraft:brick", "minecraft:brick", "minecraft:brick", "minecraft:brick"};
        public String[] sherds = BRICKS.clone();
        public ItemStack item = ItemStack.EMPTY;
        @Nullable
        private ResourceLocation lootTable;
        private long lootTableSeed;
        /** Client: the last wobble (0 a good one, 1 a refusal) and when it started; -1 none. */
        public int wobble = -1;
        public long wobbleStart;
        @Nullable
        EntityPlayer byPlayer;

        static boolean allBricks(String[] s) {
            for (String x : s) {
                if (!"minecraft:brick".equals(x)) {
                    return false;
                }
            }
            return true;
        }

        static NBTTagList list(String[] s) {
            NBTTagList l = new NBTTagList();
            for (String x : s) {
                l.appendTag(new NBTTagString(x));
            }
            return l;
        }

        static String[] read(NBTTagCompound tag) {
            String[] out = BRICKS.clone();
            NBTTagList l = tag.getTagList("sherds", Constants.NBT.TAG_STRING);
            for (int i = 0; i < 4 && i < l.tagCount(); i++) {
                String s = l.getStringTagAt(i);
                out[i] = s.isEmpty() ? "minecraft:brick" : s;
            }
            return out;
        }

        public EnumFacing facing() {
            IBlockState s = this.world == null ? null : this.world.getBlockState(this.pos);
            return s != null && s.getBlock() instanceof Pot ? s.getValue(Pot.FACING) : EnumFacing.NORTH;
        }

        /** Today's {@code unpackLootTable}: the loot table's first stack becomes what the pot holds. */
        void unpack(@Nullable EntityPlayer player) {
            if (this.lootTable == null || !(this.world instanceof WorldServer)) {
                return;
            }
            ResourceLocation name = new ResourceLocation(ModernPalette.lootTable(this.lootTable.toString()));
            LootTable table = this.world.getLootTableManager().getLootTableFromLocation(name);
            this.lootTable = null;
            LootContext.Builder b = new LootContext.Builder((WorldServer) this.world);
            if (player != null) {
                b.withLuck(player.getLuck()).withPlayer(player);
            }
            Random r = this.lootTableSeed == 0L ? new Random() : new Random(this.lootTableSeed);
            List<ItemStack> got = new ArrayList<ItemStack>(table.generateLootForPools(r, b.build()));
            Collections.shuffle(got, r);
            for (ItemStack s : got) {
                if (!s.isEmpty()) {
                    this.item = s;
                    break;
                }
            }
            changed();
        }

        void changed() {
            markDirty();
            if (this.world != null) {
                IBlockState s = this.world.getBlockState(this.pos);
                this.world.notifyBlockUpdate(this.pos, s, s, 3);
                this.world.updateComparatorOutputLevel(this.pos, s.getBlock());
            }
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.sherds = read(tag);
            this.item = tag.hasKey("item", Constants.NBT.TAG_COMPOUND) ? new ItemStack(tag.getCompoundTag("item")) : ItemStack.EMPTY;
            if (tag.hasKey("LootTable", Constants.NBT.TAG_STRING)) {
                this.lootTable = new ResourceLocation(tag.getString("LootTable"));
                this.lootTableSeed = tag.getLong("LootTableSeed");
            } else {
                this.lootTable = null;
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (!allBricks(this.sherds)) {
                tag.setTag("sherds", list(this.sherds));
            }
            if (this.lootTable != null) {
                tag.setString("LootTable", this.lootTable.toString());
                if (this.lootTableSeed != 0L) {
                    tag.setLong("LootTableSeed", this.lootTableSeed);
                }
            } else if (!this.item.isEmpty()) {
                tag.setTag("item", this.item.writeToNBT(new NBTTagCompound()));
            }
            return tag;
        }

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

    /** The pot's item: keeps its faces; burns as nothing. */
    public static final class PotItem extends ItemBlock {
        public PotItem(Pot pot) {
            super(pot);
            pot.item = this;
            setMaxStackSize(1);
        }
    }

    // ---- suspicious sand and gravel

    public static final class Brushable extends BlockContainer {
        public static final PropertyInteger DUSTED = PropertyInteger.create("dusted", 0, 3);

        public Brushable(Material material, MapColor color) {
            super(material, color);
            setDefaultState(this.blockState.getBaseState().withProperty(DUSTED, 0));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, DUSTED);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(DUSTED, meta & 3);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(DUSTED);
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) {
            return EnumBlockRenderType.MODEL;
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new BrushableTile();
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) {
            return Items.AIR;
        }

        @Override
        protected boolean canSilkHarvest() {
            return false;
        }

        @Override
        public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
            world.scheduleUpdate(pos, this, 2);
        }

        @Override
        @SuppressWarnings("deprecation")
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
            world.scheduleUpdate(pos, this, 2);
        }

        /** Today's: with nothing to rest on it falls and breaks on landing, dropping nothing. */
        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
            if (!world.isRemote && pos.getY() > 0 && BlockFalling.canFallThrough(world.getBlockState(pos.down()))) {
                TileEntity te = world.getTileEntity(pos);
                if (te instanceof BrushableTile) {
                    ((BrushableTile) te).fell = true;
                }
                world.destroyBlock(pos, false);
            }
        }

        /** Broken: its item, or its loot table's first stack, as a brush would have uncovered. */
        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof BrushableTile && !world.isRemote && !((BrushableTile) te).fell) {
                ItemStack s = ((BrushableTile) te).uncover();
                if (!s.isEmpty()) {
                    spawnAsEntity(world, pos, s);
                }
            }
            super.breakBlock(world, pos, state);
        }
    }

    /** Trails &amp; Tales' keys: {@code LootTable}, {@code LootTableSeed}, {@code item}, {@code hit_direction}. */
    public static final class BrushableTile extends TileEntity {
        @Nullable
        private ResourceLocation lootTable;
        private long lootTableSeed;
        public ItemStack item = ItemStack.EMPTY;
        private int hitDirection = -1;
        boolean fell;

        ItemStack uncover() {
            if (this.lootTable != null && this.world instanceof WorldServer) {
                ResourceLocation name = new ResourceLocation(ModernPalette.lootTable(this.lootTable.toString()));
                LootTable table = this.world.getLootTableManager().getLootTableFromLocation(name);
                Random r = this.lootTableSeed == 0L ? new Random() : new Random(this.lootTableSeed);
                List<ItemStack> got = table.generateLootForPools(r, new LootContext.Builder((WorldServer) this.world).build());
                this.lootTable = null;
                for (ItemStack s : got) {
                    if (!s.isEmpty()) {
                        this.item = s;
                        break;
                    }
                }
            }
            ItemStack out = this.item;
            this.item = ItemStack.EMPTY;
            return out;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            if (tag.hasKey("LootTable", Constants.NBT.TAG_STRING)) {
                this.lootTable = new ResourceLocation(tag.getString("LootTable"));
                this.lootTableSeed = tag.getLong("LootTableSeed");
            } else {
                this.lootTable = null;
            }
            this.item = tag.hasKey("item", Constants.NBT.TAG_COMPOUND) ? new ItemStack(tag.getCompoundTag("item")) : ItemStack.EMPTY;
            this.hitDirection = tag.hasKey("hit_direction") ? tag.getInteger("hit_direction") : -1;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.lootTable != null) {
                tag.setString("LootTable", this.lootTable.toString());
                if (this.lootTableSeed != 0L) {
                    tag.setLong("LootTableSeed", this.lootTableSeed);
                }
            }
            if (!this.item.isEmpty()) {
                tag.setTag("item", this.item.writeToNBT(new NBTTagCompound()));
            }
            if (this.hitDirection >= 0) {
                tag.setInteger("hit_direction", this.hitDirection);
            }
            return tag;
        }

        @Override
        public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
            return oldState.getBlock() != newState.getBlock();
        }

        /** For the self-test: the loot table still to roll, or null. */
        @Nullable
        public ResourceLocation lootTable() {
            return this.lootTable;
        }
    }
}
