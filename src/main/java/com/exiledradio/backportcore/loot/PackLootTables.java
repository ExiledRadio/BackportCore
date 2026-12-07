package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootPool;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Data packs' loot tables ({@code data/<ns>/loot_table/<path>.json}, 1.13-1.20's {@code loot_tables/}) in place of
 * 1.12.2's table of the same id, or of the id 1.12.2 names differently ({@code entities/zombified_piglin} is
 * 1.12.2's {@code entities/zombie_pigman}, through {@link ModernPalette#lootTable}). The table is replaced at the
 * highest priority, so the backports still add to it at theirs (config {@code dataPacks.keepFamilyLootAdditions}),
 * and loot modifiers still apply.
 *
 * <p>Read from the data packs only (not mod jars), the topmost pack's copy; a table 1.12.2 has no id for is still
 * rolled by a pack's {@code loot_table} entry that names it.
 *
 * @since 1.8.0
 */
public final class PackLootTables {

    /** A pack's table: its JSON and the format it is written for. */
    public static final class Found {
        public final JsonObject json;
        @Nullable
        public final PackFormat format;
        public final String path;

        Found(JsonObject json, @Nullable PackFormat format, String path) {
            this.json = json;
            this.format = format;
            this.path = path;
        }
    }

    private static final Map<String, Object> CACHE = new ConcurrentHashMap<String, Object>();
    private static final Object NONE = new Object();
    private static volatile int cacheGeneration = -1;
    /** Tables this class made, until the lowest-priority hook has seen them. */
    private static final Set<LootTable> MADE = Collections.newSetFromMap(new WeakHashMap<LootTable, Boolean>());

    PackLootTables() {
    }

    /** @return the topmost data pack's table of that id (today's or a release's name), or null */
    @Nullable
    public static Found find(String id) {
        if (!PackRepository.active()) {
            return null;
        }
        int generation = Tags.generation();
        if (generation != cacheGeneration) {
            CACHE.clear();
            cacheGeneration = generation;
        }
        String key = id.indexOf(':') < 0 ? "minecraft:" + id : id;
        Object hit = CACHE.get(key);
        if (hit == null) {
            hit = read(key);
            CACHE.put(key, hit == null ? NONE : hit);
        }
        return hit instanceof Found ? (Found) hit : null;
    }

    @Nullable
    private static Found read(String id) {
        int colon = id.indexOf(':');
        String ns = id.substring(0, colon);
        String path = id.substring(colon + 1);
        for (String folder : new String[] {"loot_table", "loot_tables"}) {
            String file = "data/" + ns + "/" + folder + "/" + path + ".json";
            List<DataPacks.Sourced> copies = DataPacks.jsonAllSourced(file);
            for (int i = copies.size() - 1; i >= 0; i--) {
                DataPacks.Sourced c = copies.get(i);
                if (c.format == null) {
                    continue; // a mod jar's file: not a data pack's
                }
                if (!c.json.isJsonObject()) {
                    BackportCore.LOGGER.error("Data pack loot table {} is not a JSON object; 1.12.2's table is kept.", file);
                    return null;
                }
                return new Found(c.json.getAsJsonObject(), c.format, file);
            }
        }
        return null;
    }

    /** @return the pack's table for 1.12.2's id: under that id, or under today's name for it */
    @Nullable
    static Found forLegacy(ResourceLocation id) {
        Found f = find(id.toString());
        if (f == null) {
            String modern = ModernPalette.modernLootTable(id.toString());
            if (!modern.equals(id.toString())) {
                f = find(modern);
            }
        }
        return f;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onTableLoad(LootTableLoadEvent event) {
        Found found = forLegacy(event.getName());
        if (found == null) {
            return;
        }
        LootTable made = build(found, poolNames(event.getTable()));
        synchronized (MADE) {
            MADE.add(made);
        }
        event.setTable(made);
        BackportCore.LOGGER.debug("Loot table {} from data pack file {}.", event.getName(), found.path);
    }

    /** One {@link ModernLootPool} per pack pool, named as 1.12.2's pool at that place, so a backport finds it. */
    static LootTable build(Found found, List<String> legacyNames) {
        JsonArray functions = found.json.has("functions") ? found.json.getAsJsonArray("functions") : null;
        List<LootPool> pools = new ArrayList<LootPool>();
        JsonArray list = found.json.has("pools") ? found.json.getAsJsonArray("pools") : new JsonArray();
        int i = 0;
        for (JsonElement p : list) {
            if (!p.isJsonObject()) {
                continue;
            }
            String name = i < legacyNames.size() ? legacyNames.get(i) : (i == 0 ? "main" : "pool" + i);
            pools.add(new ModernLootPool(name, p.getAsJsonObject(), functions, found.format));
            i++;
        }
        if (pools.isEmpty() && functions == null) {
            return new LootTable(new LootPool[0]);
        }
        return new LootTable(pools.toArray(new LootPool[0]));
    }

    /**
     * Called by the lowest-priority hook before loot modifiers wrap the table: with
     * {@code dataPacks.keepFamilyLootAdditions} off, a pack's table loses what the backports added to it.
     */
    static void afterAdditions(LootTable table) {
        boolean ours;
        synchronized (MADE) {
            ours = MADE.remove(table);
        }
        if (!ours || CoreConfig.dataPacks.keepFamilyLootAdditions) {
            return;
        }
        List<LootPool> pools = pools(table);
        if (pools == null) {
            return;
        }
        pools.removeIf(p -> !(p instanceof ModernLootPool));
        for (LootPool p : pools) {
            ((ModernLootPool) p).clearAdded();
        }
    }

    private static List<String> poolNames(@Nullable LootTable table) {
        List<String> out = new ArrayList<String>();
        List<LootPool> pools = table == null ? null : pools(table);
        if (pools != null) {
            for (LootPool p : pools) {
                out.add(p.getName());
            }
        }
        return out;
    }

    @Nullable
    private static Field poolsField;
    private static boolean poolsFailed;

    @Nullable
    @SuppressWarnings("unchecked")
    static List<LootPool> pools(LootTable table) {
        synchronized (PackLootTables.class) {
            if (poolsField == null && !poolsFailed) {
                try {
                    poolsField = net.minecraftforge.fml.relauncher.ReflectionHelper.findField(LootTable.class, "pools", "field_186466_c");
                } catch (RuntimeException e) {
                    poolsFailed = true;
                }
            }
        }
        if (poolsField == null) {
            return null;
        }
        try {
            return (List<LootPool>) poolsField.get(table);
        } catch (IllegalAccessException e) {
            return null;
        }
    }
}
