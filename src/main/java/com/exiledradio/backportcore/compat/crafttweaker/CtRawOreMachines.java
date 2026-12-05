package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TweakRawOreRecipe;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import stanhebben.zenscript.annotations.Optional;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.function.Predicate;

/**
 * {@code mods.backport.RawOreMachines}: Caves &amp; Cliffs Backport's raw ore recipes in other mods' machines. They
 * are added in post-init, after most machines' own CraftTweaker changes, so they are removed here instead, before
 * they are added. A machine is its mod id ({@code mekanism}, {@code thermalexpansion}); none means every machine.
 */
@ZenRegister
@ZenClass("mods.backport.RawOreMachines")
public final class CtRawOreMachines {

    private static final String SYSTEM = RecipeTweaks.RAW_ORE_MACHINES;

    private CtRawOreMachines() {
    }

    /** Adds no recipe for this raw ore, in that machine's mod or in every one. */
    @ZenMethod
    public static void remove(final IIngredient raw, @Optional final String mod) {
        if (raw == null) {
            Ct.error(SYSTEM, "remove needs a raw ore.");
            return;
        }
        final Predicate<TweakRawOreRecipe> filter = entry -> (mod == null || mod.equals(entry.mod)) && Ct.matches(raw, entry.raw);
        Ct.now(SYSTEM, "remove " + raw.toCommandString() + (mod == null ? "" : " in " + mod),
                () -> RecipeTweaks.RAW_ORE_MACHINE_RECIPES.remove(filter));
    }

    /** Adds no raw ore recipes at all, or none in that machine's mod. */
    @ZenMethod
    public static void removeAll(@Optional final String mod) {
        if (mod == null) {
            Ct.now(SYSTEM, "remove all", RecipeTweaks.RAW_ORE_MACHINE_RECIPES::removeAll);
        } else {
            Ct.now(SYSTEM, "remove all in " + mod, () -> RecipeTweaks.RAW_ORE_MACHINE_RECIPES.remove(entry -> mod.equals(entry.mod)));
        }
    }
}
