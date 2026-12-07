package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TweakRecipe;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import net.minecraft.item.ItemStack;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.function.Predicate;

/**
 * {@code mods.backport.CopperWax}: what waxes Caves &amp; Cliffs Backport's copper by hand or from a dispenser,
 * besides the config's {@code copper.waxItems} and items with the ore name honeycomb. Changes apply as the script
 * runs.
 */
@ZenRegister
@ZenClass("mods.backport.CopperWax")
public final class CtCopperWax {

    private static final String SYSTEM = RecipeTweaks.COPPER_WAX;

    private CtCopperWax() {
    }

    @ZenMethod
    public static void add(IIngredient item) {
        if (item == null) {
            Ct.error(SYSTEM, "add needs an item.");
            return;
        }
        final TweakRecipe entry = new TweakRecipe(Ct.ingredient(item), ItemStack.EMPTY, null, 0.0F);
        Ct.now(SYSTEM, "add " + item.toCommandString(), () -> RecipeTweaks.COPPER_WAX_ITEMS.add(entry));
    }

    /** Stops an item waxing copper, honeycomb included. Crafting recipes that take it are CraftTweaker's own. */
    @ZenMethod
    public static void remove(final IIngredient item) {
        if (item == null) {
            Ct.error(SYSTEM, "remove needs an item.");
            return;
        }
        final Predicate<TweakRecipe> filter = entry -> Ct.matchesAny(item, entry.input);
        Ct.now(SYSTEM, "remove " + item.toCommandString(), () -> RecipeTweaks.COPPER_WAX_ITEMS.remove(filter));
    }

    /** Nothing waxes copper; items added after this stay. */
    @ZenMethod
    public static void removeAll() {
        Ct.now(SYSTEM, "remove all", RecipeTweaks.COPPER_WAX_ITEMS::removeAll);
    }
}
