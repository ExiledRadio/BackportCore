package com.exiledradio.backportcore.waterlog.builtin;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.fluids.BlockFluidBase;
import net.minecraftforge.fluids.BlockFluidFinite;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;

/**
 * A liquid kept in a block, as a block state: vanilla's water and lava as their still block with the level, another
 * mod's fluid (Forge's {@link BlockFluidBase}) as its own state.
 */
public final class LiquidStates {

    /** A water source, what a waterlogged block holds in current Java. */
    public static final IBlockState WATER = Blocks.WATER.getDefaultState();

    private LiquidStates() {
    }

    /** @return the liquid this block state is, in the form it is kept in; null for a block that is no liquid */
    @Nullable
    public static IBlockState of(IBlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.WATER || block == Blocks.LAVA) {
            return state;
        }
        if (block == Blocks.FLOWING_WATER) {
            return WATER.withProperty(BlockLiquid.LEVEL, state.getValue(BlockLiquid.LEVEL));
        }
        if (block == Blocks.FLOWING_LAVA) {
            return Blocks.LAVA.getDefaultState().withProperty(BlockLiquid.LEVEL, state.getValue(BlockLiquid.LEVEL));
        }
        return block instanceof BlockFluidBase ? state : null;
    }

    /** @return the liquid a saved block id and metadata name, or null for a block that is none (or is gone with its mod) */
    @Nullable
    @SuppressWarnings("deprecation")
    static IBlockState read(String id, int meta) {
        Block block = Block.getBlockFromName(id);
        return block == null ? null : of(block.getStateFromMeta(meta & 15));
    }

    /** @return whether the liquid is as hot as lava, so that it dries nothing and puts no fire out */
    static boolean isHot(IBlockState liquid) {
        Fluid fluid = fluid(liquid);
        return liquid.getMaterial() == Material.LAVA || fluid != null && fluid.getTemperature() >= FluidRegistry.LAVA.getTemperature();
    }

    /** @return the full block of this fluid, in the form it is kept in; null when the fluid has no block that can be kept */
    @Nullable
    public static IBlockState source(@Nullable Fluid fluid) {
        Block block = fluid == null ? null : fluid.getBlock();
        if (block == null) {
            return null;
        }
        IBlockState state = block.getDefaultState();
        if (block instanceof BlockFluidBase) {
            return state.withProperty(BlockFluidBase.LEVEL, ((BlockFluidBase) block).getMaxRenderHeightMeta());
        }
        return of(state);
    }

    public static boolean isWater(@Nullable IBlockState liquid) {
        return liquid != null && liquid.getBlock() == Blocks.WATER;
    }

    public static boolean isLava(@Nullable IBlockState liquid) {
        return liquid != null && liquid.getBlock() == Blocks.LAVA;
    }

    /** @return whether a bucket could be filled here: a source, or a finite fluid's full block */
    public static boolean isSource(IBlockState liquid) {
        Block block = liquid.getBlock();
        if (block instanceof BlockFluidBase) {
            return liquid.getValue(BlockFluidBase.LEVEL) == ((BlockFluidBase) block).getMaxRenderHeightMeta();
        }
        return liquid.getValue(BlockLiquid.LEVEL) == 0;
    }

    /** @return whether the liquid only moves between blocks and never comes out of one for free (Forge's finite fluids) */
    static boolean isFinite(IBlockState liquid) {
        return liquid.getBlock() instanceof BlockFluidFinite;
    }

    /** @return whether a liquid's block means this kept liquid when it looks for its own kind */
    static boolean isSameLiquid(Block asking, IBlockState kept) {
        if (asking instanceof BlockLiquid) {
            Material material = kept.getMaterial();
            return kept.getBlock() instanceof BlockLiquid && material == asking.getDefaultState().getMaterial();
        }
        return kept.getBlock() == asking;
    }

    /** @return the block state that stands here once the block around the liquid is gone; block flag 1 lets it flow at once */
    static IBlockState leftBehind(IBlockState liquid, int flags) {
        Block block = liquid.getBlock();
        if ((flags & 1) == 0 || !(block instanceof BlockLiquid)) {
            return liquid;
        }
        return BlockLiquid.getFlowingBlock(liquid.getMaterial()).getDefaultState()
                .withProperty(BlockLiquid.LEVEL, liquid.getValue(BlockLiquid.LEVEL));
    }

    /** @return the liquid's fluid as Forge names it, or null */
    @Nullable
    public static Fluid fluid(IBlockState liquid) {
        Block block = liquid.getBlock();
        if (block instanceof BlockFluidBase) {
            return ((BlockFluidBase) block).getFluid();
        }
        return liquid.getMaterial() == Material.LAVA ? FluidRegistry.LAVA : FluidRegistry.WATER;
    }

    /** @return whether the liquid boils away in this world, as water does in the Nether */
    static boolean vaporizes(World world, IBlockState liquid) {
        if (!world.provider.doesWaterVaporize()) {
            return false;
        }
        Fluid fluid = fluid(liquid);
        return fluid != null && fluid.doesVaporize(new FluidStack(fluid, Fluid.BUCKET_VOLUME));
    }
}
