package com.example.backportexample.blocks;

import com.exiledradio.backportcore.shape.BlockShaped;
import com.exiledradio.backportcore.shape.Shape;
import com.exiledradio.backportcore.shape.Shapes;
import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Two parts of Core:
 * a shape made of several boxes (players stand on each one, and the outline follows them), and
 * waterlogging (the block can stand in water and keep it).
 */
public class BlockPedestal extends BlockShaped implements Waterloggable {

    /** In pixels, from corner to corner: a base, a thin post, a top. */
    private static final Shape SHAPE = Shapes.or(
            Shapes.pixels(1, 0, 1, 15, 3, 15),
            Shapes.pixels(5, 3, 5, 11, 12, 11),
            Shapes.pixels(2, 12, 2, 14, 16, 14));

    public BlockPedestal() {
        super(Material.ROCK);
        setHardness(1.5F);
        setSoundType(SoundType.STONE);
    }

    @Override
    public Shape getShape(IBlockState state, IBlockAccess world, BlockPos pos) {
        return SHAPE;
    }

    // "implements Waterloggable" alone is enough for buckets, rivers and pistons to work. This one is optional:

    @Override
    public void onWaterChanged(World world, BlockPos pos, IBlockState state, boolean hasWater) {
        if (hasWater && !world.isRemote) {
            world.playSound(null, pos, SoundEvents.BLOCK_WATER_AMBIENT, SoundCategory.BLOCKS, 1.0F, 1.5F);
        }
    }
}
