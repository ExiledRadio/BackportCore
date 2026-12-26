package com.example.backportexample;

import com.exiledradio.backportcore.trade.TradeRegistry;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.village.MerchantRecipe;

/** Trades for Village & Pillage Backport's villagers and wandering trader. Without that mod they are simply not used. */
public final class ExampleTrades {

    private ExampleTrades() {
    }

    public static void register() {
        // A level 1 farmer may offer 4 marble for an emerald. A level draws two trades from its pool, so not every farmer has it.
        // The career names are listed by  /backporttweaks villagertrades
        TradeRegistry.addVillagerTrade("minecraft:farmer/farmer", 1, (villager, random) ->
                new MerchantRecipe(new ItemStack(Items.EMERALD), ItemStack.EMPTY, new ItemStack(ExampleBlocks.marble, 4), 0, 12));

        TradeRegistry.addTraderTrade(TradeRegistry.TraderPool.SPECIAL, random ->
                new MerchantRecipe(new ItemStack(Items.EMERALD, 12), ItemStack.EMPTY, new ItemStack(ExampleBlocks.springBoots), 0, 1));
    }
}
