package com.exiledradio.backportcore.block;

import com.exiledradio.backportcore.block.client.TestBlocksClient;

import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import java.util.Random;

/**
 * 1.21.5's test instance block ({@code TestInstanceBlock}), as {@code backportcore:test_instance_block}: an operator
 * block that names a test and holds its structure, drawn as a box like a structure block's with a beam showing how
 * the last run went. Unbreakable, drops nothing, lets its neighbors' faces show (today's {@code noOcclusion}), and
 * opens its screen only for an operator in creative mode. Since Core 1.8.0.
 */
public class BlockTestInstance extends Block {

    public BlockTestInstance() {
        super(Material.IRON, MapColor.SILVER);
        setBlockUnbreakable();
        setResistance(3600000.0F);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new TileEntityTestInstance();
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing,
                                    float hitX, float hitY, float hitZ) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityTestInstance) || !player.canUseCommandBlock()) {
            return false;
        }
        if (world.isRemote) {
            // Only this branch names the client class, so a dedicated server never loads it.
            TestBlocksClient.openTestInstanceBlock(pos);
        }
        return true;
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
