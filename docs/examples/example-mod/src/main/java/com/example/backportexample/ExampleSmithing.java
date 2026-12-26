package com.example.backportexample;

import com.exiledradio.backportcore.smithing.SmithingUpgrades;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;

/** A smithing table upgrade: iron boots and a slimeball make spring boots. Enchantments on the iron boots stay. */
public final class ExampleSmithing {

    private ExampleSmithing() {
    }

    public static void register() {
        SmithingUpgrades.add(Items.IRON_BOOTS, Ingredient.fromItem(Items.SLIME_BALL), new ItemStack(ExampleBlocks.springBoots), ExampleMod.MOD_ID);
    }
}
