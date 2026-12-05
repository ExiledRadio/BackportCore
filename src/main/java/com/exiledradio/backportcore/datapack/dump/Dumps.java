package com.exiledradio.backportcore.datapack.dump;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.tag.Tag;
import com.exiledradio.backportcore.tag.TagRegistry;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.trade.TradeRegistry;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.Criterion;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.village.MerchantRecipe;
import net.minecraft.village.MerchantRecipeList;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraft.world.storage.loot.LootTableManager;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.VillagerRegistry;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.registries.IForgeRegistryEntry;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * Sorted, canonical text of what the game holds, for proving that a change changes nothing: recipes (crafting and
 * smelting), loot tables (each table's JSON through 1.12.2's own serializer plus a histogram of 1,000 rolls from a
 * fixed seed), tags, villager and wandering trader trades (one sample each from a fixed seed) and advancements.
 * Written by {@code /backportdump} and {@code -Pselftest=dump} to {@code <game>/backportcore/dumps/<kind>.txt}; the
 * installed mods go to {@code mods.txt}, so two dumps diff only in content. Nothing in them depends on the time or
 * on the order mods registered things in.
 *
 * @since 1.8.0
 */
public final class Dumps {

    public static final List<String> KINDS = Collections.unmodifiableList(java.util.Arrays.asList(
            "recipes", "loot", "tags", "trades", "advancements", "catalog"));

    /** Loot rolls per table, and the seed they start from. */
    public static final int ROLLS = 1000;
    public static final long SEED = 1128L;

    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private Dumps() {
    }

    /** @return {@code <game>/backportcore/dumps} */
    public static File folder() {
        return new File(Loader.instance().getConfigDir().getParentFile(), "backportcore/dumps");
    }

    /**
     * Writes one kind, and {@code mods.txt}.
     *
     * @return the file written
     */
    public static File write(MinecraftServer server, String kind) throws IOException {
        List<String> lines = lines(server, kind);
        File dir = folder();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("could not make " + dir);
        }
        writeLines(new File(dir, "mods.txt"), mods());
        File file = new File(dir, kind + ".txt");
        writeLines(file, lines);
        return file;
    }

    /** @return the dump of one kind, as lines */
    public static List<String> lines(MinecraftServer server, String kind) {
        switch (kind) {
            case "recipes": return recipes();
            case "loot": return loot(server.getWorld(0));
            case "tags": return tags();
            case "trades": return trades(server.getWorld(0));
            case "advancements": return advancements(server);
            case "catalog": return catalog();
            default: throw new IllegalArgumentException("unknown dump " + kind);
        }
    }

    private static void writeLines(File file, List<String> lines) throws IOException {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            for (String l : lines) {
                w.write(l);
                w.write('\n');
            }
        }
    }

    private static List<String> mods() {
        List<String> out = new ArrayList<String>();
        for (ModContainer m : Loader.instance().getActiveModList()) {
            out.add(m.getModId() + " " + m.getVersion());
        }
        Collections.sort(out);
        return out;
    }

    // ---- recipes

    static List<String> recipes() {
        List<String> out = new ArrayList<String>();
        Map<String, String> crafting = new TreeMap<String, String>();
        for (IRecipe r : ForgeRegistries.RECIPES.getValuesCollection()) {
            StringBuilder sb = new StringBuilder();
            sb.append(r.getRegistryName()).append(" | ").append(type(r));
            if (!r.getGroup().isEmpty()) {
                sb.append(" | group ").append(r.getGroup());
            }
            if (r instanceof IShapedRecipe) {
                IShapedRecipe s = (IShapedRecipe) r;
                sb.append(" | ").append(s.getRecipeWidth()).append('x').append(s.getRecipeHeight());
            }
            sb.append(" | ");
            List<Ingredient> ings = r.getIngredients();
            for (int i = 0; i < ings.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(ingredient(ings.get(i)));
            }
            sb.append(" -> ").append(stack(r.getRecipeOutput()));
            crafting.put(String.valueOf(r.getRegistryName()), sb.toString());
        }
        out.add("# crafting: " + crafting.size());
        out.addAll(crafting.values());
        List<String> smelting = new ArrayList<String>();
        for (Map.Entry<ItemStack, ItemStack> e : FurnaceRecipes.instance().getSmeltingList().entrySet()) {
            float xp = FurnaceRecipes.instance().getSmeltingExperience(e.getValue());
            smelting.add(stack(e.getKey()) + " -> " + stack(e.getValue()) + " | xp " + xp);
        }
        Collections.sort(smelting);
        out.add("# smelting: " + smelting.size());
        out.addAll(smelting);
        return out;
    }

    private static String type(Object o) {
        Class<?> c = o.getClass();
        while (c.isAnonymousClass() && c.getSuperclass() != null) {
            c = c.getSuperclass();
        }
        return c.getName();
    }

    static String ingredient(Ingredient ing) {
        if (ing == Ingredient.EMPTY) {
            return "-";
        }
        ItemStack[] stacks = ing.getMatchingStacks();
        if (stacks.length == 0) {
            return "(nothing)";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < stacks.length; i++) {
            if (i > 0) {
                sb.append('|');
            }
            sb.append(stack(stacks[i]));
        }
        return stacks.length > 1 ? "[" + sb + "]" : sb.toString();
    }

    /** {@code minecraft:wool@14 x2 {display:...}}; {@code *} for any metadata; {@code -} for nothing */
    public static String stack(ItemStack s) {
        if (s == null || s.isEmpty()) {
            return "-";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(s.getItem().getRegistryName()).append('@');
        if (s.getItem() instanceof net.minecraft.item.ItemMap) {
            // A map's metadata is its map number, which depends on how many maps the world has made.
            sb.append('#');
        } else {
            sb.append(s.getMetadata() == OreDictionary.WILDCARD_VALUE ? "*" : Integer.toString(s.getMetadata()));
        }
        if (s.getCount() != 1) {
            sb.append(" x").append(s.getCount());
        }
        if (s.getTagCompound() != null) {
            sb.append(' ').append(s.getTagCompound());
        }
        return sb.toString();
    }

    // ---- loot

    static List<String> loot(WorldServer world) {
        List<String> out = new ArrayList<String>();
        LootTableManager manager = world.getLootTableManager();
        Gson gson = lootGson();
        List<ResourceLocation> ids = new ArrayList<ResourceLocation>(LootTableList.getAll());
        ids.sort((a, b) -> a.toString().compareTo(b.toString()));
        out.add("# loot tables: " + ids.size() + ", " + ROLLS + " rolls each from seed " + SEED);
        for (ResourceLocation id : ids) {
            out.add("== " + id);
            LootTable table;
            try {
                table = manager.getLootTableFromLocation(id);
            } catch (RuntimeException e) {
                out.add("could not load: " + e);
                continue;
            }
            if (table == LootTable.EMPTY_LOOT_TABLE) {
                out.add("(empty)");
                continue;
            }
            if (gson != null) {
                try {
                    out.addAll(java.util.Arrays.asList(PRETTY.toJson(new JsonParser().parse(gson.toJson(table))).split("\n")));
                } catch (RuntimeException e) {
                    out.add("could not write as JSON: " + e);
                }
            }
            Map<String, Long> histogram = new TreeMap<String, Long>();
            Random random = new Random(SEED ^ id.toString().hashCode());
            int failed = 0;
            for (int i = 0; i < ROLLS; i++) {
                try {
                    LootContext ctx = new LootContext.Builder(world).build();
                    for (ItemStack s : table.generateLootForPools(random, ctx)) {
                        String key = stackKey(s);
                        Long n = histogram.get(key);
                        histogram.put(key, (n == null ? 0 : n) + s.getCount());
                    }
                } catch (RuntimeException e) {
                    failed++;
                }
            }
            out.add("rolls:" + (failed > 0 ? " (" + failed + " threw)" : ""));
            for (Map.Entry<String, Long> e : histogram.entrySet()) {
                out.add("  " + e.getKey() + " " + e.getValue());
            }
        }
        return out;
    }

    /** The item and its NBT, without the count (the histogram sums counts). */
    private static String stackKey(ItemStack s) {
        ItemStack one = s.copy();
        one.setCount(1);
        return stack(one);
    }

    /** 1.12.2's own loot table Gson ({@code LootTableManager}'s private one), found by type. */
    @Nullable
    private static Gson lootGson() {
        for (Field f : LootTableManager.class.getDeclaredFields()) {
            if (f.getType() == Gson.class) {
                try {
                    f.setAccessible(true);
                    return (Gson) f.get(null);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    BackportCore.LOGGER.warn("Could not read the loot table Gson: {}", e.toString());
                }
            }
        }
        return null;
    }

    // ---- tags

    static List<String> tags() {
        List<String> out = new ArrayList<String>();
        for (TagRegistry registry : TagRegistry.values()) {
            for (String id : Tags.ids(registry)) {
                Tag<Object> tag = Tags.get(registry, id);
                List<String> members = new ArrayList<String>();
                for (Object v : tag.values()) {
                    String name = name(v);
                    if (registry == TagRegistry.BLOCK || registry == TagRegistry.ITEM) {
                        BitSet meta = tag.metadata(v);
                        if (meta != null) {
                            name += "@" + meta.toString().replace(" ", "").replace("{", "").replace("}", "");
                        }
                    }
                    members.add(name);
                }
                Collections.sort(members);
                out.add(registry.folder() + " #" + id + " (" + members.size() + ")" + (tag.missing().isEmpty() ? "" : " missing " + tag.missing()));
                for (String m : members) {
                    out.add("  " + m);
                }
            }
        }
        return out;
    }

    private static String name(Object v) {
        if (v instanceof IForgeRegistryEntry) {
            return String.valueOf(((IForgeRegistryEntry<?>) v).getRegistryName());
        }
        if (v instanceof Fluid) {
            return ((Fluid) v).getName();
        }
        if (v instanceof Class && Entity.class.isAssignableFrom((Class<?>) v)) {
            @SuppressWarnings("unchecked")
            ResourceLocation id = EntityList.getKey((Class<? extends Entity>) v);
            return String.valueOf(id);
        }
        if (v instanceof EntityEntry) {
            return String.valueOf(((EntityEntry) v).getRegistryName());
        }
        return String.valueOf(v);
    }

    // ---- trades

    static List<String> trades(WorldServer world) {
        List<String> out = new ArrayList<String>();
        List<VillagerRegistry.VillagerProfession> professions = new ArrayList<VillagerRegistry.VillagerProfession>(ForgeRegistries.VILLAGER_PROFESSIONS.getValuesCollection());
        professions.sort((a, b) -> String.valueOf(a.getRegistryName()).compareTo(String.valueOf(b.getRegistryName())));
        for (VillagerRegistry.VillagerProfession prof : professions) {
            for (VillagerRegistry.VillagerCareer career : careers(prof)) {
                String key = prof.getRegistryName() + "/" + career.getName();
                for (int level = 0; ; level++) {
                    List<EntityVillager.ITradeList> lists = career.getTrades(level);
                    if (lists == null) {
                        break;
                    }
                    for (int i = 0; i < lists.size(); i++) {
                        EntityVillager.ITradeList list = lists.get(i);
                        StringBuilder sb = new StringBuilder(key).append(" level ").append(level + 1).append(" #").append(i)
                                .append(" ").append(type(list)).append(" :");
                        if (list.getClass().getName().equals("net.minecraft.entity.passive.EntityVillager$TreasureMapForEmeralds")) {
                            // Sampling it would search for a structure and save a new map in the world.
                            out.add(sb.append(" (a treasure map: not sampled)").toString());
                            continue;
                        }
                        try {
                            EntityVillager villager = new EntityVillager(world);
                            villager.setProfession(prof);
                            MerchantRecipeList recipes = new MerchantRecipeList();
                            list.addMerchantRecipe(villager, recipes, new Random(SEED ^ (key + level + i).hashCode()));
                            for (MerchantRecipe r : recipes) {
                                sb.append(' ').append(offer(r));
                            }
                        } catch (RuntimeException e) {
                            sb.append(" sample threw ").append(e.getClass().getSimpleName());
                        }
                        out.add(sb.toString());
                    }
                }
            }
        }
        out.add("# TradeRegistry villager pools");
        for (String career : TradeRegistry.villagerCareerKeys()) {
            for (int level = 1; level <= 5; level++) {
                List<TradeRegistry.VillagerTrade> trades = TradeRegistry.villagerTrades(career, level);
                for (int i = 0; i < trades.size(); i++) {
                    TradeRegistry.VillagerTrade t = trades.get(i);
                    StringBuilder sb = new StringBuilder(career).append(" level ").append(level).append(" #").append(i)
                            .append(t.available() ? "" : " (unavailable)").append(" :");
                    try {
                        MerchantRecipe r = t.offer(null, new Random(SEED ^ (career + level + i).hashCode()));
                        sb.append(' ').append(r == null ? "none" : offer(r));
                    } catch (RuntimeException e) {
                        sb.append(" sample threw ").append(e.getClass().getSimpleName());
                    }
                    out.add(sb.toString());
                }
            }
        }
        out.add("# TradeRegistry wandering trader pools");
        for (TradeRegistry.TraderPool pool : TradeRegistry.TraderPool.values()) {
            List<TradeRegistry.TraderTrade> trades = TradeRegistry.traderTrades(pool);
            for (int i = 0; i < trades.size(); i++) {
                TradeRegistry.TraderTrade t = trades.get(i);
                StringBuilder sb = new StringBuilder(pool.name().toLowerCase(Locale.ROOT)).append(" #").append(i)
                        .append(t.available() ? "" : " (unavailable)").append(" :");
                try {
                    MerchantRecipe r = t.offer(new Random(SEED ^ (pool.name() + i).hashCode()));
                    sb.append(' ').append(r == null ? "none" : offer(r));
                } catch (RuntimeException e) {
                    sb.append(" sample threw ").append(e.getClass().getSimpleName());
                }
                out.add(sb.toString());
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<VillagerRegistry.VillagerCareer> careers(VillagerRegistry.VillagerProfession prof) {
        try {
            Field f = VillagerRegistry.VillagerProfession.class.getDeclaredField("careers");
            f.setAccessible(true);
            return new ArrayList<VillagerRegistry.VillagerCareer>((List<VillagerRegistry.VillagerCareer>) f.get(prof));
        } catch (ReflectiveOperationException | RuntimeException e) {
            BackportCore.LOGGER.warn("Could not list the careers of {}: {}", prof.getRegistryName(), e.toString());
            return Collections.emptyList();
        }
    }

    private static String offer(MerchantRecipe r) {
        return "[" + stack(r.getItemToBuy()) + (r.hasSecondItemToBuy() ? " + " + stack(r.getSecondItemToBuy()) : "")
                + " => " + stack(r.getItemToSell()) + " uses " + r.getMaxTradeUses() + "]";
    }

    // ---- the catalog

    /** Every row of the block and item catalog, and the release table, as Core loaded them. */
    static List<String> catalog() {
        List<String> out = new ArrayList<String>();
        for (com.exiledradio.backportcore.catalog.Catalog.Version v : com.exiledradio.backportcore.catalog.Catalog.versions()) {
            out.add("version " + v.text + " data " + v.dataVersion + " format " + v.format);
        }
        for (com.exiledradio.backportcore.catalog.Entry e : com.exiledradio.backportcore.catalog.Catalog.blocks()) {
            out.add("block " + e.row());
        }
        for (com.exiledradio.backportcore.catalog.Entry e : com.exiledradio.backportcore.catalog.Catalog.items()) {
            out.add("item " + e.row());
        }
        for (com.exiledradio.backportcore.catalog.Catalog.Rename r : com.exiledradio.backportcore.catalog.Catalog.renames()) {
            out.add("rename " + r.dataVersion + " " + r.from + " -> " + r.to);
        }
        return out;
    }

    // ---- advancements

    static List<String> advancements(MinecraftServer server) {
        Map<String, String> sorted = new TreeMap<String, String>();
        for (Advancement a : server.getAdvancementManager().getAdvancements()) {
            StringBuilder sb = new StringBuilder();
            sb.append(a.getId());
            sb.append(" | parent ").append(a.getParent() == null ? "-" : a.getParent().getId());
            if (a.getDisplay() != null) {
                net.minecraft.util.text.ITextComponent title = a.getDisplay().getTitle();
                sb.append(" | ").append(a.getDisplay().getFrame().getName()).append(' ')
                        .append(title instanceof net.minecraft.util.text.TextComponentTranslation
                                ? ((net.minecraft.util.text.TextComponentTranslation) title).getKey() : title.getUnformattedText());
            }
            List<String> criteria = new ArrayList<String>();
            for (Map.Entry<String, Criterion> c : a.getCriteria().entrySet()) {
                criteria.add(c.getKey() + "=" + c.getValue().getCriterionInstance().getId());
            }
            Collections.sort(criteria);
            sb.append(" | criteria ").append(criteria);
            List<String> reqs = new ArrayList<String>();
            for (String[] or : a.getRequirements()) {
                List<String> any = new ArrayList<String>(java.util.Arrays.asList(or));
                Collections.sort(any);
                reqs.add(String.join("|", any));
            }
            Collections.sort(reqs);
            sb.append(" | requires ").append(reqs);
            sorted.put(a.getId().toString(), sb.toString());
        }
        List<String> out = new ArrayList<String>();
        out.add("# advancements: " + sorted.size());
        out.addAll(sorted.values());
        return out;
    }
}
