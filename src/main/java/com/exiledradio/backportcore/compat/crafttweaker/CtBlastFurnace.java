package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.tweak.RecipeTweaks;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import stanhebben.zenscript.annotations.Optional;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

/**
 * {@code mods.backport.BlastFurnace}: The blast furnace. An added recipe need not be a furnace recipe; a removed one still smelts in a furnace.
 */
@ZenRegister
@ZenClass("mods.backport.BlastFurnace")
public final class CtBlastFurnace {

    private CtBlastFurnace() {
    }

    /** Adds a recipe: {@code input} makes {@code output}. */
    @ZenMethod
    public static void add(IItemStack output, IIngredient input) {
        Ct.add(RecipeTweaks.BLAST_FURNACE, RecipeTweaks.BLAST_FURNACE_RECIPES, output, input);
    }

    /** Removes every recipe making {@code output}, or only those from {@code input}. */
    @ZenMethod
    public static void remove(IIngredient output, @Optional IIngredient input) {
        Ct.remove(RecipeTweaks.BLAST_FURNACE, RecipeTweaks.BLAST_FURNACE_RECIPES, output, input);
    }

    /** Removes every recipe; recipes added after this stay. */
    @ZenMethod
    public static void removeAll() {
        Ct.removeAll(RecipeTweaks.BLAST_FURNACE, RecipeTweaks.BLAST_FURNACE_RECIPES);
    }
}
