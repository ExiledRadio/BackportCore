package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;

/**
 * Today's {@code compound_tag}, {@code nbt_tag} and {@code nbt_path} argument types.
 *
 * @since 1.9.0
 */
public final class NbtArgs {

    private NbtArgs() {
    }

    public static ArgumentType<NBTTagCompound> compound() {
        return Snbt::readCompound;
    }

    public static ArgumentType<NBTBase> tag() {
        return Snbt::readValue;
    }

    public static ArgumentType<NbtPath> path() {
        return NbtPath::read;
    }
}
