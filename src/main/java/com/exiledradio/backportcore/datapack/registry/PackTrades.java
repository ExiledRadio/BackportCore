package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.WorldFiles;
import com.exiledradio.backportcore.trade.TradeRegistry;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Items;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.village.MerchantRecipe;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;
import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

/**
 * 26.1's villager trades as data: {@code villager_trade/} (one trade), {@code trade_set/} (a level's pool: which
 * trades, {@code #villager_trade} tag or list, and how many are drawn) and {@code tags/villager_trade/}, onto the
 * pools Village &amp; Pillage builds ({@link TradeRegistry}, {@link com.exiledradio.backportcore.tweak.TradeTweaks}).
 *
 * <p>Core ships 26.3's files as the base. A pool is left exactly as the backport builds it unless a data pack
 * touches it:
 * <ul>
 *   <li>a pack only adding trades to a level's tag (no {@code replace}) adds those trades to the backport's pool;</li>
 *   <li>a pack replacing the tag, taking a trade out, changing a vanilla trade's file or the level's
 *       {@code trade_set} makes that level's pool the data's: 26.3's trades as the files now say, plus what other
 *       mods added through {@link TradeRegistry};</li>
 *   <li>a {@code trade_set}'s {@code amount} is how many trades the level draws ({@link #villagerAmount}).</li>
 * </ul>
 * Scripts ({@code mods.backport.VillagerTrades}) apply after, so CraftTweaker keeps the last word.
 *
 * <p>A trade's {@code wants}, {@code additional_wants} and {@code gives} are items by today's ids;
 * {@code given_item_modifier} runs as loot functions, with {@code include_additional_cost_component} adding the
 * enchanting cost to the price; {@code merchant_predicate} is tested on the villager (its biome type through
 * {@link #villagerType}); {@code double_trade_price_enchantments} doubles the cost of those enchantments.
 * {@code xp} and {@code reputation_discount} are left to the backport's own rules. Server only: the world's packs
 * count, read again when a world starts.
 *
 * @since 1.9.0
 */
public final class PackTrades {

    public static final DataRegistry<JsonObject> TRADES = new DataRegistry<JsonObject>("villager_trade", true,
            PackTrades::read, "villager_trade");
    public static final DataRegistry<JsonObject> SETS = new DataRegistry<JsonObject>("trade_set", true,
            PackTrades::read, "trade_set");

    /** Village &amp; Pillage's career keys to today's professions. */
    private static final Map<String, String> PROFESSIONS = new HashMap<String, String>();

    private static volatile Function<EntityVillager, String> villagerType;

    static {
        String[] pairs = {"minecraft:farmer/farmer", "farmer", "minecraft:farmer/fisherman", "fisherman",
                "minecraft:farmer/shepherd", "shepherd", "minecraft:farmer/fletcher", "fletcher",
                "minecraft:librarian/librarian", "librarian", "minecraft:librarian/cartographer", "cartographer",
                "minecraft:priest/cleric", "cleric", "minecraft:smith/armor", "armorer", "minecraft:smith/weapon", "weaponsmith",
                "minecraft:smith/tool", "toolsmith", "minecraft:smith/mason", "mason", "minecraft:butcher/butcher", "butcher",
                "minecraft:butcher/leather", "leatherworker"};
        for (int i = 0; i < pairs.length; i += 2) {
            PROFESSIONS.put(pairs[i], pairs[i + 1]);
        }
        DataRegistries.afterLoad(PackTrades::forget);
    }

    private PackTrades() {
    }

    static void init() {
    }

    private static JsonObject read(ResourceLocation id, JsonObject json, @Nullable PackFormat format,
                                   @Nullable JsonObject existing, DataRegistry.Notes notes) {
        return json;
    }

    /** A career whose key is not one of 1.12.2's maps to this profession ({@code mymod:baker/baker} to {@code baker}). */
    public static synchronized void profession(String careerKey, String profession) {
        PROFESSIONS.put(careerKey, profession);
    }

    /**
     * How the villager's biome type reads ({@code minecraft:villager/variant}: {@code minecraft:desert}, ...). Village
     * &amp; Pillage sets it; without it the test is false.
     */
    public static void villagerType(Function<EntityVillager, String> type) {
        villagerType = type;
    }

    // ---- pools

    /** What a pack did to one pool. */
    private static final class Resolved {
        /** 0: nothing; 1: trades added; 2: the pool is the data's. */
        final int mode;
        final List<String> trades;
        @Nullable
        final JsonElement amount;

        Resolved(int mode, List<String> trades, @Nullable JsonElement amount) {
            this.mode = mode;
            this.trades = trades;
            this.amount = amount;
        }
    }

    private static final Map<String, Resolved> CACHE = new HashMap<String, Resolved>();

    private static synchronized void forget() {
        CACHE.clear();
    }

    /** @return the set id of a career's level: {@code minecraft:armorer/level_1}, or null for a career with none */
    @Nullable
    static String villagerSet(String careerKey, int level) {
        String prof;
        synchronized (PackTrades.class) {
            prof = PROFESSIONS.get(careerKey);
        }
        return prof == null ? null : "minecraft:" + prof + "/level_" + level;
    }

    static String traderSet(TradeRegistry.TraderPool pool) {
        switch (pool) {
            case BUYING:
                return "minecraft:wandering_trader/buying";
            case SPECIAL:
                return "minecraft:wandering_trader/uncommon";
            default:
                return "minecraft:wandering_trader/common";
        }
    }

    /**
     * {@link com.exiledradio.backportcore.tweak.TradeTweaks#villagerPool}'s first step: one career's level with the
     * data packs' changes; {@code own} itself when no pack touches it.
     */
    public static List<TradeRegistry.VillagerTrade> villagerPool(String careerKey, int level, List<TradeRegistry.VillagerTrade> own) {
        String set = villagerSet(careerKey, level);
        if (set == null || !PackRepository.active()) {
            return own;
        }
        Resolved r = resolve(set);
        if (r.mode == 0) {
            return own;
        }
        List<TradeRegistry.VillagerTrade> out = new ArrayList<TradeRegistry.VillagerTrade>();
        if (r.mode == 1) {
            out.addAll(own);
        } else {
            Set<TradeRegistry.VillagerTrade> others = Collections.newSetFromMap(new IdentityHashMap<TradeRegistry.VillagerTrade, Boolean>());
            others.addAll(TradeRegistry.villagerTrades(careerKey, level));
            for (TradeRegistry.VillagerTrade t : own) {
                if (others.contains(t)) {
                    out.add(t); // another mod's, through the registry: kept
                }
            }
        }
        for (String id : r.trades) {
            final JsonObject trade = TRADES.get(id);
            if (trade != null) {
                out.add(new DataTrade(id, trade));
            }
        }
        return out;
    }

    /** {@link #villagerPool} for one of the wandering trader's pools. */
    public static List<TradeRegistry.TraderTrade> traderPool(TradeRegistry.TraderPool pool, List<TradeRegistry.TraderTrade> own) {
        if (!PackRepository.active()) {
            return own;
        }
        Resolved r = resolve(traderSet(pool));
        if (r.mode == 0) {
            return own;
        }
        List<TradeRegistry.TraderTrade> out = new ArrayList<TradeRegistry.TraderTrade>();
        if (r.mode == 1) {
            out.addAll(own);
        } else {
            Set<TradeRegistry.TraderTrade> others = Collections.newSetFromMap(new IdentityHashMap<TradeRegistry.TraderTrade, Boolean>());
            others.addAll(TradeRegistry.traderTrades(pool));
            for (TradeRegistry.TraderTrade t : own) {
                if (others.contains(t)) {
                    out.add(t);
                }
            }
        }
        for (String id : r.trades) {
            JsonObject trade = TRADES.get(id);
            if (trade != null) {
                out.add(new DataTrade(id, trade));
            }
        }
        return out;
    }

    /**
     * @param own the backport's own count (two per level)
     * @return how many trades a villager draws at this level: a pack's {@code trade_set} {@code amount}, else {@code own}
     */
    public static int villagerAmount(String careerKey, int level, Random random, int own) {
        String set = villagerSet(careerKey, level);
        return set == null || !PackRepository.active() ? own : amount(set, random, own);
    }

    /** {@link #villagerAmount} for a trader pool (buying 2, uncommon 2 in 26.x, common 5). */
    public static int traderAmount(TradeRegistry.TraderPool pool, Random random, int own) {
        return PackRepository.active() ? amount(traderSet(pool), random, own) : own;
    }

    private static int amount(String set, Random random, int own) {
        Resolved r = resolve(set);
        if (r.amount == null) {
            return own;
        }
        return Math.max(0, ModernLoot.intOf(r.amount, new ModernLoot.Context(random, null, null), own));
    }

    private static synchronized Resolved resolve(String set) {
        Resolved r = CACHE.get(set);
        if (r == null) {
            r = compute(set);
            CACHE.put(set, r);
        }
        return r;
    }

    private static Resolved compute(String set) {
        JsonObject file = SETS.get(set);
        boolean setFromPack = SETS.fromPack(set);
        if (file == null) {
            return new Resolved(0, Collections.<String>emptyList(), null);
        }
        List<String> all = new ArrayList<String>(members(file.get("trades"), true));
        List<String> jars = new ArrayList<String>(members(file.get("trades"), false));
        boolean full = setFromPack && (!file.get("trades").equals(builtInTrades(set)));
        if (!full) {
            for (String id : jars) {
                if (!all.contains(id) || TRADES.fromPack(id)) {
                    full = true; // a trade taken out, or a vanilla trade's file changed
                    break;
                }
            }
        }
        JsonElement amount = setFromPack ? file.get("amount") : null;
        if (full) {
            return new Resolved(2, all, amount);
        }
        List<String> added = new ArrayList<String>();
        for (String id : all) {
            if (!jars.contains(id)) {
                added.add(id);
            }
        }
        return new Resolved(added.isEmpty() ? 0 : 1, added, amount);
    }

    /** @return the {@code trades} of the jars' copy of a trade set, or null */
    @Nullable
    private static JsonElement builtInTrades(String set) {
        ResourceLocation rl = ResourceIds.of(set);
        for (DataPacks.Sourced c : DataPacks.jsonAllSourced("data/" + rl.getNamespace() + "/trade_set/" + rl.getPath() + ".json")) {
            if (c.format == null && c.json.isJsonObject()) {
                return c.json.getAsJsonObject().get("trades");
            }
        }
        return null;
    }

    /** A {@code trades} field's ids: one id, a {@code #tag}, or a list of either. */
    private static Set<String> members(@Nullable JsonElement trades, boolean packs) {
        Set<String> out = new LinkedHashSet<String>();
        if (trades == null) {
            return out;
        }
        if (trades.isJsonArray()) {
            for (JsonElement e : trades.getAsJsonArray()) {
                out.addAll(members(e, packs));
            }
            return out;
        }
        String s = trades.getAsString();
        if (s.startsWith("#")) {
            tag(DataRegistry.normalize(s.substring(1)), packs, out, new HashSet<String>());
        } else {
            out.add(DataRegistry.normalize(s));
        }
        return out;
    }

    /** A {@code villager_trade} tag's members, from the jars only or with the packs (the world's too). */
    private static void tag(String id, boolean packs, Set<String> out, Set<String> visiting) {
        if (!visiting.add(id)) {
            return;
        }
        ResourceLocation rl = ResourceIds.of(id);
        String path = "data/" + rl.getNamespace() + "/tags/villager_trade/" + rl.getPath() + ".json";
        List<JsonObject> files = new ArrayList<JsonObject>();
        for (DataPacks.Sourced c : DataPacks.jsonAllSourced(path)) {
            if ((packs || c.format == null) && c.json.isJsonObject()) {
                files.add(c.json.getAsJsonObject());
            }
        }
        if (packs && PackRepository.active()) {
            WorldFiles.Sourced w = WorldFiles.dataSourced("tags/villager_trade", rl, ".json");
            JsonObject o = w == null ? null : readFile(w.file);
            if (o != null) {
                files.add(o);
            }
        }
        List<String> entries = new ArrayList<String>();
        for (JsonObject o : files) {
            if (o.has("replace") && o.get("replace").getAsBoolean()) {
                entries.clear();
            }
            if (o.has("values")) {
                for (JsonElement v : o.getAsJsonArray("values")) {
                    entries.add(v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString());
                }
            }
        }
        for (String e : entries) {
            if (e.startsWith("#")) {
                tag(DataRegistry.normalize(e.substring(1)), packs, out, visiting);
            } else {
                out.add(DataRegistry.normalize(e));
            }
        }
        visiting.remove(id);
    }

    @Nullable
    private static JsonObject readFile(File file) {
        try (Reader r = new InputStreamReader(PackFolders.open(file), StandardCharsets.UTF_8)) {
            JsonElement e = new JsonParser().parse(r);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (Exception e) {
            BackportCore.LOGGER.warn("Data packs: the trades file {} cannot be read; it is left out.", file, e);
            return null;
        }
    }

    // ---- one trade

    /** A {@code villager_trade} file as a pool entry. */
    static final class DataTrade implements TradeRegistry.VillagerTrade, TradeRegistry.TraderTrade {
        final String id;
        final JsonObject json;

        DataTrade(String id, JsonObject json) {
            this.id = id;
            this.json = json;
        }

        @Override
        public boolean available() {
            return !stack(this.json.get("gives")).isEmpty() && !stack(this.json.get("wants")).isEmpty()
                    || this.json.has("wants") && costOnly(this.json.getAsJsonObject("wants"));
        }

        @Nullable
        @Override
        public MerchantRecipe offer(@Nullable EntityVillager villager, Random random) {
            return make(this.id, this.json, villager, random);
        }

        @Nullable
        @Override
        public MerchantRecipe offer(Random random) {
            return make(this.id, this.json, null, random);
        }

        @Override
        public String toString() {
            return this.id;
        }
    }

    /** A price paid in emeralds whose count comes from the enchanting cost alone (26.1's enchanted book). */
    private static boolean costOnly(JsonObject wants) {
        return wants.has("count") && wants.get("count").isJsonPrimitive() && wants.get("count").getAsInt() == 0;
    }

    /** @return the trade, or null when it cannot be made here (an item missing, the merchant test false, a discard) */
    @Nullable
    static MerchantRecipe make(String id, JsonObject t, @Nullable EntityVillager villager, Random random) {
        if (t.has("merchant_predicate") && !merchant(t.get("merchant_predicate"), villager)) {
            return null;
        }
        ModernLoot.Context ctx = new ModernLoot.Context(random, null, null);
        if (villager != null && villager.world instanceof WorldServer) {
            ctx.about(villager, (WorldServer) villager.world, null);
        }
        ItemStack gives = stack(t.get("gives"));
        if (gives.isEmpty()) {
            return null;
        }
        int cost = 0;
        Set<String> doubled = t.has("double_trade_price_enchantments")
                ? doubled(t.get("double_trade_price_enchantments")) : Collections.<String>emptySet();
        if (t.has("given_item_modifier")) {
            JsonElement mods = t.get("given_item_modifier");
            JsonArray list = mods.isJsonArray() ? mods.getAsJsonArray() : single(mods);
            for (JsonElement m : list) {
                if (!m.isJsonObject()) {
                    continue;
                }
                JsonObject fn = m.getAsJsonObject();
                String type = ModernLoot.name(ModernLoot.string(fn, "function", ModernLoot.string(fn, "type", "")));
                boolean withCost = fn.has("include_additional_cost_component") && fn.get("include_additional_cost_component").getAsBoolean();
                if (type.startsWith("enchant_") && gives.getItem() == Items.ENCHANTED_BOOK
                        && ItemEnchantedBook.getEnchantments(gives).isEmpty()) {
                    // Today's enchanted book with nothing stored is enchanted as a book; 1.12.2 enchants only a book.
                    gives = new ItemStack(Items.BOOK, gives.getCount());
                }
                if ("filtered".equals(type)) {
                    JsonObject next = filter(fn, gives) ? (fn.has("on_pass") ? fn.getAsJsonObject("on_pass") : null)
                            : (fn.has("on_fail") ? fn.getAsJsonObject("on_fail") : null);
                    if (next != null) {
                        gives = ModernLoot.applyFunction(next, gives, ctx);
                    }
                } else if ("enchant_with_levels".equals(type) && withCost) {
                    int levels = ModernLoot.intOf(fn.get("levels"), ctx, 1);
                    JsonObject fixed = copy(fn);
                    fixed.addProperty("levels", levels);
                    gives = ModernLoot.applyFunction(fixed, gives, ctx);
                    cost += levels;
                } else {
                    Map<Enchantment, Integer> before = gives.isEmpty() ? Collections.<Enchantment, Integer>emptyMap()
                            : EnchantmentHelper.getEnchantments(gives);
                    gives = ModernLoot.applyFunction(fn, gives, ctx);
                    if (withCost && gives != null && "enchant_randomly".equals(type)) {
                        cost += randomCost(before, EnchantmentHelper.getEnchantments(gives), doubled, random);
                    }
                }
                if (gives == null || gives.isEmpty()) {
                    return null;
                }
            }
        }
        ItemStack wants = stack(t.get("wants"));
        if (wants.isEmpty() && t.has("wants")) {
            JsonObject w = t.getAsJsonObject("wants");
            ItemStack item = ModernLoot.item(ModernLoot.string(w, "id", "minecraft:emerald"), null);
            if (item.isEmpty()) {
                return null;
            }
            wants = item;
            wants.setCount(0);
        }
        if (wants.isEmpty() && cost == 0) {
            return null;
        }
        wants.setCount(Math.max(1, Math.min(wants.getMaxStackSize(), wants.getCount() + cost)));
        ItemStack second = t.has("additional_wants") ? stack(t.get("additional_wants")) : ItemStack.EMPTY;
        if (t.has("additional_wants") && second.isEmpty()) {
            return null;
        }
        int uses = t.has("max_uses") ? t.get("max_uses").getAsInt() : 4;
        return new MerchantRecipe(wants, second, gives, 0, uses);
    }

    private static JsonArray single(JsonElement e) {
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }

    /**
     * 26.1's {@code EnchantRandomlyFunction} with the cost component: {@code 2 + random(5 + level * 10) + 3 * level},
     * doubled for the {@code double_trade_price_enchantments}.
     */
    private static int randomCost(Map<Enchantment, Integer> before, Map<Enchantment, Integer> after, Set<String> doubled, Random random) {
        int cost = 0;
        for (Map.Entry<Enchantment, Integer> e : after.entrySet()) {
            if (before.containsKey(e.getKey())) {
                continue;
            }
            int level = e.getValue();
            int c = 2 + random.nextInt(5 + level * 10) + 3 * level;
            ResourceLocation name = e.getKey().getRegistryName();
            if (name != null && (doubled.contains(name.toString()) || e.getKey().isTreasureEnchantment() && doubled.contains("#treasure"))) {
                c *= 2;
            }
            cost += c;
        }
        return cost;
    }

    /** The enchantments whose cost doubles: ids, or {@code #treasure} for 1.12.2's treasure flag. */
    private static Set<String> doubled(JsonElement e) {
        Set<String> out = new HashSet<String>();
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
                out.add(DataRegistry.normalize(x.getAsString()));
            }
        } else {
            String s = e.getAsString();
            if (s.startsWith("#")) {
                out.add("#treasure"); // #double_trade_price is #treasure in every version that has it
            } else {
                out.add(DataRegistry.normalize(s));
            }
        }
        return out;
    }

    /** {@code filtered}'s {@code item_filter}: items, and the component tests trades use (enchanted, a map). */
    private static boolean filter(JsonObject fn, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        JsonObject f = fn.has("item_filter") ? fn.getAsJsonObject("item_filter") : new JsonObject();
        if (f.has("predicates")) {
            JsonObject p = f.getAsJsonObject("predicates");
            if (p.has("minecraft:enchantments") && EnchantmentHelper.getEnchantments(stack).isEmpty()
                    && stack.getItem() != Items.ENCHANTED_BOOK) {
                return false;
            }
            if (p.has("minecraft:stored_enchantments") && (stack.getItem() != Items.ENCHANTED_BOOK
                    || EnchantmentHelper.getEnchantments(stack).isEmpty())) {
                return false;
            }
            if (p.has("minecraft:map_id") && stack.getItem() != Items.FILLED_MAP) {
                return false;
            }
            JsonObject rest = copy(f);
            rest.remove("predicates");
            f = rest;
        }
        return f.entrySet().isEmpty() || ModernLoot.itemMatches(f, stack, null);
    }

    /** {@code merchant_predicate}: a villager's biome type ({@code minecraft:villager/variant}), or any loot condition. */
    private static boolean merchant(JsonElement p, @Nullable EntityVillager villager) {
        if (villager == null) {
            return false;
        }
        JsonObject o = p.getAsJsonObject();
        JsonObject pred = o.has("predicate") ? o.getAsJsonObject("predicate") : null;
        JsonObject subs = pred != null && pred.has("minecraft:predicates") ? pred.getAsJsonObject("minecraft:predicates") : null;
        if (subs != null && subs.has("minecraft:villager/variant") && pred.entrySet().size() == 1 && subs.entrySet().size() == 1) {
            Function<EntityVillager, String> type = villagerType;
            String own = type == null ? null : DataRegistry.normalize(type.apply(villager));
            if (own == null) {
                return false;
            }
            JsonElement want = subs.get("minecraft:villager/variant");
            if (want.isJsonArray()) {
                for (JsonElement w : want.getAsJsonArray()) {
                    if (own.equals(DataRegistry.normalize(w.getAsString()))) {
                        return true;
                    }
                }
                return false;
            }
            return own.equals(DataRegistry.normalize(want.getAsString()));
        }
        if (!(villager.world instanceof WorldServer)) {
            return false;
        }
        ModernLoot.Context ctx = new ModernLoot.Context(villager.getRNG(), null, null).about(villager, (WorldServer) villager.world, null);
        return ModernLoot.test(p, ctx);
    }

    /** A trade's item: {@code {"id", "count", "components"}}; EMPTY when the game lacks it. */
    static ItemStack stack(@Nullable JsonElement e) {
        if (e == null || !e.isJsonObject()) {
            return ItemStack.EMPTY;
        }
        JsonObject o = e.getAsJsonObject();
        ItemStack s = ModernLoot.item(ModernLoot.string(o, "id", "minecraft:air"), null);
        if (s.isEmpty()) {
            return ItemStack.EMPTY;
        }
        s = s.copy();
        int count = o.has("count") && o.get("count").isJsonPrimitive() ? o.get("count").getAsInt() : 1;
        if (count <= 0) {
            return ItemStack.EMPTY;
        }
        s.setCount(Math.min(count, s.getMaxStackSize()));
        return s;
    }

    /** @return one trade file's offer with no villager (a recipe viewer's example, tests), or null */
    @Nullable
    public static MerchantRecipe example(String id, Random random) {
        JsonObject t = TRADES.get(id);
        return t == null ? null : make(DataRegistry.normalize(id), t, null, random);
    }

    /** For dumps and tests: each set's mode and trades, after the packs. */
    public static Map<String, String> describe() {
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (String set : SETS.ids()) {
            Resolved r = resolve(set);
            out.put(set, (r.mode == 0 ? "as built" : r.mode == 1 ? "adds " : "data ") + (r.mode == 0 ? "" : r.trades.toString())
                    + (r.amount != null ? " amount " + r.amount : ""));
        }
        return out;
    }

    /** Gson 2.8.0 (1.12.2's) has no public deepCopy. */
    private static JsonObject copy(JsonObject o) {
        return new JsonParser().parse(o.toString()).getAsJsonObject();
    }
}
