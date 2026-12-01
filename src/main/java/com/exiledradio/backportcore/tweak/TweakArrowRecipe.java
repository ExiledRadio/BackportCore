package com.exiledradio.backportcore.tweak;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;

import javax.annotation.Nullable;

/**
 * One recipe of Village &amp; Pillage Backport's fletching table, Arrows tab: a tip, a shaft and an optional feather,
 * each with a count, making {@link #output}.
 *
 * <p>Flint, a stick and a feather make arrows; glowstone dust and arrows (the shaft) make spectral arrows.
 */
public final class TweakArrowRecipe {

    public final Ingredient tip;
    public final int tipCount;
    public final Ingredient shaft;
    public final int shaftCount;
    /** Null when the recipe leaves the feather slot empty. */
    @Nullable
    public final Ingredient feather;
    public final int featherCount;
    public final ItemStack output;

    public TweakArrowRecipe(Ingredient tip, int tipCount, Ingredient shaft, int shaftCount,
                            @Nullable Ingredient feather, int featherCount, ItemStack output) {
        this.tip = tip;
        this.tipCount = Math.max(1, tipCount);
        this.shaft = shaft;
        this.shaftCount = Math.max(1, shaftCount);
        this.feather = feather;
        this.featherCount = feather == null ? 0 : Math.max(1, featherCount);
        this.output = output;
    }

    /** @return true if these three stacks are enough for one craft */
    public boolean matches(ItemStack tip, ItemStack shaft, ItemStack feather) {
        if (tip.isEmpty() || !this.tip.apply(tip) || tip.getCount() < this.tipCount) {
            return false;
        }
        if (shaft.isEmpty() || !this.shaft.apply(shaft) || shaft.getCount() < this.shaftCount) {
            return false;
        }
        if (this.feather == null) {
            return feather.isEmpty();
        }
        return !feather.isEmpty() && this.feather.apply(feather) && feather.getCount() >= this.featherCount;
    }
}
