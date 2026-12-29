package com.exiledradio.backportcore.block;

import com.exiledradio.backportcore.block.client.TestBlocksClient;

import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * 1.21.5's test block ({@code TestBlock}), as {@code backportcore:test_block}: an operator block with a {@code mode}
 * (start, log, fail, accept) that a block-based test reads. A start block gives a redstone signal of 15 once its test
 * starts; a log, fail or accept block is triggered when it becomes powered (log writes its message to the server
 * log). Unbreakable, drops nothing, and opens its screen only for an operator in creative mode. Structure files'
 * {@code minecraft:test_block} is this block ({@code CoreBlocks}). Since Core 1.8.0.
 */
public class BlockTestBlock extends Block {

    public static final PropertyEnum<TestBlockMode> MODE = PropertyEnum.create("mode", TestBlockMode.class);

    public BlockTestBlock() {
        super(Material.IRON, MapColor.SILVER);
        setBlockUnbreakable();
        setResistance(3600000.0F);
        setDefaultState(this.blockState.getBaseState().withProperty(MODE, TestBlockMode.START));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, MODE);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(MODE, TestBlockMode.byId(meta));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(MODE).ordinal();
    }

    /** 1.21.5's {@code getStateForPlacement}: the item's mode (its damage here, its block state component there). */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta,
                                            EntityLivingBase placer, EnumHand hand) {
        return getStateFromMeta(meta);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new TileEntityTestBlock(state.getValue(MODE));
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing,
                                    float hitX, float hitY, float hitZ) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityTestBlock) || !player.canUseCommandBlock()) {
            return false;
        }
        if (world.isRemote) {
            // Only this branch names the client class, so a dedicated server never loads it.
            TestBlocksClient.openTestBlock(pos);
        }
        return true;
    }

    /** 1.21.5's {@code tick}: a scheduled tick resets the block. */
    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
        TileEntityTestBlock te = serverTile(world, pos);
        if (te != null) {
            te.reset();
        }
    }

    /**
     * 1.21.5's {@code neighborChanged}: a log, fail or accept block that becomes powered is triggered once; it is
     * triggered again only after losing power.
     */
    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos fromPos) {
        TileEntityTestBlock te = serverTile(world, pos);
        if (te == null || te.getMode() == TestBlockMode.START) {
            return;
        }
        boolean signal = world.isBlockPowered(pos);
        boolean powered = te.isPowered();
        if (signal && !powered) {
            te.setPowered(true);
            te.trigger();
        } else if (!signal && powered) {
            te.setPowered(false);
        }
    }

    @Nullable
    private static TileEntityTestBlock serverTile(World world, BlockPos pos) {
        if (world.isRemote) {
            return null;
        }
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityTestBlock ? (TileEntityTestBlock) te : null;
    }

    /** 1.21.5's {@code getSignal}: 15 from a powered start block, else 0. */
    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        if (state.getValue(MODE) != TestBlockMode.START) {
            return 0;
        }
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityTestBlock && ((TileEntityTestBlock) te).isPowered() ? 15 : 0;
    }

    /**
     * Today's {@code Level.getSignal} reads the block's own signal even from a full block; 1.12.2 would read only the
     * power reaching it, so a start block's own signal is read here.
     */
    @Override
    public boolean shouldCheckWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return state.getValue(MODE) != TestBlockMode.START && super.shouldCheckWeakPower(state, world, pos, side);
    }

    /** 1.21.5's {@code getCloneItemStack}: the item of this mode. */
    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return new ItemStack(Item.getItemFromBlock(this), 1, state.getValue(MODE).ordinal());
    }

    @Override
    public int damageDropped(IBlockState state) {
        return state.getValue(MODE).ordinal();
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return Items.AIR;
    }

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    @Override
    public boolean canEntityDestroy(IBlockState state, IBlockAccess world, BlockPos pos, Entity entity) {
        return false;
    }
}
