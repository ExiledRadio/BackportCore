package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.tweak.RecipeTweaks;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import stanhebben.zenscript.annotations.Optional;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

/**
 * {@code mods.backport.Fletching}: Village &amp; Pillage Backport's fletching table, Saw tab: as the stonecutter, for wood.
 */
@ZenRegister
@ZenClass("mods.backport.Fletching")
public final class CtFletching {

    private CtFletching() {
    }

    /** Adds a recipe: {@code input} makes {@code output}. */
    @ZenMethod
    public static void add(IItemStack output, IIngredient input) {
        Ct.add(RecipeTweaks.FLETCHING, RecipeTweaks.FLETCHING_RECIPES, output, input);
    }

    /** Removes every recipe making {@code output}, or only those from {@code input}. */
    @ZenMethod
    public static void remove(IIngredient output, @Optional IIngredient input) {
        Ct.remove(RecipeTweaks.FLETCHING, RecipeTweaks.FLETCHING_RECIPES, output, input);
    }

    /** Removes every recipe; recipes added after this stay. */
    @ZenMethod
    public static void removeAll() {
        Ct.removeAll(RecipeTweaks.FLETCHING, RecipeTweaks.FLETCHING_RECIPES);
    }
}
