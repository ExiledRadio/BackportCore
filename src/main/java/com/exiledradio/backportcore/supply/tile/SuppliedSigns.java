package com.exiledradio.backportcore.supply.tile;

import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.BlockSign;
import net.minecraft.block.BlockStandingSign;
import net.minecraft.block.BlockWallSign;
import net.minecraft.block.SoundType;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

import java.util.Random;
import java.util.function.Supplier;

/**
 * Signs and hanging signs of today's woods (standing, wall, ceiling and wall hanging), Core's copies of the family's.
 *
 * <p>Each copy has its owner's metadata: a standing or ceiling sign's rotation, a wall sign's facing, as 1.12.2's
 * signs store them. The tile is a {@link Tile}, a {@link TileEntitySign}: the front lines are 1.12.2's
 * {@code Text1}-{@code Text4}, the front color Village &amp; Pillage's dye key in the tile's Forge data, and the back side,
 * the glow and the wax Trails &amp; Tales' sign data ({@code ForgeCaps/trailsandtalesbackport:sign}), which Core keeps
 * and writes back itself while Trails &amp; Tales is absent. So a sign keeps both sides through a rename to its owner
 * in either direction. Boards are today's block models; the text is drawn by {@code client.SignTextRenderer}.
 *
 * <p>Editing is 1.12.2's sign screen, front only. Dyeing, glow ink and wax come with Trails &amp; Tales.
 *
 * @since 1.6.0
 */
public final class SuppliedSigns {

    /** Trails &amp; Tales' sign data key in {@code ForgeCaps}. */
    public static final String SIDES_KEY = "trailsandtalesbackport:sign";
    /** Village &amp; Pillage's front color key in the tile's Forge data (a dye name). */
    public static final String COLOR_KEY = "villagerbackport:Color";

    private SuppliedSigns() {
    }

    /** @return the wood of a sign block's registry path: {@code cherry_wall_hanging_sign} is {@code cherry} */
    public static String wood(String path) {
        for (String suffix : new String[] {"_wall_hanging_sign", "_hanging_sign", "_wall_sign", "_sign"}) {
            if (path.endsWith(suffix)) {
                return path.substring(0, path.length() - suffix.length());
            }
        }
        return path;
    }

    // ---- the tile

    /**
     * A supplied sign's tile. Every owner's sign tile has its own id (one class per id); which wood it is comes from
     * its block, as for every sign tile of the family.
     */
    public abstract static class Tile extends TileEntitySign {
        /** Trails &amp; Tales' sign data as read, written back while no capability of that mod writes it. */
        private NBTTagCompound sides;
        public final ITextComponent[] backText = {new TextComponentString(""), new TextComponentString(""),
                new TextComponentString(""), new TextComponentString("")};

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            NBTTagCompound caps = tag.getCompoundTag("ForgeCaps");
            this.sides = caps.hasKey(SIDES_KEY, Constants.NBT.TAG_COMPOUND) ? caps.getCompoundTag(SIDES_KEY).copy() : null;
            NBTTagList lines = this.sides == null ? new NBTTagList()
                    : this.sides.getCompoundTag("back_text").getTagList("messages", Constants.NBT.TAG_STRING);
            for (int i = 0; i < 4; i++) {
                ITextComponent c = null;
                if (i < lines.tagCount()) {
                    try {
                        c = ITextComponent.Serializer.jsonToComponent(lines.getStringTagAt(i));
                    } catch (RuntimeException e) {
                        c = null;
                    }
                }
                this.backText[i] = c != null ? c : new TextComponentString("");
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.sides != null) {
                NBTTagCompound caps = tag.getCompoundTag("ForgeCaps");
                if (!caps.hasKey(SIDES_KEY)) {
                    caps.setTag(SIDES_KEY, this.sides.copy());
                    tag.setTag("ForgeCaps", caps);
                }
            }
            return tag;
        }

        /** @return a dye name, black when none */
        public String frontColor() {
            String c = getTileData().getString(COLOR_KEY);
            return c.isEmpty() ? "black" : c;
        }

        public String backColor() {
            String c = this.sides == null ? "" : this.sides.getCompoundTag("back_text").getString("color");
            return c.isEmpty() ? "black" : c;
        }

        public boolean glowing(boolean front) {
            return this.sides != null && this.sides.getCompoundTag(front ? "front_text" : "back_text").getBoolean("has_glowing_text");
        }

        public boolean hasBack() {
            for (ITextComponent c : this.backText) {
                if (!c.getUnformattedText().isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
            return oldState.getBlock() != newState.getBlock();
        }
    }

    /** Village &amp; Pillage's woods (spruce, birch, jungle, acacia, dark oak): {@code villagerbackport:wood_sign}. */
    public static final class TileVillage extends Tile {
    }

    /** Nether Update's crimson and warped: {@code netherupdatebackport:nether_sign}. */
    public static final class TileNether extends Tile {
    }

    /** Wild Update's mangrove: {@code wildupdatebackport:mangrove_sign}. */
    public static final class TileMangrove extends Tile {
    }

    /** Trails &amp; Tales' cherry and bamboo: {@code trailsandtalesbackport:sign}. */
    public static final class TileTrails extends Tile {
    }

    /** Tricky Trials' pale oak: {@code trickytrialsbackport:sign}. */
    public static final class TileTricky extends Tile {
    }

    /** Game Drops' poplar: {@code gamedropsbackport:sign}. */
    public static final class TileDrops extends Tile {
    }

    /** Every hanging sign Trails &amp; Tales has: {@code trailsandtalesbackport:hanging_sign}, with its {@code Attached}. */
    public static class TileHanging extends Tile {
        private boolean attached;

        public boolean attached() {
            return this.attached;
        }

        public void setAttached(boolean attached) {
            this.attached = attached;
            markDirty();
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.attached = tag.getBoolean("Attached");
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setBoolean("Attached", this.attached);
            return tag;
        }
    }

    /**
     * A hanging sign no backport has (pale oak's): its own id, never renamed, so the hanging signs Trails &amp; Tales has
     * rename to its tile even while Core still supplies this one.
     */
    public static final class TileHangingCore extends TileHanging {
    }

    // ---- standing and wall signs

    public static class Standing extends BlockStandingSign {
        private final Supplier<? extends Tile> tile;
        Item item;

        /** Today's board is a block model (1.12.2's sign is drawn whole by its renderer). */
        @Override
        @SuppressWarnings("deprecation")
        public net.minecraft.util.EnumBlockRenderType getRenderType(IBlockState state) {
            return net.minecraft.util.EnumBlockRenderType.MODEL;
        }

        @Override
        @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
        public net.minecraft.util.BlockRenderLayer getRenderLayer() {
            return net.minecraft.util.BlockRenderLayer.CUTOUT;
        }

        public Standing(Supplier<? extends Tile> tile) {
            this.tile = tile;
            disableStats();
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return this.tile.get();
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) {
            return this.item;
        }

        @Override
        public ItemStack getItem(World world, BlockPos pos, IBlockState state) {
            return new ItemStack(this.item);
        }
    }

    public static class Wall extends BlockWallSign {
        private final Supplier<? extends Tile> tile;
        Item item;

        /** Today's board is a block model (1.12.2's sign is drawn whole by its renderer). */
        @Override
        @SuppressWarnings("deprecation")
        public net.minecraft.util.EnumBlockRenderType getRenderType(IBlockState state) {
            return net.minecraft.util.EnumBlockRenderType.MODEL;
        }

        @Override
        @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
        public net.minecraft.util.BlockRenderLayer getRenderLayer() {
            return net.minecraft.util.BlockRenderLayer.CUTOUT;
        }

        public Wall(Supplier<? extends Tile> tile) {
            this.tile = tile;
            disableStats();
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return this.tile.get();
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) {
            return this.item;
        }

        @Override
        public ItemStack getItem(World world, BlockPos pos, IBlockState state) {
            return new ItemStack(this.item);
        }
    }

    /** A standing sign that holds water, as every family sign but Tricky Trials' pale oak does. */
    public static final class WetStanding extends Standing implements Waterloggable {
        public WetStanding(Supplier<? extends Tile> tile) {
            super(tile);
        }
    }

    public static final class WetWall extends Wall implements Waterloggable {
        public WetWall(Supplier<? extends Tile> tile) {
            super(tile);
        }
    }

    /** The sign item: 1.12.2's {@code ItemSign} placement with this wood's two blocks; burns for 200 ticks. */
    public static final class SignItem extends Item {
        private final Standing standing;
        private final Wall wall;

        public SignItem(Standing standing, Wall wall) {
            this.standing = standing;
            this.wall = wall;
            this.maxStackSize = 16;
            standing.item = this;
            wall.item = this;
            setCreativeTab(standing.getCreativeTab());
        }

        /** The block's name, as an {@code ItemBlock} has it. */
        @Override
        public String getTranslationKey() {
            return this.standing.getTranslationKey();
        }

        @Override
        public String getTranslationKey(ItemStack stack) {
            return getTranslationKey();
        }

        @Override
        public int getItemBurnTime(ItemStack stack) {
            return this.standing.getDefaultState().getMaterial() == net.minecraft.block.material.Material.WOOD
                    && !"crimson".equals(wood(this.standing.getRegistryName().getPath()))
                    && !"warped".equals(wood(this.standing.getRegistryName().getPath())) ? 200 : 0;
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing,
                                          float hitX, float hitY, float hitZ) {
            IBlockState clicked = world.getBlockState(pos);
            boolean replaceable = clicked.getBlock().isReplaceable(world, pos);
            if (facing == EnumFacing.DOWN || !(clicked.getMaterial().isSolid() || replaceable)
                    || (replaceable && facing != EnumFacing.UP)) {
                return EnumActionResult.FAIL;
            }
            pos = pos.offset(facing);
            ItemStack stack = player.getHeldItem(hand);
            if (!player.canPlayerEdit(pos, facing, stack) || !this.standing.canPlaceBlockAt(world, pos)) {
                return EnumActionResult.FAIL;
            }
            if (world.isRemote) {
                return EnumActionResult.SUCCESS;
            }
            pos = replaceable ? pos.down() : pos;
            if (facing == EnumFacing.UP) {
                int rotation = MathHelper.floor((player.rotationYaw + 180.0F) * 16.0F / 360.0F + 0.5D) & 15;
                world.setBlockState(pos, this.standing.getDefaultState().withProperty(BlockStandingSign.ROTATION, rotation), 11);
            } else {
                world.setBlockState(pos, this.wall.getDefaultState().withProperty(BlockWallSign.FACING, facing), 11);
            }
            TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof TileEntitySign && !ItemBlock.setTileEntityNBT(world, player, pos, stack)) {
                player.openEditSign((TileEntitySign) tile);
            }
            if (player instanceof EntityPlayerMP) {
                CriteriaTriggers.PLACED_BLOCK.trigger((EntityPlayerMP) player, pos, stack);
            }
            stack.shrink(1);
            return EnumActionResult.SUCCESS;
        }
    }

    // ---- hanging signs (Trails & Tales' layout)

    private static AxisAlignedBB box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return new AxisAlignedBB(x1 / 16, y1 / 16, z1 / 16, x2 / 16, y2 / 16, z2 / 16);
    }

    /** A hanging sign: under a block (ceiling) or between two (wall); both hold water. */
    public abstract static class Hanging extends BlockSign implements Waterloggable {
        Item item;

        /** Today's board is a block model (1.12.2's sign is drawn whole by its renderer). */
        @Override
        @SuppressWarnings("deprecation")
        public net.minecraft.util.EnumBlockRenderType getRenderType(IBlockState state) {
            return net.minecraft.util.EnumBlockRenderType.MODEL;
        }

        @Override
        @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
        public net.minecraft.util.BlockRenderLayer getRenderLayer() {
            return net.minecraft.util.BlockRenderLayer.CUTOUT;
        }
        /** False for a hanging sign no backport has: its tile keeps Core's own id. */
        private final boolean ownedTile;

        Hanging(SoundType sound, boolean owned) {
            setSoundType(sound);
            disableStats();
            this.ownedTile = owned;
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return this.ownedTile ? new TileHanging() : new TileHangingCore();
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) {
            return this.item;
        }

        @Override
        public ItemStack getItem(World world, BlockPos pos, IBlockState state) {
            return new ItemStack(this.item);
        }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
            return BlockFaceShape.UNDEFINED;
        }

        public abstract boolean canStay(World world, BlockPos pos, IBlockState state);

        @Override
        @SuppressWarnings("deprecation")
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
            if (!canStay(world, pos, state)) {
                dropBlockAsItem(world, pos, state, 0);
                world.setBlockToAir(pos);
                return;
            }
            super.neighborChanged(state, world, pos, block, from);
        }

        @Override
        public boolean canPlaceBlockAt(World world, BlockPos pos) {
            return world.getBlockState(pos).getBlock().isReplaceable(world, pos);
        }
    }

    public static final class Ceiling extends Hanging {
        public static final PropertyInteger ROTATION = PropertyInteger.create("rotation", 0, 15);
        public static final PropertyBool ATTACHED = PropertyBool.create("attached");

        private static final AxisAlignedBB ANY = box(3, 0, 3, 13, 16, 13);
        private static final AxisAlignedBB ALONG_X = box(1, 0, 7, 15, 10, 9);
        private static final AxisAlignedBB ALONG_Z = box(7, 0, 1, 9, 10, 15);

        public Ceiling(SoundType sound, boolean owned) {
            super(sound, owned);
            setDefaultState(this.blockState.getBaseState().withProperty(ROTATION, 0).withProperty(ATTACHED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, ROTATION, ATTACHED);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(ROTATION, meta & 15);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(ROTATION);
        }

        /** {@code attached} is the tile's, as Trails &amp; Tales keeps it. */
        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
            TileEntity tile = world.getTileEntity(pos);
            return state.withProperty(ATTACHED, tile instanceof TileHanging && ((TileHanging) tile).attached());
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
            int r = state.getValue(ROTATION);
            return r == 0 || r == 8 ? ALONG_X : r == 4 || r == 12 ? ALONG_Z : ANY;
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState state, Rotation rotation) {
            return state.withProperty(ROTATION, rotation.rotate(state.getValue(ROTATION), 16));
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withMirror(IBlockState state, Mirror mirror) {
            return state.withProperty(ROTATION, mirror.mirrorRotation(state.getValue(ROTATION), 16));
        }

        @Override
        public boolean canStay(World world, BlockPos pos, IBlockState state) {
            return holdsCenter(world, pos.up());
        }

        /** Today's {@code Block.canSupportCenter} below the block above, or a block whose box covers the middle. */
        @SuppressWarnings("deprecation")
        static boolean holdsCenter(World world, BlockPos above) {
            IBlockState s = world.getBlockState(above);
            if (s.isSideSolid(world, above, EnumFacing.DOWN)) {
                return true;
            }
            if (s.getBlock() instanceof Hanging) {
                return false;
            }
            AxisAlignedBB b = s.getCollisionBoundingBox(world, above);
            if (b == null || b == Block.NULL_AABB) {
                return false;
            }
            return b.minY <= 0.0D && b.minX <= 7 / 16.0 && b.maxX >= 9 / 16.0 && b.minZ <= 7 / 16.0 && b.maxZ >= 9 / 16.0;
        }

        static boolean fullBelow(World world, BlockPos above) {
            return world.getBlockState(above).getBlockFaceShape(world, above, EnumFacing.DOWN) == BlockFaceShape.SOLID;
        }
    }

    public static final class WallHanging extends Hanging {
        public static final PropertyDirection FACING = BlockHorizontal.FACING;

        private static final AxisAlignedBB NORTH_SOUTH = box(0, 0, 6, 16, 16, 10);
        private static final AxisAlignedBB EAST_WEST = box(6, 0, 0, 10, 16, 16);

        public WallHanging(SoundType sound, boolean owned) {
            super(sound, owned);
            setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACING);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            EnumFacing f = EnumFacing.byIndex(meta);
            return getDefaultState().withProperty(FACING, f.getAxis() == EnumFacing.Axis.Y ? EnumFacing.NORTH : f);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(FACING).getIndex();
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
            return state.getValue(FACING).getAxis() == EnumFacing.Axis.Z ? NORTH_SOUTH : EAST_WEST;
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

        @Override
        public boolean canStay(World world, BlockPos pos, IBlockState state) {
            EnumFacing f = state.getValue(FACING);
            return attachesTo(world, state, pos.offset(f.rotateY()), f.rotateYCCW())
                    || attachesTo(world, state, pos.offset(f.rotateYCCW()), f.rotateY());
        }

        private static boolean attachesTo(World world, IBlockState sign, BlockPos at, EnumFacing face) {
            IBlockState s = world.getBlockState(at);
            if (s.getBlock() instanceof WallHanging) {
                return s.getValue(FACING).getAxis() == sign.getValue(FACING).getAxis();
            }
            return s.getBlockFaceShape(world, at, face) == BlockFaceShape.SOLID;
        }
    }

    /** The hanging sign item (Trails &amp; Tales' placement): on a block's side between two blocks, or under one. */
    public static final class HangingItem extends Item {
        private final Ceiling ceiling;
        private final WallHanging wall;

        public HangingItem(Ceiling ceiling, WallHanging wall) {
            this.ceiling = ceiling;
            this.wall = wall;
            this.maxStackSize = 16;
            ceiling.item = this;
            wall.item = this;
            setCreativeTab(ceiling.getCreativeTab());
        }

        @Override
        public String getTranslationKey() {
            return this.ceiling.getTranslationKey();
        }

        @Override
        public String getTranslationKey(ItemStack stack) {
            return getTranslationKey();
        }

        @Override
        public int getItemBurnTime(ItemStack stack) {
            String w = wood(this.ceiling.getRegistryName().getPath());
            return "crimson".equals(w) || "warped".equals(w) ? 0 : 800;
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing,
                                          float hitX, float hitY, float hitZ) {
            IBlockState clicked = world.getBlockState(pos);
            BlockPos at = clicked.getBlock().isReplaceable(world, pos) ? pos : pos.offset(facing);
            ItemStack stack = player.getHeldItem(hand);
            if (!world.getBlockState(at).getBlock().isReplaceable(world, at) || !player.canPlayerEdit(at, facing, stack)) {
                return EnumActionResult.FAIL;
            }
            IBlockState state = null;
            boolean attached = false;
            if (facing.getAxis().isHorizontal()) {
                IBlockState w = wallState(player, facing);
                if (this.wall.canStay(world, at, w)) {
                    state = w;
                }
            }
            if (state == null && Ceiling.holdsCenter(world, at.up())) {
                attached = !Ceiling.fullBelow(world, at.up()) || player.isSneaking();
                state = this.ceiling.getDefaultState().withProperty(Ceiling.ROTATION, rotation(player, attached));
            }
            if (state == null) {
                return EnumActionResult.FAIL;
            }
            if (world.isRemote) {
                return EnumActionResult.SUCCESS;
            }
            world.setBlockState(at, state, 11);
            TileEntity tile = world.getTileEntity(at);
            if (tile instanceof TileHanging) {
                ((TileHanging) tile).setAttached(attached);
                IBlockState now = world.getBlockState(at);
                world.notifyBlockUpdate(at, now, now, 3);
                if (!ItemBlock.setTileEntityNBT(world, player, at, stack)) {
                    player.openEditSign((TileHanging) tile);
                }
            }
            SoundType sound = state.getBlock().getSoundType(state, world, at, player);
            world.playSound(null, at, sound.getPlaceSound(), SoundCategory.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
            if (player instanceof EntityPlayerMP) {
                CriteriaTriggers.PLACED_BLOCK.trigger((EntityPlayerMP) player, at, stack);
            }
            if (!player.capabilities.isCreativeMode) {
                stack.shrink(1);
            }
            return EnumActionResult.SUCCESS;
        }

        IBlockState wallState(EntityPlayer player, EnumFacing clickedFace) {
            EnumFacing a = clickedFace.rotateY();
            double yaw = Math.toRadians(player.rotationYaw);
            double along = a.getXOffset() * -Math.sin(yaw) + a.getZOffset() * Math.cos(yaw);
            EnumFacing look = along >= 0 ? a : a.getOpposite();
            return this.wall.getDefaultState().withProperty(WallHanging.FACING, look.getOpposite());
        }

        static int rotation(EntityPlayer player, boolean attached) {
            if (attached) {
                return MathHelper.floor((player.rotationYaw + 180.0F) * 16.0F / 360.0F + 0.5D) & 15;
            }
            switch (player.getHorizontalFacing().getOpposite()) {
                case NORTH:
                    return 8;
                case EAST:
                    return 12;
                case WEST:
                    return 4;
                default:
                    return 0;
            }
        }
    }
}
