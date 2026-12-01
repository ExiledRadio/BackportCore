package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TweakArrowRecipe;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import stanhebben.zenscript.annotations.Optional;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.function.Predicate;

/**
 * {@code mods.backport.FletchingArrows}: Village &amp; Pillage Backport's fletching table, Arrows tab. A recipe is a
 * tip, a shaft and an optional feather; an ingredient's amount ({@code <minecraft:arrow> * 4}) is how many it takes.
 * Tipped arrows are one rule for every potion: {@code remove(<minecraft:tipped_arrow>)} turns it off.
 */
@ZenRegister
@ZenClass("mods.backport.FletchingArrows")
public final class CtFletchingArrows {

    private static final String SYSTEM = RecipeTweaks.FLETCHING_ARROWS;

    private CtFletchingArrows() {
    }

    @ZenMethod
    public static void add(IItemStack output, IIngredient tip, IIngredient shaft, @Optional IIngredient feather) {
        if (output == null || tip == null || shaft == null) {
            Ct.error(SYSTEM, "add needs an output, a tip and a shaft.");
            return;
        }
        final TweakArrowRecipe recipe = new TweakArrowRecipe(
                Ct.ingredient(tip), tip.getAmount(),
                Ct.ingredient(shaft), shaft.getAmount(),
                feather == null ? null : Ct.ingredient(feather), feather == null ? 0 : feather.getAmount(),
                Ct.stack(output));
        Ct.late(SYSTEM, "add " + output.toCommandString() + " from " + tip.toCommandString() + ", "
                        + shaft.toCommandString() + (feather == null ? "" : ", " + feather.toCommandString()),
                () -> RecipeTweaks.FLETCHING_ARROW_RECIPES.add(recipe));
    }

    /** Removes every recipe making {@code output}, or only those with this tip. */
    @ZenMethod
    public static void remove(final IIngredient output, @Optional final IIngredient tip) {
        if (output == null) {
            Ct.error(SYSTEM, "remove needs an output.");
            return;
        }
        final Predicate<TweakArrowRecipe> filter =
                recipe -> Ct.matches(output, recipe.output) && Ct.matchesAny(tip, recipe.tip);
        Ct.late(SYSTEM, "remove " + output.toCommandString() + (tip == null ? "" : " tipped with " + tip.toCommandString()),
                () -> RecipeTweaks.FLETCHING_ARROW_RECIPES.remove(filter));
    }

    /** Removes every recipe, the tipped arrow rule too; recipes added after this stay. */
    @ZenMethod
    public static void removeAll() {
        Ct.late(SYSTEM, "remove all", RecipeTweaks.FLETCHING_ARROW_RECIPES::removeAll);
    }
}
