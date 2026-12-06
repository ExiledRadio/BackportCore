package com.exiledradio.backportcore.tweak;

import net.minecraft.item.ItemStack;

/** One of Caves &amp; Cliffs Backport's raw ore recipes in another mod's machine: the machine's mod and the raw ore. */
public final class TweakRawOreRecipe {

    /** The machine's mod id, such as {@code mekanism}. */
    public final String mod;
    public final ItemStack raw;

    public TweakRawOreRecipe(String mod, ItemStack raw) {
        this.mod = mod;
        this.raw = raw;
    }
}
