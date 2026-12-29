package com.exiledradio.backportcore.supply.tile;

import java.util.Locale;
import java.util.Map;

import com.exiledradio.backportcore.shape.Shape;
import com.exiledradio.backportcore.shape.Shapes;
import com.exiledradio.backportcore.shape.StateShapes;
import com.exiledradio.backportcore.supply.SuppliedSounds;

import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Core's bell (Village &amp; Pillage's: facing, attachment): rings and swings when hit where today's rings, or on a
 * redstone signal. Raiders are not shown (Village &amp; Pillage's).
 */
public final class SuppliedBell extends SuppliedFurniture.ShapedFacing {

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

    public SuppliedBell() {
        super(Material.IRON, MapColor.GOLD);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(ATTACHMENT, Attachment.FLOOR));
        this.shapes = StateShapes.of(this, SuppliedBell::shapeOf);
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
        return new Tile();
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
        if (id == 1 && te instanceof Tile) {
            ((Tile) te).struck(EnumFacing.byIndex(param));
            return true;
        }
        return super.eventReceived(state, world, pos, id, param);
    }

    /** A rising redstone signal rings it, as today's. */
    @Override
    @SuppressWarnings("deprecation")
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        TileEntity te = world.getTileEntity(pos);
        if (world.isRemote || !(te instanceof Tile)) {
            return;
        }
        boolean powered = world.isBlockPowered(pos);
        if (powered && !((Tile) te).powered) {
            ring(world, pos, state.getValue(FACING).rotateY());
        }
        ((Tile) te).powered = powered;
    }

    // ---- the bell

    public enum Attachment implements IStringSerializable {
        FLOOR, CEILING, SINGLE_WALL, DOUBLE_WALL;

        @Override
        public String getName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Village &amp; Pillage's bell tile: nothing saved; the swing is the client's. */
    public static final class Tile extends TileEntity implements ITickable {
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
}
