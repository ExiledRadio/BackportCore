package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.trade.TradeRegistry;
import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TradeTweaks;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.item.ItemStack;
import net.minecraft.village.MerchantRecipe;
import stanhebben.zenscript.annotations.Optional;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import javax.annotation.Nullable;
import java.util.Random;
import java.util.function.Predicate;

/**
 * {@code mods.backport.VillagerTrades}: the trade pools of careers with 1.14 trade tables (Village &amp; Pillage
 * Backport). A career is {@code "profession/career"}, such as {@code "minecraft:farmer/fisherman"}; a level is 1
 * (novice) to 5 (master). Each level offers two trades drawn from its pool. Prices and stock then follow the mod's
 * pricing, as for its own trades.
 */
@ZenRegister
@ZenClass("mods.backport.VillagerTrades")
public final class CtVillagerTrades {

    private static final String SYSTEM = RecipeTweaks.VILLAGER_TRADES;

    private CtVillagerTrades() {
    }

    /** Adds a trade to a career's pool at one level: {@code input} (and {@code input2}) for {@code output}. */
    @ZenMethod
    public static void add(final String career, final int level, IItemStack output, IItemStack input,
                           @Optional IItemStack input2, @Optional(valueLong = 12) int maxUses) {
        if (career == null || !career.contains("/") || level < 1 || level > 5 || output == null || input == null
                || maxUses < 1) {
            Ct.error(SYSTEM, "add needs a career (\"minecraft:farmer/farmer\"), a level from 1 to 5, an output and an input.");
            return;
        }
        final ItemStack sell = Ct.stack(output);
        final ItemStack buy = Ct.stack(input);
        final ItemStack buy2 = Ct.stack(input2);
        final int uses = maxUses;
        final TradeRegistry.VillagerTrade trade = new TradeRegistry.VillagerTrade() {
            @Override
            public MerchantRecipe offer(@Nullable EntityVillager villager, Random random) {
                return new MerchantRecipe(buy.copy(), buy2.copy(), sell.copy(), 0, uses);
            }
        };
        Ct.late(SYSTEM, "add " + output.toCommandString() + " for " + input.toCommandString()
                        + (input2 == null ? "" : " + " + input2.toCommandString()) + " to " + career + " level " + level,
                () -> TradeTweaks.addVillagerTrade(career, level, trade));
    }

    /**
     * Removes the trades for {@code output} (and only those taking {@code input}, when given).
     *
     * @param career a career, or {@code "*"} for every career
     * @param level  1 to 5, or 0 for every level
     */
    @ZenMethod
    public static void remove(String career, final int level, IIngredient output, @Optional IIngredient input) {
        if (career == null || level < 0 || level > 5 || output == null) {
            Ct.error(SYSTEM, "remove needs a career (or \"*\"), a level from 0 (every level) to 5 and an output.");
            return;
        }
        final String scope = scope(career);
        final Predicate<MerchantRecipe> filter = trades(output, input);
        Ct.late(SYSTEM, "remove " + output.toCommandString() + (input == null ? "" : " for " + input.toCommandString())
                        + " from " + career + (level == 0 ? "" : " level " + level),
                () -> TradeTweaks.removeVillagerTrades(scope, level, filter));
    }

    /** Empties a career's pools ({@code "*"} for every career), or one level's (1 to 5). */
    @ZenMethod
    public static void removeAll(String career, @Optional final int level) {
        if (career == null || level < 0 || level > 5) {
            Ct.error(SYSTEM, "removeAll needs a career (or \"*\") and, optionally, a level from 1 to 5.");
            return;
        }
        final String scope = scope(career);
        Ct.late(SYSTEM, "remove all from " + career + (level == 0 ? "" : " level " + level),
                () -> TradeTweaks.removeAllVillagerTrades(scope, level));
    }

    @Nullable
    private static String scope(String career) {
        return career.isEmpty() || career.equals("*") ? null : career;
    }

    /** By what the trade gives, and what it takes when an input is given (either of its two). */
    static Predicate<MerchantRecipe> trades(final IIngredient output, @Nullable final IIngredient input) {
        return recipe -> Ct.matches(output, recipe.getItemToSell()) && (input == null
                || Ct.matches(input, recipe.getItemToBuy()) || Ct.matches(input, recipe.getSecondItemToBuy()));
    }
}
