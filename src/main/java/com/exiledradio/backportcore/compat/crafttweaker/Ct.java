package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TweakList;
import com.exiledradio.backportcore.tweak.TweakRecipe;

import crafttweaker.CraftTweakerAPI;
import crafttweaker.IAction;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.mc1120.CraftTweaker;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;

import javax.annotation.Nullable;
import java.util.function.Predicate;

/**
 * What every {@code mods.backport.*} handler shares.
 *
 * <p>Only CraftTweaker loads this package: it finds the {@code @ZenRegister} classes itself, and nothing else in
 * Core refers to them, so without CraftTweaker none of it is ever loaded. Nothing here is client-only.
 *
 * <p>Each change is one of CraftTweaker's late actions, applied in its post-init with its other late changes and
 * logged in {@code crafttweaker.log}; the lists it fills live in {@code tweak/} and are read by the mod that owns
 * each system.
 */
final class Ct {

    private Ct() {
    }

    /** Queues a change for CraftTweaker's late actions. */
    static void late(final String system, final String description, final Runnable change) {
        CraftTweaker.LATE_ACTIONS.add(new IAction() {
            @Override
            public void apply() {
                if (RecipeTweaks.handlers(system).isEmpty()) {
                    CraftTweakerAPI.logWarning("mods.backport." + system + ": no installed backport has this system, so "
                            + description + " changes nothing.");
                }
                change.run();
            }

            @Override
            public String describe() {
                return "mods.backport." + system + ": " + description;
            }
        });
    }

    /**
     * Applies a change as the script runs, for what must be in place before CraftTweaker's post-init: textures that
     * stitch at the first resource load, or lists another mod reads in its own post-init.
     */
    static void now(final String system, final String description, final Runnable change) {
        CraftTweakerAPI.apply(new IAction() {
            @Override
            public void apply() {
                if (RecipeTweaks.handlers(system).isEmpty()) {
                    CraftTweakerAPI.logWarning("mods.backport." + system + ": no installed backport has this system, so "
                            + description + " changes nothing.");
                }
                change.run();
            }

            @Override
            public String describe() {
                return "mods.backport." + system + ": " + description;
            }
        });
    }

    static void error(String system, String message) {
        CraftTweakerAPI.logError("mods.backport." + system + ": " + message);
    }

    static ItemStack stack(@Nullable IItemStack stack) {
        if (stack == null) {
            return ItemStack.EMPTY;
        }
        ItemStack out = CraftTweakerMC.getItemStack(stack);
        return out == null ? ItemStack.EMPTY : out.copy();
    }

    static Ingredient ingredient(IIngredient ingredient) {
        return CraftTweakerMC.getIngredient(ingredient);
    }

    static String name(@Nullable IIngredient ingredient) {
        return ingredient == null ? "anything" : ingredient.toCommandString();
    }

    /** @return true if the ingredient takes this stack, whatever its count; null takes anything */
    static boolean matches(@Nullable IIngredient ingredient, ItemStack stack) {
        if (ingredient == null) {
            return true;
        }
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        // CraftTweaker's matches wants at least the ingredient's count; a remove means any count.
        ItemStack any = stack.copy();
        any.setCount(64);
        return ingredient.matches(CraftTweakerMC.getIItemStack(any));
    }

    /** @return true if the ingredient takes any stack the other one takes; null takes anything */
    static boolean matchesAny(@Nullable IIngredient ingredient, Ingredient input) {
        if (ingredient == null) {
            return true;
        }
        for (ItemStack stack : input.getMatchingStacks()) {
            if (matches(ingredient, stack)) {
                return true;
            }
        }
        return false;
    }

    /** Removes by output, and by input when one is given. */
    static Predicate<TweakRecipe> recipes(final IIngredient output, @Nullable final IIngredient input) {
        return recipe -> matches(output, recipe.output) && matchesAny(input, recipe.input);
    }

    // ---------------------------------------------------------------------------------------------
    // The input-to-output systems: stonecutter, fletching table, smoker, blast furnace, campfire
    // ---------------------------------------------------------------------------------------------

    static void add(String system, final TweakList<TweakRecipe> list, IItemStack output, IIngredient input) {
        if (output == null || input == null) {
            error(system, "add needs an output and an input.");
            return;
        }
        final TweakRecipe recipe = new TweakRecipe(ingredient(input), stack(output), null, 0.0F);
        late(system, "add " + output.toCommandString() + " from " + input.toCommandString(), () -> list.add(recipe));
    }

    static void remove(String system, final TweakList<TweakRecipe> list, IIngredient output, @Nullable IIngredient input) {
        if (output == null) {
            error(system, "remove needs an output.");
            return;
        }
        final Predicate<TweakRecipe> filter = recipes(output, input);
        late(system, "remove " + output.toCommandString() + (input == null ? "" : " from " + input.toCommandString()),
                () -> list.remove(filter));
    }

    static void removeAll(String system, final TweakList<TweakRecipe> list) {
        late(system, "remove all", list::removeAll);
    }
}
