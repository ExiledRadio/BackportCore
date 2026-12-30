package com.exiledradio.backportcore.emulated;

import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.material.MaterialTransparent;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * 1.17's {@code minecraft:light}: an invisible block that gives off light of its {@code level} (0-15, default 15).
 * Data packs place it ({@code setblock ~ ~ ~ light[level=12]}, dynamic light packs fill air with it); its item places
 * one, and using the item on one steps its level. No collision, replaceable as air is, never broken but by commands
 * or creative players; a client with Core lets a player who holds the item target it. Registered as
 * {@code backportcore:light}; today's name maps to it.
 *
 * @since 1.9.0
 */
public class BlockModernLight extends Block implements Waterloggable {

    public static final PropertyInteger LEVEL = PropertyInteger.create("level", 0, 15);

    /** Replaceable like air, lets light and movement through. */
    public static final Material MATERIAL = new MaterialTransparent(MapColor.AIR) {
        {
            setReplaceable();
        }
    };

    /** Client: true while the player holds the light item (set by the client side); else it cannot be targeted. */
    private static volatile BooleanSupplier targetable = () -> false;

    public BlockModernLight() {
        super(MATERIAL);
        setDefaultState(this.blockState.getBaseState().withProperty(LEVEL, 15));
        setBlockUnbreakable();
        setResistance(3600000.8F);
        setLightOpacity(0);
        this.translucent = true;
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, LEVEL);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(LEVEL, meta & 15);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(LEVEL);
    }

    @Override
    public int damageDropped(IBlockState state) {
        return state.getValue(LEVEL);
    }

    @Override
    public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
        return state.getValue(LEVEL);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getLightValue(IBlockState state) {
        return state.getValue(LEVEL);
    }

    @Override
    @SuppressWarnings("deprecation")
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.INVISIBLE;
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
    @Nullable
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return NULL_AABB;
    }

    @Override
    public boolean canCollideCheck(IBlockState state, boolean hitIfLiquid) {
        return targetable.getAsBoolean();
    }

    @Override
    public boolean isPassable(IBlockAccess world, BlockPos pos) {
        return true;
    }

    @Override
    public boolean isReplaceable(IBlockAccess world, BlockPos pos) {
        // Today's light is replaced like air, except by the light item itself (which steps its level instead).
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return BlockFaceShape.UNDEFINED;
    }

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing, float hitX,
            float hitY, float hitZ) {
        ItemStack held = player.getHeldItem(hand);
        if (held.isEmpty() || held.getItem() != Item.getItemFromBlock(this) || !player.capabilities.isCreativeMode) {
            return false;
        }
        if (!world.isRemote) {
            // As today's: each use steps the level up, 15 wraps to 0.
            world.setBlockState(pos, state.withProperty(LEVEL, (state.getValue(LEVEL) + 1) & 15), 2);
        }
        return true;
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return new ItemStack(this, 1, state.getValue(LEVEL));
    }

    /** Core's client says whether the player can point at light blocks now. */
    public static void setTargetable(BooleanSupplier value) {
        targetable = value;
    }
}
