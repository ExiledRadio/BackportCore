package com.exiledradio.backportcore.supply;

import java.util.Random;

import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.BlockSlab;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Core's decorative slabs: a half slab with {@code half} and {@code variant=default} beside a {@code _double_slab}, as the family's.
 */
public final class SuppliedSlabs {

    private SuppliedSlabs() {
    }

    /** The family's one-value slab variant. */
    public enum Variant implements IStringSerializable {
        DEFAULT;

        @Override
        public String getName() {
            return "default";
        }
    }

    public static final PropertyEnum<Variant> VARIANT = PropertyEnum.create("variant", Variant.class);

    /**
     * A slab, as the family has them: {@code <name>_slab} is the half ({@code half} at meta 8), {@code <name>_double_slab}
     * the double, which drops two halves.
     */
    public abstract static class Slab extends BlockSlab implements Waterloggable {
        final SuppliedTable.Row row;
        /** For the double: its half. */
        private final Slab half;

        Slab(SuppliedTable.Row row, Slab half) {
            super(SuppliedShapes.material(row.material), SuppliedShapes.color(row.mapColor));
            this.row = row;
            this.half = half;
            setSoundType(SuppliedShapes.sound(row));
            this.useNeighborBrightness = !isDouble();
            IBlockState state = this.blockState.getBaseState().withProperty(VARIANT, Variant.DEFAULT);
            if (!isDouble()) {
                state = state.withProperty(HALF, EnumBlockHalf.BOTTOM);
            }
            setDefaultState(state);
        }

        @Override
        public boolean canHoldWater(IBlockState state, IBlockAccess world, BlockPos pos) {
            return !isDouble();
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) {
            return Item.getItemFromBlock(this.half == null ? this : this.half);
        }

        @Override
        public ItemStack getItem(World world, BlockPos pos, IBlockState state) {
            return new ItemStack(this.half == null ? this : this.half);
        }

        @Override
        public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
            return getItem(world, pos, state);
        }

        @Override
        public String getTranslationKey(int meta) {
            return super.getTranslationKey();
        }

        @Override
        public IProperty<?> getVariantProperty() {
            return VARIANT;
        }

        @Override
        public Comparable<?> getTypeForItem(ItemStack stack) {
            return Variant.DEFAULT;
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
            return !isDouble() && state.getValue(HALF) == EnumBlockHalf.TOP ? 8 : 0;
        }
    }

    /** The half slab, the one with an item. */
    public static class HalfSlab extends Slab {
        HalfSlab(SuppliedTable.Row row) {
            super(row, null);
        }

        @Override
        public boolean isDouble() {
            return false;
        }
    }

    /** The double slab. */
    public static class DoubleSlab extends Slab {
        DoubleSlab(SuppliedTable.Row row, Slab half) {
            super(row, half);
        }

        @Override
        public boolean isDouble() {
            return true;
        }
    }
}
