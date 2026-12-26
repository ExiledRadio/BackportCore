package com.example.backportexample.blocks;

import com.exiledradio.backportcore.copper.Oxidation;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Random;

/** A metal that ages like copper. ExampleCopper says which block follows which. */
public class BlockBronze extends Block {

    public BlockBronze(boolean ages) {
        super(Material.IRON);
        setHardness(3.0F);
        setSoundType(SoundType.METAL);
        setTickRandomly(ages);
    }

    @Override
    public void randomTick(World world, BlockPos pos, IBlockState state, Random random) {
        if (!world.isRemote) {
            Oxidation.randomTick(world, pos, state, random); // today's rule: slower beside copper that is less aged
        }
    }
}
