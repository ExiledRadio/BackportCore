package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TweakRecipe;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import stanhebben.zenscript.annotations.Optional;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

/**
 * {@code mods.backport.Smithing}: the smithing table's upgrades (Village &amp; Pillage, Nether Update and Trails &amp;
 * Tales Backport's tables). The result keeps the base item's NBT (enchantments, name), as a netherite upgrade does.
 * With 1.20's table, an upgrade also takes the netherite upgrade template.
 */
@ZenRegister
@ZenClass("mods.backport.Smithing")
public final class CtSmithing {

    private static final String SYSTEM = RecipeTweaks.SMITHING;

    private CtSmithing() {
    }

    /** {@code base} plus {@code addition} makes {@code output}; with no addition, any netherite ingot. */
    @ZenMethod
    public static void add(IItemStack output, IIngredient base, @Optional IIngredient addition) {
        if (output == null || base == null) {
            Ct.error(SYSTEM, "add needs an output and a base item.");
            return;
        }
        final TweakRecipe recipe = new TweakRecipe(Ct.ingredient(base), Ct.stack(output),
                addition == null ? null : Ct.ingredient(addition), 0.0F);
        Ct.late(SYSTEM, "add " + output.toCommandString() + " from " + base.toCommandString() + " + "
                        + (addition == null ? "a netherite ingot" : addition.toCommandString()),
                () -> RecipeTweaks.SMITHING_UPGRADES.add(recipe));
    }

    /** Removes every upgrade making {@code output}, or only those from {@code base}. */
    @ZenMethod
    public static void remove(IIngredient output, @Optional IIngredient base) {
        Ct.remove(SYSTEM, RecipeTweaks.SMITHING_UPGRADES, output, base);
    }

    /** Removes every upgrade; upgrades added after this stay. */
    @ZenMethod
    public static void removeAll() {
        Ct.removeAll(SYSTEM, RecipeTweaks.SMITHING_UPGRADES);
    }
}
