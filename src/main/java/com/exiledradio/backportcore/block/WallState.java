package com.exiledradio.backportcore.block;

import com.google.common.collect.ImmutableMap;

import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;

/**
 * A 1.12.2 wall's state as handed to its model for drawing only, with the sides that are tall ({@link WallRules}). It
 * answers as the wall's own state in everything else, and gives that one back for any change.
 */
public final class WallState extends BlockStateContainer.StateImplementation {

    /** The wall's own state. */
    public final IBlockState plain;
    private final int tall;

    WallState(IBlockState plain, int tall) {
        super(plain.getBlock(), ImmutableMap.copyOf(plain.getProperties()));
        this.plain = plain;
        this.tall = tall;
    }

    public boolean tall(EnumFacing side) {
        return (this.tall & WallRules.bit(side)) != 0;
    }

    @Override
    public <T extends Comparable<T>, V extends T> IBlockState withProperty(IProperty<T> property, V value) {
        return this.plain.withProperty(property, value);
    }
}
