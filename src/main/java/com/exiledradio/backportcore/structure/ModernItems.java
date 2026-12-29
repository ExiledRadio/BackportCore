package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.catalog.Catalog;
import com.exiledradio.backportcore.creative.CreativePlacement;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.entity.EntityList;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Today's item names, as {@link ModernPalette} is for blocks: a loot table, recipe or trade read from a newer
 * game's files names {@code minecraft:cobweb}, {@code minecraft:red_dye} or {@code minecraft:short_grass}; this gives
 * 1.12.2's item and metadata ({@code web}, {@code dye:1}, {@code tallgrass:1}).
 *
 * <pre>{@code
 * ItemStack s = ModernItems.stack("minecraft:cobweb");   // 1.12.2's web, or EMPTY when 1.12.2 has none
 * ModernItems.map("minecraft:resin_clump", () -> new ItemStack(MyItems.RESIN_CLUMP));
 * }</pre>
 *
 * Resolution: a backport's own {@link #map} for the name, then the table of 1.12.2's renamed items (every item
 * whose name or metadata changed since, from Minecraft's data fixers: {@code structure/item_names.txt}, built by
 * {@code tools/flattening/items.py}), then the same name in the item registry. Items 1.12.2 never had and no
 * backport maps answer EMPTY. Ask from init or later (the registries must be filled).
 */
public final class ModernItems {

    private static final Map<String, Supplier<ItemStack>> MAPPED = new HashMap<String, Supplier<ItemStack>>();
    private static Map<String, Legacy> table;
    private static Map<String, String> reverse;

    private static final class Legacy {
        final ResourceLocation id;
        final int meta;

        Legacy(ResourceLocation id, int meta) {
            this.id = id;
            this.meta = meta;
        }
    }

    private ModernItems() {
    }

    /** Today's name to a backport's own item (the first mapping of a name wins). */
    public static synchronized void map(String modernName, Supplier<ItemStack> to) {
        String key = normalize(modernName);
        if (!MAPPED.containsKey(key)) {
            MAPPED.put(key, to);
        }
    }

    /** @return 1.12.2's stack for today's item name (count 1), or EMPTY when there is none */
    public static ItemStack stack(String modernName) {
        String key = normalize(modernName);
        Supplier<ItemStack> mapped;
        synchronized (ModernItems.class) {
            mapped = MAPPED.get(key);
        }
        if (mapped != null) {
            ItemStack s = mapped.get();
            if (s != null && !s.isEmpty()) {
                return s.copy();
            }
        }
        if (key.endsWith(EGG)) {
            return egg(key);
        }
        Legacy legacy = table().get(key);
        if (legacy != null) {
            Item item = registered(legacy.id);
            if (item != null) {
                return new ItemStack(item, 1, legacy.meta);
            }
            // The table's older name may be one 1.12.2 never had (oak_bark was a snapshot's): then it is a backport's.
        }
        Item item = registered(ResourceIds.of(key));
        if (item == null) {
            item = family(key);
        }
        if (item == null && "minecraft:turtle_scute".equals(key)) {
            // 1.20.5's name of 1.13's scute
            item = family("minecraft:scute");
        }
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static final String EGG = "_spawn_egg";

    /**
     * Today's spawn egg of a mob ({@code minecraft:dolphin_spawn_egg}): 1.12.2's one egg item with that mob in it, when
     * the mob is 1.12.2's or a family backport's and has an egg. Since 1.9.0.
     */
    private static ItemStack egg(String key) {
        for (ResourceLocation mob : EntityList.ENTITY_EGGS.keySet()) {
            String today = CreativePlacement.modernEggId(mob);
            if (today == null && Family.get(mob.getNamespace()) != null) {
                today = "minecraft:" + mob.getPath() + EGG;
            }
            if (key.equals(today)) {
                ItemStack s = new ItemStack(Items.SPAWN_EGG);
                ItemMonsterPlacer.applyEntityIdToItemStack(s, mob);
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * @return false only when {@code want} is a mob's spawn egg and {@code stack} is not an egg of that mob: 1.12.2's eggs
     * are one item, so whoever compares items and metadata asks this too. Since 1.9.0.
     */
    public static boolean sameEgg(ItemStack want, ItemStack stack) {
        if (want.getItem() != Items.SPAWN_EGG) {
            return true;
        }
        ResourceLocation mob = ItemMonsterPlacer.getNamedIdFrom(want);
        return mob == null || stack.getItem() == Items.SPAWN_EGG && mob.equals(ItemMonsterPlacer.getNamedIdFrom(stack));
    }

    /**
     * A family backport's own item under today's path, for a vanilla item 1.12.2 lacks that no backport maps:
     * {@code minecraft:trident} is Update Aquatic's {@code updateaquaticbackport:trident} (as SuppliedRecipes and
     * ModernPalette's family step find them). Since 1.9.0.
     */
    @Nullable
    private static Item family(String key) {
        if (!key.startsWith("minecraft:")) {
            return null;
        }
        String path = key.substring("minecraft:".length());
        for (Family.Member m : Family.MEMBERS) {
            if (!BackportCore.MOD_ID.equals(m.modid) && Loader.isModLoaded(m.modid)) {
                Item item = registered(new ResourceLocation(m.modid, path));
                if (item != null) {
                    return item;
                }
            }
        }
        return null;
    }

    /** @return 1.12.2's item for today's name (its metadata is {@link #stack}'s), or null */
    @Nullable
    public static Item item(String modernName) {
        ItemStack s = stack(modernName);
        return s.isEmpty() ? null : s.getItem();
    }

    /**
     * Today's name for a 1.12.2 item and metadata, the table read backwards: {@code wool:14} is {@code red_wool}. Only
     * items whose name or metadata changed are in it. Since 1.6.0.
     *
     * @param legacy {@code minecraft:wool}
     * @return today's name ({@code minecraft:red_wool}), or null when the table does not have that id and metadata
     */
    @Nullable
    static String modernName(String legacy, int meta) {
        Map<String, String> back;
        synchronized (ModernItems.class) {
            if (reverse == null) {
                Map<String, String> out = new HashMap<String, String>();
                for (Map.Entry<String, Legacy> e : table().entrySet()) {
                    String key = e.getValue().id + ":" + e.getValue().meta;
                    // The first today name wins, in the table's order (file order is kept by a LinkedHashMap).
                    if (!out.containsKey(key)) {
                        out.put(key, e.getKey());
                    }
                }
                reverse = out;
            }
            back = reverse;
        }
        return back.get(normalize(legacy) + ":" + meta);
    }

    /**
     * Today's name for a 1.12.2 item and metadata: the table read backwards, else a backport's mapping, else its
     * registry name. For the command engine's NBT views. Since 1.9.0.
     */
    public static String todayName(Item item, int meta) {
        ResourceLocation id = item.getRegistryName();
        String legacy = id == null ? "minecraft:air" : id.toString();
        String name = modernName(legacy, meta);
        if (name == null) {
            name = mappedName(item, meta);
        }
        if (name == null && id != null && id.getNamespace().endsWith("backport")) {
            // A family mod's item by the name it has in today's game: updateaquaticbackport:trident.
            String today = "minecraft:" + id.getPath();
            name = Catalog.item(today) == null ? null : today;
        }
        return name == null ? legacy : name;
    }

    /**
     * Today's name a backport maps to this item ({@link #map}), or null. The mappings are asked once. Since 1.6.0.
     */
    @Nullable
    static String mappedName(Item item, int meta) {
        Map<String, Supplier<ItemStack>> copy;
        synchronized (ModernItems.class) {
            copy = new TreeMap<String, Supplier<ItemStack>>(MAPPED);
        }
        for (Map.Entry<String, Supplier<ItemStack>> e : copy.entrySet()) {
            ItemStack s;
            try {
                s = e.getValue().get();
            } catch (RuntimeException ex) {
                continue;
            }
            if (s != null && !s.isEmpty() && s.getItem() == item && (s.getMetadata() == meta || !s.getHasSubtypes())) {
                return e.getKey();
            }
        }
        return null;
    }

    /** @return {id, meta} of the 1.12.2 item today's {@code modernName} was, or null when its name and metadata did not change */
    @Nullable
    static Object[] legacy(String modernName) {
        Legacy l = table().get(normalize(modernName));
        return l == null ? null : new Object[] {l.id.toString(), l.meta};
    }

    /** @return the table's size, for the self-tests */
    public static int tableSize() {
        return table().size();
    }

    static String normalize(String name) {
        String n = name.trim().toLowerCase(Locale.ROOT);
        return n.indexOf(':') < 0 ? "minecraft:" + n : n;
    }

    @Nullable
    private static Item registered(ResourceLocation id) {
        Item item = ForgeRegistries.ITEMS.getValue(id);
        return item == null || item == Items.AIR || !id.equals(item.getRegistryName()) ? null : item;
    }

    private static synchronized Map<String, Legacy> table() {
        if (table == null) {
            table = load();
        }
        return table;
    }

    private static Map<String, Legacy> load() {
        Map<String, Legacy> out = new LinkedHashMap<String, Legacy>();
        String path = "/assets/" + BackportCore.MOD_ID + "/structure/item_names.txt";
        InputStream in = ModernItems.class.getResourceAsStream(path);
        if (in == null) {
            BackportCore.LOGGER.error("Today's item names {} are missing from the jar; only unchanged names resolve.", path);
            return out;
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                String[] cells = line.split(" ");
                out.put("minecraft:" + cells[0], new Legacy(new ResourceLocation("minecraft", cells[1]), Integer.parseInt(cells[2])));
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Could not read today's item names {}.", path, e);
        }
        return out;
    }
}
