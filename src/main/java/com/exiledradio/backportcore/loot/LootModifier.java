package com.exiledradio.backportcore.loot;

import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * What a loot modifier does once its conditions pass: today's Forge {@code IGlobalLootModifier#doApply}. It gets the
 * stacks generated so far (the table's, or the block's or mob's drops, after every earlier modifier) and returns the
 * stacks to give instead. It may change the list it is given and return it. Empty stacks in the result are dropped.
 *
 * <p>Built-in ones: {@link LootModifiers#addItem}, {@link LootModifiers#removeItems},
 * {@link LootModifiers#replaceItems}, {@link LootModifiers#addTable}, {@link LootModifiers#multiplyCount}.
 *
 * @since 1.6.0
 */
@FunctionalInterface
public interface LootModifier {

    List<ItemStack> apply(List<ItemStack> generated, LootModifierContext context);
}
