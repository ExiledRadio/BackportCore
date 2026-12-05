package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TweakLoomPattern;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import stanhebben.zenscript.annotations.Optional;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.function.Predicate;

/**
 * {@code mods.backport.Loom}: the banner patterns Village &amp; Pillage Backport's loom offers. A pattern is its
 * 1.12.2 name ({@code creeper}, {@code stripe_top}) or its short name ({@code cre}, {@code ts}), any mod's included.
 * Changes apply as the script runs.
 */
@ZenRegister
@ZenClass("mods.backport.Loom")
public final class CtLoom {

    private static final String SYSTEM = RecipeTweaks.LOOM;

    private CtLoom() {
    }

    /** Offers a pattern: in the free list, or, with {@code item}, for that item in the pattern slot. */
    @ZenMethod
    public static void add(String pattern, @Optional IIngredient item) {
        if (pattern == null || pattern.isEmpty()) {
            Ct.error(SYSTEM, "add needs a pattern name.");
            return;
        }
        final TweakLoomPattern entry = new TweakLoomPattern(pattern, item == null ? null : Ct.ingredient(item));
        Ct.now(SYSTEM, "add " + pattern + (item == null ? "" : " for " + item.toCommandString()),
                () -> RecipeTweaks.LOOM_PATTERNS.add(entry));
    }

    /** Takes a pattern off the loom, free or not. */
    @ZenMethod
    public static void remove(String pattern) {
        if (pattern == null || pattern.isEmpty()) {
            Ct.error(SYSTEM, "remove needs a pattern name.");
            return;
        }
        final String name = pattern;
        final Predicate<TweakLoomPattern> filter = entry -> entry.named(name);
        Ct.now(SYSTEM, "remove " + pattern, () -> RecipeTweaks.LOOM_PATTERNS.remove(filter));
    }

    /** Takes every pattern off; patterns added after this stay. */
    @ZenMethod
    public static void removeAll() {
        Ct.now(SYSTEM, "remove all", RecipeTweaks.LOOM_PATTERNS::removeAll);
    }
}
