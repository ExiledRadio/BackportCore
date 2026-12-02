package com.exiledradio.backportcore.tag;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * A fluid tag over Forge's fluids. An entry's path is the Forge fluid name: {@code minecraft:water},
 * {@code minecraft:lava}, {@code anymod:oil} for the fluid named {@code oil}. Flowing and still are one fluid in
 * Forge, so today's {@code flowing_water} is {@code minecraft:water}.
 *
 * @since 1.6.0
 */
public final class FluidTag extends Tag<Fluid> {

    FluidTag(ResourceLocation id) {
        super(TagRegistry.FLUID, id);
    }

    public boolean contains(FluidStack stack) {
        return stack != null && contains(stack.getFluid());
    }

    /** @return true if the block is the tag's fluid (water and flowing water both are water) */
    public boolean contains(IBlockState state) {
        return state != null && contains(FluidRegistry.lookupFluidForBlock(state.getBlock()));
    }

    @Override
    protected boolean add(TagEntry entry, Contents<Fluid> out) {
        String path = entry.id.substring(entry.id.indexOf(':') + 1);
        Fluid fluid = FluidRegistry.getFluid(path);
        if (fluid == null) {
            fluid = FluidRegistry.getFluid(entry.id);
        }
        if (fluid == null) {
            return false;
        }
        out.addWhole(fluid);
        return true;
    }
}
