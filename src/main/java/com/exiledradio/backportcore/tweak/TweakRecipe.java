package com.exiledradio.backportcore.tweak;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;

import javax.annotation.Nullable;

/**
 * One entry of a recipe-like system: an input, what it makes, and a number where the system has one.
 *
 * <ul>
 *   <li>Stonecutter, fletching table, smoker, blast furnace, campfire: input to output.</li>
 *   <li>Composter: input and {@link #value}, the chance one item raises the level (0 to 1); no output.</li>
 *   <li>Smithing: input is the base item, {@link #addition} the second slot (null for any netherite ingot).</li>
 * </ul>
 */
public final class TweakRecipe {

    public final Ingredient input;
    public final ItemStack output;
    @Nullable
    public final Ingredient addition;
    public final float value;

    public TweakRecipe(Ingredient input, ItemStack output, @Nullable Ingredient addition, float value) {
        this.input = input;
        this.output = output;
        this.addition = addition;
        this.value = value;
    }

    /** A system's own recipe, as removes see it. */
    public static TweakRecipe of(ItemStack input, ItemStack output) {
        return new TweakRecipe(Ingredient.fromStacks(input), output, null, 0.0F);
    }

    /** A system's own composter entry, as removes see it. */
    public static TweakRecipe ofValue(ItemStack input, float value) {
        return new TweakRecipe(Ingredient.fromStacks(input), ItemStack.EMPTY, null, value);
    }

    /** @return true if this stack goes in as the input */
    public boolean takes(ItemStack stack) {
        return !stack.isEmpty() && this.input.apply(stack);
    }
}
