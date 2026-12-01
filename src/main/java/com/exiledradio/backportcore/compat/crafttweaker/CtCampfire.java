package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.tweak.RecipeTweaks;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import stanhebben.zenscript.annotations.Optional;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

/**
 * {@code mods.backport.Campfire}: Every campfire, soul campfire too (Village &amp; Pillage, Buzzy Bees and Nether Update Backport).
 */
@ZenRegister
@ZenClass("mods.backport.Campfire")
public final class CtCampfire {

    private CtCampfire() {
    }

    /** Adds a recipe: {@code input} makes {@code output}. */
    @ZenMethod
    public static void add(IItemStack output, IIngredient input) {
        Ct.add(RecipeTweaks.CAMPFIRE, RecipeTweaks.CAMPFIRE_RECIPES, output, input);
    }

    /** Removes every recipe making {@code output}, or only those from {@code input}. */
    @ZenMethod
    public static void remove(IIngredient output, @Optional IIngredient input) {
        Ct.remove(RecipeTweaks.CAMPFIRE, RecipeTweaks.CAMPFIRE_RECIPES, output, input);
    }

    /** Removes every recipe; recipes added after this stay. */
    @ZenMethod
    public static void removeAll() {
        Ct.removeAll(RecipeTweaks.CAMPFIRE, RecipeTweaks.CAMPFIRE_RECIPES);
    }
}
