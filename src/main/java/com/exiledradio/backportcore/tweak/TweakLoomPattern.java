package com.exiledradio.backportcore.tweak;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * One loom pattern: a banner pattern by name, and the item it needs in the loom's pattern slot (none: it is in the
 * loom's free list).
 */
public final class TweakLoomPattern {

    /** The pattern's 1.12.2 enum name or its hash name, lower case: {@code creeper} or {@code cre}. */
    public final String pattern;
    /** Its other name, when known. */
    @Nullable
    private final String alias;
    @Nullable
    public final Ingredient item;

    public TweakLoomPattern(String pattern, @Nullable Ingredient item) {
        this(pattern, null, item);
    }

    public TweakLoomPattern(String pattern, @Nullable String alias, @Nullable Ingredient item) {
        this.pattern = pattern.toLowerCase(Locale.ROOT);
        this.alias = alias == null ? null : alias.toLowerCase(Locale.ROOT);
        this.item = item;
    }

    /** @return true if either of this pattern's names is {@code name}, ignoring case */
    public boolean named(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return this.pattern.equals(n) || n.equals(this.alias);
    }

    public boolean takes(ItemStack stack) {
        return this.item != null && !stack.isEmpty() && this.item.apply(stack);
    }
}
