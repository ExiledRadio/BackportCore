package com.exiledradio.backportcore.supply;

import java.util.Random;

import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockPressurePlate;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemDoor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Core's supplied blocks that open, are pressed or give a signal: doors, trapdoors, fence gates, buttons, pressure plates,
 * the target and deepslate redstone ore.
 */
public final class SuppliedRedstone {

    private SuppliedRedstone() {
    }

    public static class FenceGate extends BlockFenceGate {
        final SuppliedTable.Row row;

        FenceGate(SuppliedTable.Row row) {
            super(BlockPlanks.EnumType.OAK);
            this.row = row;
            setSoundType(SuppliedShapes.sound(row));
        }

        @Override
        @SuppressWarnings("deprecation")
        public MapColor getMapColor(IBlockState state, IBlockAccess world, BlockPos pos) {
            return SuppliedShapes.color(this.row.mapColor);
        }
    }

    /** A door's item, named as its block is ({@code tile.backportcore.<name>}, as every supplied block's). */
    static final class DoorItem extends ItemDoor {
        private final Block door;

        DoorItem(Block door) {
            super(door);
            this.door = door;
        }

        @Override
        public String getTranslationKey() {
            return this.door.getTranslationKey();
        }

        @Override
        public String getTranslationKey(ItemStack stack) {
            return this.door.getTranslationKey();
        }
    }

    /** A door. Its item is an ItemDoor ({@link SuppliedBlocks#itemOf}); the top half drops nothing. */
    public static class Door extends BlockDoor {
        final SuppliedTable.Row row;

        Door(SuppliedTable.Row row) {
            super(SuppliedShapes.material(row.material));
            this.row = row;
            setSoundType(SuppliedShapes.sound(row));
        }

        /** 1.12.2's doors take their item's name; these have their own, as every supplied block. */
        @Override
        public String getLocalizedName() {
            return I18n.translateToLocal(getTranslationKey() + ".name");
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) {
            return state.getValue(HALF) == EnumDoorHalf.UPPER ? Items.AIR : SuppliedBlocks.itemOf(this);
        }

        @Override
        public ItemStack getItem(World world, BlockPos pos, IBlockState state) {
            return new ItemStack(SuppliedBlocks.itemOf(this));
        }

        @Override
        @SuppressWarnings("deprecation")
        public MapColor getMapColor(IBlockState state, IBlockAccess world, BlockPos pos) {
            return SuppliedShapes.color(this.row.mapColor);
        }
    }

    public static class Trapdoor extends BlockTrapDoor implements Waterloggable {
        final SuppliedTable.Row row;

        Trapdoor(SuppliedTable.Row row) {
            super(SuppliedShapes.material(row.material));
            this.row = row;
            setSoundType(SuppliedShapes.sound(row));
        }

        @Override
        @SuppressWarnings("deprecation")
        public MapColor getMapColor(IBlockState state, IBlockAccess world, BlockPos pos) {
            return SuppliedShapes.color(this.row.mapColor);
        }
    }

    /** A button. Today's {@code face=floor|ceiling} is 1.12.2's {@code facing=up|down} ({@link SuppliedBlocks#props}). */
    public static class Button extends BlockButton {
        final SuppliedTable.Row row;

        Button(SuppliedTable.Row row) {
            super(row.material.equals("WOOD"));
            this.row = row;
            setSoundType(SuppliedShapes.sound(row));
        }

        private boolean wooden() {
            return "WOOD".equals(this.row.material);
        }

        @Override
        protected void playClickSound(EntityPlayer player, World world, BlockPos pos) {
            world.playSound(player, pos, wooden() ? SoundEvents.BLOCK_WOOD_BUTTON_CLICK_ON
                    : SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.3F, 0.6F);
        }

        @Override
        protected void playReleaseSound(World world, BlockPos pos) {
            world.playSound(null, pos, wooden() ? SoundEvents.BLOCK_WOOD_BUTTON_CLICK_OFF
                    : SoundEvents.BLOCK_STONE_BUTTON_CLICK_OFF, SoundCategory.BLOCKS, 0.3F, 0.5F);
        }
    }

    public static class PressurePlate extends BlockPressurePlate {
        final SuppliedTable.Row row;

        PressurePlate(SuppliedTable.Row row) {
            super(SuppliedShapes.material(row.material), "WOOD".equals(row.material) ? Sensitivity.EVERYTHING : Sensitivity.MOBS);
            this.row = row;
            setSoundType(SuppliedShapes.sound(row));
        }

        @Override
        @SuppressWarnings("deprecation")
        public MapColor getMapColor(IBlockState state, IBlockAccess world, BlockPos pos) {
            return SuppliedShapes.color(this.row.mapColor);
        }
    }

    /** The target gives the signal it was placed with until its tick, as after a hit. It does not answer to arrows. */
    public static class Target extends SuppliedShapes.Cube {
        public static final PropertyInteger POWER = PropertyInteger.create("power", 0, 15);

        Target(SuppliedTable.Row row) {
            super(row);
            setDefaultState(this.blockState.getBaseState().withProperty(POWER, 0));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, POWER);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(POWER, meta & 15);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(POWER);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState state) {
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
            return state.getValue(POWER);
        }

        @Override
        public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
            if (state.getValue(POWER) != 0) {
                world.scheduleUpdate(pos, this, 20);
            }
        }

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
            if (state.getValue(POWER) != 0) {
                world.setBlockState(pos, state.withProperty(POWER, 0), 3);
            }
        }
    }

    /** Deepslate redstone ore: light only while lit; a random tick puts it out, as today. */
    public static class RedstoneOre extends SuppliedShapes.Cube {
        public static final PropertyBool LIT = PropertyBool.create("lit");

        RedstoneOre(SuppliedTable.Row row) {
            super(row);
            setTickRandomly(true);
            setDefaultState(this.blockState.getBaseState().withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, LIT);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(LIT, (meta & 1) != 0);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(LIT) ? 1 : 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getLightValue(IBlockState state) {
            return state.getValue(LIT) ? super.getLightValue(state) : 0;
        }

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
            if (state.getValue(LIT)) {
                world.setBlockState(pos, state.withProperty(LIT, false), 3);
            }
        }
    }
}
