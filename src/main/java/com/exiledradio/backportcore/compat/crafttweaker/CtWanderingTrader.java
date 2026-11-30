package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.trade.TradeRegistry;
import com.exiledradio.backportcore.trade.TradeRegistry.TraderPool;
import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TradeTweaks;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import net.minecraft.item.ItemStack;
import net.minecraft.village.MerchantRecipe;
import stanhebben.zenscript.annotations.Optional;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Random;
import java.util.function.Predicate;

/**
 * {@code mods.backport.WanderingTrader}: the wandering trader's three pools (Village &amp; Pillage Backport):
 * {@code "buying"} (two picked, 1.21 and later), {@code "special"} (one picked, two from 1.21) and
 * {@code "ordinary"} (five picked).
 */
@ZenRegister
@ZenClass("mods.backport.WanderingTrader")
public final class CtWanderingTrader {

    private static final String SYSTEM = RecipeTweaks.WANDERING_TRADER;

    private CtWanderingTrader() {
    }

    /** Adds a trade to a pool: {@code input} (and {@code input2}) for {@code output}. */
    @ZenMethod
    public static void add(String pool, IItemStack output, IItemStack input, @Optional IItemStack input2,
                           @Optional(valueLong = 12) int maxUses) {
        final TraderPool which = pool(pool);
        if (which == null || output == null || input == null || maxUses < 1) {
            Ct.error(SYSTEM, "add needs a pool (\"buying\", \"special\" or \"ordinary\"), an output and an input.");
            return;
        }
        final ItemStack sell = Ct.stack(output);
        final ItemStack buy = Ct.stack(input);
        final ItemStack buy2 = Ct.stack(input2);
        final int uses = maxUses;
        final TradeRegistry.TraderTrade trade = new TradeRegistry.TraderTrade() {
            @Override
            public MerchantRecipe offer(Random random) {
                return new MerchantRecipe(buy.copy(), buy2.copy(), sell.copy(), 0, uses);
            }
        };
        Ct.late(SYSTEM, "add " + output.toCommandString() + " for " + input.toCommandString()
                        + (input2 == null ? "" : " + " + input2.toCommandString()) + " to " + pool,
                () -> TradeTweaks.addTraderTrade(which, trade));
    }

    /** Removes the trades for {@code output}, from every pool (and only those taking {@code input}, when given). */
    @ZenMethod
    public static void remove(IIngredient output, @Optional IIngredient input) {
        if (output == null) {
            Ct.error(SYSTEM, "remove needs an output.");
            return;
        }
        final Predicate<MerchantRecipe> filter = CtVillagerTrades.trades(output, input);
        Ct.late(SYSTEM, "remove " + output.toCommandString() + (input == null ? "" : " for " + input.toCommandString()),
                () -> TradeTweaks.removeTraderTrades(null, filter));
    }

    /** Empties one pool, or every pool. */
    @ZenMethod
    public static void removeAll(@Optional String pool) {
        final boolean every = pool == null || pool.isEmpty();
        final TraderPool which = every ? null : pool(pool);
        if (!every && which == null) {
            Ct.error(SYSTEM, "removeAll takes \"buying\", \"special\", \"ordinary\" or nothing (every pool).");
            return;
        }
        Ct.late(SYSTEM, "remove all" + (every ? "" : " from " + pool),
                () -> TradeTweaks.removeAllTraderTrades(which));
    }

    @Nullable
    private static TraderPool pool(@Nullable String name) {
        if (name == null) {
            return null;
        }
        for (TraderPool pool : TraderPool.values()) {
            if (pool.name().equals(name.toUpperCase(Locale.ROOT))) {
                return pool;
            }
        }
        return null;
    }
}
