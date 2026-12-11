package com.exiledradio.backportcore.tweak;

import com.exiledradio.backportcore.trade.TradeRegistry;
import com.exiledradio.backportcore.trade.TradeRegistry.TraderPool;
import com.exiledradio.backportcore.trade.TradeRegistry.TraderTrade;
import com.exiledradio.backportcore.trade.TradeRegistry.VillagerTrade;

import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.village.MerchantRecipe;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Script changes to villager and wandering trader trades.
 *
 * <p>A pool entry is not a fixed trade (an enchanted book's price is rolled when it is offered), so a remove
 * matches the trade an entry offers: the entry stays in the pool, and an offer a remove matches is refused. A
 * villager then draws another entry, as today's villagers do when an entry offers nothing. A remove-all empties
 * the pool. As with {@link TweakList}, a remove does not touch trades added after it.
 *
 * <p>The mod that builds the trade lists (Village &amp; Pillage Backport) passes each pool through
 * {@link #villagerPool} and {@link #traderPool}: its own entries, then {@link TradeRegistry}'s.
 */
public final class TradeTweaks {

    private enum Kind { ADD, REMOVE, REMOVE_ALL }

    private static final class Op {
        final Kind kind;
        /** Career key, or the trader pool's name; null for every one. */
        @Nullable
        final String scope;
        /** 1 to 5, 0 for every level (always 0 for the trader). */
        final int level;
        @Nullable
        final Object trade;
        @Nullable
        final Predicate<MerchantRecipe> filter;

        Op(Kind kind, @Nullable String scope, int level, @Nullable Object trade, @Nullable Predicate<MerchantRecipe> filter) {
            this.kind = kind;
            this.scope = scope;
            this.level = level;
            this.trade = trade;
            this.filter = filter;
        }

        boolean covers(String scope, int level) {
            return (this.scope == null || this.scope.equals(scope)) && (this.level == 0 || this.level == level);
        }
    }

    private static final List<Op> VILLAGER = new ArrayList<Op>();
    private static final List<Op> TRADER = new ArrayList<Op>();

    private TradeTweaks() {
    }

    // ---------------------------------------------------------------------------------------------
    // Villagers
    // ---------------------------------------------------------------------------------------------

    /** @param careerKey {@code "profession registry name/career name"}, as {@link TradeRegistry} keys them */
    public static synchronized void addVillagerTrade(String careerKey, int level, VillagerTrade trade) {
        VILLAGER.add(new Op(Kind.ADD, careerKey, level, trade, null));
    }

    /** @param careerKey null for every career; @param level 0 for every level */
    public static synchronized void removeVillagerTrades(@Nullable String careerKey, int level, Predicate<MerchantRecipe> filter) {
        VILLAGER.add(new Op(Kind.REMOVE, careerKey, level, null, filter));
    }

    /** @param careerKey null for every career; @param level 0 for every level */
    public static synchronized void removeAllVillagerTrades(@Nullable String careerKey, int level) {
        VILLAGER.add(new Op(Kind.REMOVE_ALL, careerKey, level, null, null));
    }

    /** @return true if any script changed villager trades */
    public static synchronized boolean changesVillagers() {
        return !VILLAGER.isEmpty();
    }

    /** @return the pool for one career's level with the scripts' changes; {@code own} itself when there are none */
    public static synchronized List<VillagerTrade> villagerPool(String careerKey, int level, List<VillagerTrade> own) {
        // Data packs' villager_trade and trade_set files come before the scripts (1.9.0).
        own = com.exiledradio.backportcore.datapack.registry.PackTrades.villagerPool(careerKey, level, own);
        if (VILLAGER.isEmpty()) {
            return own;
        }
        List<VillagerTrade> out = new ArrayList<VillagerTrade>();
        List<Predicate<MerchantRecipe>> filters = filters(VILLAGER, -1, careerKey, level);
        if (filters != null) {
            for (VillagerTrade trade : own) {
                out.add(filtered(trade, filters));
            }
        }
        for (int i = 0; i < VILLAGER.size(); i++) {
            Op op = VILLAGER.get(i);
            if (op.kind == Kind.ADD && op.covers(careerKey, level)) {
                List<Predicate<MerchantRecipe>> later = filters(VILLAGER, i, careerKey, level);
                if (later != null) {
                    out.add(filtered((VillagerTrade) op.trade, later));
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Wandering trader
    // ---------------------------------------------------------------------------------------------

    public static synchronized void addTraderTrade(TraderPool pool, TraderTrade trade) {
        TRADER.add(new Op(Kind.ADD, pool.name(), 0, trade, null));
    }

    /** @param pool null for every pool */
    public static synchronized void removeTraderTrades(@Nullable TraderPool pool, Predicate<MerchantRecipe> filter) {
        TRADER.add(new Op(Kind.REMOVE, pool == null ? null : pool.name(), 0, null, filter));
    }

    /** @param pool null for every pool */
    public static synchronized void removeAllTraderTrades(@Nullable TraderPool pool) {
        TRADER.add(new Op(Kind.REMOVE_ALL, pool == null ? null : pool.name(), 0, null, null));
    }

    /** @return one trader pool with the scripts' changes; {@code own} itself when there are none */
    public static synchronized List<TraderTrade> traderPool(TraderPool pool, List<TraderTrade> own) {
        own = com.exiledradio.backportcore.datapack.registry.PackTrades.traderPool(pool, own);
        if (TRADER.isEmpty()) {
            return own;
        }
        List<TraderTrade> out = new ArrayList<TraderTrade>();
        List<Predicate<MerchantRecipe>> filters = filters(TRADER, -1, pool.name(), 0);
        if (filters != null) {
            for (TraderTrade trade : own) {
                out.add(filtered(trade, filters));
            }
        }
        for (int i = 0; i < TRADER.size(); i++) {
            Op op = TRADER.get(i);
            if (op.kind == Kind.ADD && op.covers(pool.name(), 0)) {
                List<Predicate<MerchantRecipe>> later = filters(TRADER, i, pool.name(), 0);
                if (later != null) {
                    out.add(filtered((TraderTrade) op.trade, later));
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------

    /**
     * @return the removes after {@code after} that cover this pool, or null if a remove-all after it empties the
     * pool
     */
    @Nullable
    private static List<Predicate<MerchantRecipe>> filters(List<Op> ops, int after, String scope, int level) {
        List<Predicate<MerchantRecipe>> out = new ArrayList<Predicate<MerchantRecipe>>();
        for (int i = after + 1; i < ops.size(); i++) {
            Op op = ops.get(i);
            if (op.kind == Kind.ADD || !op.covers(scope, level)) {
                continue;
            }
            if (op.kind == Kind.REMOVE_ALL) {
                return null;
            }
            out.add(op.filter);
        }
        return out;
    }

    private static boolean refused(@Nullable MerchantRecipe recipe, List<Predicate<MerchantRecipe>> filters) {
        if (recipe == null) {
            return false;
        }
        for (Predicate<MerchantRecipe> filter : filters) {
            if (filter.test(recipe)) {
                return true;
            }
        }
        return false;
    }

    private static VillagerTrade filtered(final VillagerTrade trade, final List<Predicate<MerchantRecipe>> filters) {
        if (filters.isEmpty()) {
            return trade;
        }
        return new VillagerTrade() {
            @Override
            public boolean available() {
                return trade.available();
            }

            @Nullable
            @Override
            public MerchantRecipe offer(@Nullable EntityVillager villager, Random random) {
                MerchantRecipe recipe = trade.offer(villager, random);
                return refused(recipe, filters) ? null : recipe;
            }
        };
    }

    private static TraderTrade filtered(final TraderTrade trade, final List<Predicate<MerchantRecipe>> filters) {
        if (filters.isEmpty()) {
            return trade;
        }
        return new TraderTrade() {
            @Override
            public boolean available() {
                return trade.available();
            }

            @Nullable
            @Override
            public MerchantRecipe offer(Random random) {
                MerchantRecipe recipe = trade.offer(random);
                return refused(recipe, filters) ? null : recipe;
            }
        };
    }
}
