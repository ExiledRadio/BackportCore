package com.exiledradio.backportcore.selftest;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

/** Self-test only: another mod's fluid, as Forge makes them, that gives redstone power and counts who touches it. */
public final class TestFluid extends BlockFluidClassic {

    public static final int POWER = 7;

    public static TestFluid block;
    /** How many times an entity touched the fluid. */
    public static int touched;

    private TestFluid(Fluid fluid) {
        super(fluid, Material.WATER);
        setRegistryName(SelfTestMod.MOD_ID, "test_fluid");
    }

    static TestFluid create() {
        // Drawn as vanilla's lava, so a picture of a client shows it.
        Fluid fluid = new Fluid("bcst_fluid", new ResourceLocation("blocks/lava_still"), new ResourceLocation("blocks/lava_flow"));
        FluidRegistry.registerFluid(fluid);
        FluidRegistry.addBucketForFluid(fluid);
        block = new TestFluid(fluid);
        return block;
    }

    @Override
    public boolean canProvidePower(IBlockState state) {
        return true;
    }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return POWER;
    }

    @Override
    public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
        touched++;
    }
}
