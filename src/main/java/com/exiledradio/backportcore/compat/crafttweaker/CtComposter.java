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
 * {@code mods.backport.Composter}: what Village &amp; Pillage Backport's composter takes, and the chance (0 to 1) one
 * item raises its level. An added item overrides its old chance.
 */
@ZenRegister
@ZenClass("mods.backport.Composter")
public final class CtComposter {

    private static final String SYSTEM = RecipeTweaks.COMPOSTER;

    private CtComposter() {
    }

    /** Makes {@code input} compostable at {@code chance}, 0 to 1 (1.14: 0.3 for seeds, 0.65 for most crops). */
    @ZenMethod
    public static void add(IIngredient input, float chance) {
        if (input == null || chance <= 0.0F || chance > 1.0F) {
            Ct.error(SYSTEM, "add needs an item and a chance above 0, up to 1.");
            return;
        }
        final TweakRecipe entry = new TweakRecipe(Ct.ingredient(input), ItemStack.EMPTY, null, chance);
        Ct.late(SYSTEM, "add " + input.toCommandString() + " at " + chance, () -> RecipeTweaks.COMPOSTABLES.add(entry));
    }

    /** Makes {@code input} not compostable. */
    @ZenMethod
    public static void remove(final IIngredient input) {
        if (input == null) {
            Ct.error(SYSTEM, "remove needs an item.");
            return;
        }
        final Predicate<TweakRecipe> filter = entry -> Ct.matchesAny(input, entry.input);
        Ct.late(SYSTEM, "remove " + input.toCommandString(), () -> RecipeTweaks.COMPOSTABLES.remove(filter));
    }

    /** Makes nothing compostable; items added after this stay. */
    @ZenMethod
    public static void removeAll() {
        Ct.removeAll(SYSTEM, RecipeTweaks.COMPOSTABLES);
    }
}
