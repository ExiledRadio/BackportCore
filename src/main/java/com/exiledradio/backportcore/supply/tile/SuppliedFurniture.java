package com.exiledradio.backportcore.supply.tile;

import com.exiledradio.backportcore.supply.SuppliedSounds;
import com.exiledradio.backportcore.shape.Shape;
import com.exiledradio.backportcore.shape.ShapedBlock;
import com.exiledradio.backportcore.shape.ShapedBlocks;
import com.exiledradio.backportcore.shape.Shapes;
import com.exiledradio.backportcore.shape.StateShapes;
import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.ITickable;
import net.minecraft.util.Mirror;
import net.minecraft.util.NonNullList;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Core's lectern, bell, beehive and bee nest, chiseled bookshelf and shelves, with their owners' metadata and tile
 * keys. What each does:
 * <ul>
 * <li><b>Lectern</b> (Village &amp; Pillage: facing, has_book, powered): holds a book ({@code Book}, {@code Page}),
 * drawn open on it. A book and quill or written book is put on it; using it takes the book back (there is no
 * reading screen, page turning or redstone without Village &amp; Pillage).</li>
 * <li><b>Bell</b> (Village &amp; Pillage: facing, attachment): rings and swings when hit where today's rings, or on a
 * redstone signal. Raiders are not shown (Village &amp; Pillage's).</li>
 * <li><b>Beehive and bee nest</b> (Buzzy Bees: facing; honey level from the tile's {@code HoneyLevel}): keep their
 * {@code Bees} and {@code FlowerPos} for Buzzy Bees. No bees come out and there is no honey to take.</li>
 * <li><b>Chiseled bookshelf</b> (Trails &amp; Tales: facing; the six slots from the tile): books go in and come out by
 * the slot used, with today's sounds and comparator signal. Its {@code Items} are Trails &amp; Tales' (an item
 * handler's compound); today's list from a structure reads too.</li>
 * <li><b>Shelves</b> (Tricky Trials: facing, powered; side chain from the tile): three items shown on the front;
 * using a slot swaps the held item with it. The redstone hotbar swap is Tricky Trials'.</li>
 * </ul>
 *
 * @since 1.6.0
 */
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

    // ---- the lectern

    public static final class Lectern extends ShapedFacing {
        public static final PropertyBool HAS_BOOK = PropertyBool.create("has_book");
        public static final PropertyBool POWERED = PropertyBool.create("powered");
        /** Today's {@code LecternBlock} shapes: the base and post, and the sloped top by facing (drawn facing north). */
        public static final Shape COMMON = Shapes.or(Shapes.pixels(0, 0, 0, 16, 2, 16), Shapes.pixels(4, 2, 4, 12, 14, 12));
        public static final Map<EnumFacing, Shape> OUTLINE = Shapes.rotateHorizontal(Shapes.or(COMMON,
                Shapes.pixels(0, 10, 1, 16, 14, 5.333333), Shapes.pixels(0, 12, 5.333333, 16, 16, 9.666667),
                Shapes.pixels(0, 14, 9.666667, 16, 18, 14)));

        public Lectern() {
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
            return new LecternTile();
        }

        static boolean isBook(ItemStack s) {
            return s.getItem() == Items.WRITABLE_BOOK || s.getItem() == Items.WRITTEN_BOOK;
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                        EnumFacing facing, float hitX, float hitY, float hitZ) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof LecternTile)) {
                return false;
            }
            LecternTile lectern = (LecternTile) te;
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
                    sync(lectern);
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
                sync(lectern);
            }
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof LecternTile && !((LecternTile) te).book.isEmpty()) {
                spawnAsEntity(world, pos.up(), ((LecternTile) te).book);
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
            if (!(te instanceof LecternTile) || ((LecternTile) te).book.isEmpty()) {
                return 0;
            }
            LecternTile l = (LecternTile) te;
            NBTTagCompound tag = l.book.getTagCompound();
            int pages = tag == null ? 1 : Math.max(1, tag.getTagList("pages", Constants.NBT.TAG_STRING).tagCount());
            float f = pages > 1 ? l.page / (pages - 1.0F) : 1.0F;
            return (int) Math.floor(f * 14.0F) + 1;
        }
    }

    /** Village &amp; Pillage's keys: {@code Book} and {@code Page}, only while it holds a book. */
    public static final class LecternTile extends Synced {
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

    // ---- the bell

    public enum Attachment implements IStringSerializable {
        FLOOR, CEILING, SINGLE_WALL, DOUBLE_WALL;

        @Override
        public String getName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final class Bell extends ShapedFacing {
        public static final PropertyEnum<Attachment> ATTACHMENT = PropertyEnum.create("attachment", Attachment.class);
        /** Today's {@code BellBlock} shapes. */
        public static final Shape FLOOR_NS = Shapes.pixels(0, 0, 4, 16, 16, 12);
        public static final Shape FLOOR_EW = Shapes.pixels(4, 0, 0, 12, 16, 16);
        public static final Shape BELL = Shapes.or(Shapes.pixels(5, 6, 5, 11, 13, 11), Shapes.pixels(4, 4, 4, 12, 6, 12));
        public static final Shape BETWEEN_NS = Shapes.or(BELL, Shapes.pixels(7, 13, 0, 9, 15, 16));
        public static final Shape BETWEEN_EW = Shapes.or(BELL, Shapes.pixels(0, 13, 7, 16, 15, 9));
        /** A single wall bell's bar runs to the wall it faces: drawn facing north, turned for the others. */
        public static final Map<EnumFacing, Shape> TO_WALL = Shapes.rotateHorizontal(Shapes.or(BELL, Shapes.pixels(7, 13, 0, 9, 15, 13)));
        public static final Shape CEILING = Shapes.or(BELL, Shapes.pixels(7, 13, 7, 9, 16, 9));
        private final StateShapes shapes;

        public Bell() {
            super(Material.IRON, MapColor.GOLD);
            setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(ATTACHMENT, Attachment.FLOOR));
            this.shapes = StateShapes.of(this, Bell::shapeOf);
        }

        static Shape shapeOf(IBlockState state) {
            EnumFacing facing = state.getValue(FACING);
            boolean ns = facing.getAxis() == EnumFacing.Axis.Z;
            switch (state.getValue(ATTACHMENT)) {
                case FLOOR:
                    return ns ? FLOOR_NS : FLOOR_EW;
                case CEILING:
                    return CEILING;
                case DOUBLE_WALL:
                    return ns ? BETWEEN_NS : BETWEEN_EW;
                default:
                    return TO_WALL.get(facing);
            }
        }

        /** Today's outline and collision, one shape. */
        @Override
        public Shape getShape(IBlockState state, IBlockAccess world, BlockPos pos) {
            return this.shapes.get(state);
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACING, ATTACHMENT);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3))
                    .withProperty(ATTACHMENT, Attachment.values()[(meta >> 2) & 3]);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(FACING).getHorizontalIndex() | state.getValue(ATTACHMENT).ordinal() << 2;
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new BellTile();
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


        /** Today's placement: by the face clicked, a wall bell between two blocks when both sides hold it. */
        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing clicked, float hitX, float hitY, float hitZ,
                                                int meta, EntityLivingBase placer) {
            if (clicked == EnumFacing.UP) {
                return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite())
                        .withProperty(ATTACHMENT, Attachment.FLOOR);
            }
            if (clicked == EnumFacing.DOWN) {
                return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite())
                        .withProperty(ATTACHMENT, Attachment.CEILING);
            }
            boolean both = world.getBlockState(pos.offset(clicked)).getBlockFaceShape(world, pos.offset(clicked), clicked.getOpposite())
                    == BlockFaceShape.SOLID;
            return getDefaultState().withProperty(FACING, clicked.getOpposite())
                    .withProperty(ATTACHMENT, both ? Attachment.DOUBLE_WALL : Attachment.SINGLE_WALL);
        }

        /** Today's {@code isProperHit}: the bell's body, from a side it can swing away from. */
        static boolean properHit(IBlockState state, EnumFacing side, float hitY) {
            if (side.getAxis() == EnumFacing.Axis.Y || hitY > 0.8124F) {
                return false;
            }
            EnumFacing facing = state.getValue(FACING);
            switch (state.getValue(ATTACHMENT)) {
                case FLOOR:
                    return facing.getAxis() == side.getAxis();
                case CEILING:
                    return true;
                default:
                    return facing.getAxis() != side.getAxis();
            }
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                        EnumFacing side, float hitX, float hitY, float hitZ) {
            if (!properHit(state, side, hitY)) {
                return false;
            }
            ring(world, pos, side);
            return true;
        }

        static void ring(World world, BlockPos pos, EnumFacing from) {
            if (!world.isRemote) {
                world.playSound(null, pos, SuppliedSounds.sound("block.bell.use"), SoundCategory.BLOCKS, 2.0F, 1.0F);
                world.addBlockEvent(pos, world.getBlockState(pos).getBlock(), 1, from.getIndex());
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean eventReceived(IBlockState state, World world, BlockPos pos, int id, int param) {
            TileEntity te = world.getTileEntity(pos);
            if (id == 1 && te instanceof BellTile) {
                ((BellTile) te).struck(EnumFacing.byIndex(param));
                return true;
            }
            return super.eventReceived(state, world, pos, id, param);
        }

        /** A rising redstone signal rings it, as today's. */
        @Override
        @SuppressWarnings("deprecation")
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
            TileEntity te = world.getTileEntity(pos);
            if (world.isRemote || !(te instanceof BellTile)) {
                return;
            }
            boolean powered = world.isBlockPowered(pos);
            if (powered && !((BellTile) te).powered) {
                ring(world, pos, state.getValue(FACING).rotateY());
            }
            ((BellTile) te).powered = powered;
        }
    }

    /** Village &amp; Pillage's bell tile: nothing saved; the swing is the client's. */
    public static final class BellTile extends TileEntity implements ITickable {
        public int ringTicks;
        public boolean ringing;
        public EnumFacing struckFrom = EnumFacing.NORTH;
        boolean powered;

        void struck(EnumFacing from) {
            this.struckFrom = from;
            this.ringTicks = 0;
            this.ringing = true;
        }

        @Override
        public void update() {
            if (this.ringing && ++this.ringTicks >= 50) {
                this.ringing = false;
                this.ringTicks = 0;
            }
        }

        @Override
        public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
            return oldState.getBlock() != newState.getBlock();
        }
    }

    // ---- beehives

    public static final class Hive extends Facing {
        public static final PropertyInteger HONEY_LEVEL = PropertyInteger.create("honey_level", 0, 5);

        public Hive() {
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
            int level = te instanceof HiveTile ? Math.max(0, Math.min(5, ((HiveTile) te).honey)) : 0;
            return state.withProperty(HONEY_LEVEL, level);
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new HiveTile();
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
            return te instanceof HiveTile ? Math.max(0, Math.min(5, ((HiveTile) te).honey)) : 0;
        }
    }

    /** Buzzy Bees' keys: {@code Bees}, {@code FlowerPos} and {@code HoneyLevel}, kept as they are. */
    public static final class HiveTile extends Synced {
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

    // ---- the chiseled bookshelf

    public static final class Bookshelf extends Facing {
        public static final PropertyBool[] SLOTS = new PropertyBool[6];

        static {
            for (int i = 0; i < 6; i++) {
                SLOTS[i] = PropertyBool.create("slot_" + i + "_occupied");
            }
        }

        public Bookshelf() {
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
            if (te instanceof BookshelfTile) {
                for (int i = 0; i < 6; i++) {
                    state = state.withProperty(SLOTS[i], !((BookshelfTile) te).items.get(i).isEmpty());
                }
            }
            return state;
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new BookshelfTile();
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
            if (!(te instanceof BookshelfTile) || side != state.getValue(FACING)) {
                return false;
            }
            BookshelfTile shelf = (BookshelfTile) te;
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
                    sync(shelf);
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
                sync(shelf);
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
            if (te instanceof BookshelfTile) {
                for (ItemStack s : ((BookshelfTile) te).items) {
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
            return te instanceof BookshelfTile ? ((BookshelfTile) te).last + 1 : 0;
        }
    }

    /**
     * Trails &amp; Tales' keys: {@code Items} as an item handler's compound ({@code {Items: [{Slot: int, ...}], Size}}) and
     * {@code last_interacted_slot}. Today's {@code Items} list (byte {@code Slot}) from a structure reads too.
     */
    public static final class BookshelfTile extends Synced {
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

    // ---- shelves

    public enum SideChain implements IStringSerializable {
        UNCONNECTED, RIGHT, CENTER, LEFT;

        @Override
        public String getName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final class Shelf extends Facing implements Waterloggable {
        public static final PropertyBool POWERED = PropertyBool.create("powered");
        public static final PropertyEnum<SideChain> SIDE_CHAIN = PropertyEnum.create("side_chain", SideChain.class);
        /** By horizontal index (south, west, north, east): the shelf against the block behind its front. */
        private static final AxisAlignedBB[] BOXES = {
                new AxisAlignedBB(0, 0, 0, 1, 1, 5 / 16D), new AxisAlignedBB(11 / 16D, 0, 0, 1, 1, 1),
                new AxisAlignedBB(0, 0, 11 / 16D, 1, 1, 1), new AxisAlignedBB(0, 0, 0, 5 / 16D, 1, 1)};

        public Shelf() {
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
            return te instanceof ShelfTile && state.getValue(POWERED) ? state.withProperty(SIDE_CHAIN, ((ShelfTile) te).sideChain) : state;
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
            return new ShelfTile();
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
            if (!(te instanceof ShelfTile) || side != state.getValue(FACING)) {
                return false;
            }
            ShelfTile shelf = (ShelfTile) te;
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
                sync(shelf);
            }
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof ShelfTile) {
                for (ItemStack s : ((ShelfTile) te).items) {
                    if (!s.isEmpty()) {
                        InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), s);
                    }
                }
            }
            super.breakBlock(world, pos, state);
        }
    }

    /** Tricky Trials' keys: {@code Items} (three, written even when empty), {@code align_items_to_bottom}, {@code side_chain}. */
    public static final class ShelfTile extends Synced {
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
