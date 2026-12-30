package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.catalog.At;
import com.exiledradio.backportcore.catalog.Catalog;
import com.exiledradio.backportcore.catalog.Entry;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.DataTags;
import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionType;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Today's data-driven tags on 1.12.2: {@code data/<ns>/tags/<registry>/<path>.json} with {@code values} and
 * {@code replace}, {@code #tag} references and {@code {"id": ..., "required": false}} entries, for blocks, items,
 * entity types, fluids and biomes.
 *
 * <pre>
 * BlockTag logs = Tags.block("minecraft:logs");   // keep it: the same object across reloads
 * if (logs.contains(world.getBlockState(pos))) { ... }
 * Tags.item("forge:ingots/iron").contains(stack);
 * </pre>
 *
 * Files are read from every mod jar and from the drop-in packs in {@code config/backportcore/structures/} (see
 * {@link DataPacks}); a tag is worked out on first use after each load. {@code /reload} and Core's data load at load
 * complete read everything again. Core ships today's vanilla tags with 1.12.2's ids (tools/tags).
 *
 * @since 1.6.0
 */
public final class Tags {

    static final Object LOCK = new Object();
    private static volatile int generation;

    private static final Map<TagRegistry, Map<String, Tag<?>>> HANDLES = new EnumMap<TagRegistry, Map<String, Tag<?>>>(TagRegistry.class);
    /** Entries code added: registry and tag id to entries. */
    private static final Map<String, List<TagEntry>> ADDED = new HashMap<String, List<TagEntry>>();
    private static Map<String, List<TagEntry>> oreDict;
    private static int oreDictGeneration = -1;
    private static boolean listening;

    private Tags() {
    }

    // ---- asking

    /** @param id {@code minecraft:logs} or {@code #minecraft:logs}; no namespace is {@code minecraft:} */
    public static BlockTag block(String id) {
        return (BlockTag) handle(TagRegistry.BLOCK, id);
    }

    public static ItemTag item(String id) {
        return (ItemTag) handle(TagRegistry.ITEM, id);
    }

    public static EntityTypeTag entityType(String id) {
        return (EntityTypeTag) handle(TagRegistry.ENTITY_TYPE, id);
    }

    public static FluidTag fluid(String id) {
        return (FluidTag) handle(TagRegistry.FLUID, id);
    }

    public static BiomeTag biome(String id) {
        return (BiomeTag) handle(TagRegistry.BIOME, id);
    }

    /** An enchantment tag ({@code minecraft:exclusive_set/armor}). Since 1.9.0. */
    public static EnchantmentTag enchantment(String id) {
        return (EnchantmentTag) handle(TagRegistry.ENCHANTMENT, id);
    }

    /** @return the tag handle of any registry, made on first ask */
    @SuppressWarnings("unchecked")
    public static <T> Tag<T> get(TagRegistry registry, String id) {
        return (Tag<T>) handle(registry, id);
    }

    private static Tag<?> handle(TagRegistry registry, String id) {
        String key = normalize(id);
        synchronized (HANDLES) {
            Map<String, Tag<?>> map = HANDLES.get(registry);
            if (map == null) {
                map = new HashMap<String, Tag<?>>();
                HANDLES.put(registry, map);
            }
            Tag<?> tag = map.get(key);
            if (tag == null) {
                ResourceLocation rl = location(key);
                switch (registry) {
                    case BLOCK: tag = new BlockTag(rl); break;
                    case ITEM: tag = new ItemTag(rl); break;
                    case ENTITY_TYPE: tag = new EntityTypeTag(rl); break;
                    case FLUID: tag = new FluidTag(rl); break;
                    case ENCHANTMENT: tag = new EnchantmentTag(rl); break;
                    default: tag = new BiomeTag(rl); break;
                }
                map.put(key, tag);
            }
            listen();
            return tag;
        }
    }

    /**
     * @return every tag id a file, code or the Ore Dictionary bridge has in this registry, sorted (reads the folders:
     * not for every tick)
     */
    public static Set<String> ids(TagRegistry registry) {
        Set<String> out = new TreeSet<String>();
        if (registry == TagRegistry.BIOME) {
            out.addAll(TagFiles.ids(registry.folders()));
            for (String t : BiomeLocate.tags()) {
                out.add(t.substring(1));
            }
            return out;
        }
        out.addAll(TagFiles.ids(registry.folders()));
        synchronized (LOCK) {
            String prefix = registry + " ";
            for (String key : ADDED.keySet()) {
                if (key.startsWith(prefix)) {
                    out.add(key.substring(prefix.length()));
                }
            }
            out.addAll(OreDictTags.ids(oreDict(), registry));
        }
        return out;
    }

    // ---- adding from code

    /**
     * Adds entries to a tag from code, as if a jar's file had them (before the files: a file with
     * {@code "replace": true} drops them). Entries are written as in a file ({@code "mymod:log@2"},
     * {@code "#minecraft:logs"}) and are optional. A biome entry goes to {@link BiomeLocate#tag}.
     */
    public static void add(TagRegistry registry, String tag, String... entries) {
        String id = normalize(tag);
        if (registry == TagRegistry.BIOME) {
            BiomeLocate.tag(id, entries);
            DataTags.clear();
            return;
        }
        synchronized (LOCK) {
            String key = registry + " " + id;
            List<TagEntry> list = ADDED.get(key);
            if (list == null) {
                list = new ArrayList<TagEntry>();
                ADDED.put(key, list);
            }
            for (String e : entries) {
                list.add(TagEntry.parse(e, false, "code"));
            }
            invalidate();
        }
    }

    // ---- loading

    /** @return the load number; every tag is worked out again once it changes */
    public static int generation() {
        return generation;
    }

    /** Drops every tag's contents, so each is worked out again on its next use. Files are not read again. */
    public static void invalidate() {
        synchronized (LOCK) {
            generation++;
        }
    }

    /** Reads the drop-in packs and every tag again: what {@code /reload} does. */
    public static void reload() {
        DataPacks.scanDropIns();
        DataTags.clear();
    }

    /** The tag files may have changed (Core's data load, {@link #reload}): list them again, and drop every tag. */
    public static void filesChanged() {
        TagFiles.forget();
        invalidate();
    }

    /**
     * Load complete: works out every tag once, so a missing entry is in the log at startup, not at first use, and
     * names how many loaded.
     */
    public static void loadComplete() {
        long start = System.nanoTime();
        filesChanged();
        StringBuilder counts = new StringBuilder();
        Map<String, Integer> partial = new TreeMap<String, Integer>();
        Set<String> missing = new TreeSet<String>();
        int failed = 0;
        for (TagRegistry registry : TagRegistry.values()) {
            Set<String> ids = ids(registry);
            for (String id : ids) {
                Tag<?> tag = get(registry, id);
                if (tag.failed()) {
                    failed++;
                    String ns = tag.id().getNamespace();
                    partial.put(ns, partial.containsKey(ns) ? partial.get(ns) + 1 : 1);
                    for (String m : tag.missing()) {
                        int paren = m.indexOf(" (");
                        missing.add(paren < 0 ? m : m.substring(0, paren));
                    }
                }
            }
            counts.append(counts.length() == 0 ? "" : ", ").append(ids.size()).append(' ').append(registry);
        }
        BackportCore.LOGGER.info("Tags: {} ({} ms).", counts, (System.nanoTime() - start) / 1000000L);
        if (failed > 0) {
            // Mostly tags written for a newer game (a port's data folder): one line, not one error per tag. debug.log
            // names each tag and file.
            BackportCore.LOGGER.warn("Tags: {} keep only the entries this game has ({}); missing: {}.", failed, partial,
                    missing);
        }
    }

    /** Code's and the Ore Dictionary's entries for one tag. Under {@link #LOCK}. */
    static List<TagEntry> base(TagRegistry registry, String id) {
        String key = registry + " " + id;
        List<TagEntry> out = new ArrayList<TagEntry>();
        List<TagEntry> added = ADDED.get(key);
        if (added != null) {
            out.addAll(added);
        }
        List<TagEntry> ore = oreDict().get(key);
        if (ore != null) {
            out.addAll(ore);
        }
        return out;
    }

    private static Map<String, List<TagEntry>> oreDict() {
        if (!CoreConfig.tags.oreDictionaryTags) {
            return Collections.emptyMap();
        }
        if (oreDict == null || oreDictGeneration != generation) {
            oreDict = OreDictTags.build();
            oreDictGeneration = generation;
        }
        return oreDict;
    }

    /**
     * @return today's name of a data pack entry's vanilla block or item ({@code minecraft:grass} in a 1.20 pack is
     *         {@code minecraft:short_grass}); null for a jar's or code's entry, an entry with @ or [ ], or an id the
     *         catalog does not know at the pack's release (a mod's)
     */
    @Nullable
    static String todayName(TagEntry entry, boolean block) {
        if (!entry.modern()) {
            return null;
        }
        At at = Catalog.at(entry.format);
        Entry e = block ? at.block(entry.id) : at.item(entry.id);
        return e == null ? null : e.id;
    }

    /**
     * {@code namespace:path} as a ResourceLocation. 1.12.2's one-string constructor drops a one-letter namespace
     * ({@code c:ingots/iron} became {@code minecraft:ingots/iron}), so this splits it itself.
     */
    static ResourceLocation location(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? new ResourceLocation("minecraft", id) : new ResourceLocation(id.substring(0, colon), id.substring(colon + 1));
    }

    /**
     * A backport's own copy of a {@code minecraft:} name 1.12.2 lacks ({@code minecraft:cod} is Update Aquatic's
     * {@code updateaquaticbackport:cod}): the newest family mod that has the path, then Core. Since 1.7.1.
     */
    @Nullable
    static <V extends IForgeRegistryEntry<V>> V family(
            IForgeRegistry<V> registry, String id) {
        String path = location(id).getPath();
        List<Family.Member> members = Family.MEMBERS;
        for (int i = members.size() - 1; i >= 0; i--) {
            ResourceLocation rl = new ResourceLocation(members.get(i).modid, path);
            if (registry.containsKey(rl)) {
                return registry.getValue(rl);
            }
        }
        ResourceLocation core = new ResourceLocation("backportcore", path);
        return registry.containsKey(core) ? registry.getValue(core) : null;
    }

    /**
     * @return 1.12.2's stack for today's item id, as an item tag reads it: {@link ModernItems}, the item of the block
     *         state it became, or a family mod's or Core's item of that path; EMPTY when nothing has it. Since 1.8.0.
     */
    public static ItemStack modernStack(String todayId) {
        String id = normalize(todayId);
        ItemStack stack = ModernItems.stack(id);
        if (!stack.isEmpty()) {
            return stack;
        }
        for (IBlockState state : ModernPalette.legacyStates(id)) {
            Item item = Item.getItemFromBlock(state.getBlock());
            if (item != Items.AIR) {
                return new ItemStack(item, 1, state.getBlock().damageDropped(state));
            }
        }
        Item own = family(ForgeRegistries.ITEMS, id);
        return own == null ? ItemStack.EMPTY : new ItemStack(own);
    }

    /** @return a family mod's or Core's enchantment for today's id 1.12.2 lacks ({@code minecraft:swift_sneak}), or null. Since 1.8.0. */
    @Nullable
    public static Enchantment familyEnchantment(String todayId) {
        return family(ForgeRegistries.ENCHANTMENTS, normalize(todayId));
    }

    /** @return a family mod's or Core's potion for today's id 1.12.2 lacks ({@code minecraft:infested}), or null. Since 1.8.0. */
    @Nullable
    public static PotionType familyPotion(String todayId) {
        return family(ForgeRegistries.POTION_TYPES, normalize(todayId));
    }

    static String normalize(String id) {
        String s = id.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("#")) {
            s = s.substring(1);
        }
        return ResourceIds.full(s);
    }

    private static void listen() {
        if (!listening) {
            listening = true;
            MinecraftForge.EVENT_BUS.register(new Tags.OreListener());
        }
    }

    /** A name added to the Ore Dictionary after a tag was worked out. */
    public static final class OreListener {
        @SubscribeEvent
        public void onOre(OreDictionary.OreRegisterEvent event) {
            if (CoreConfig.tags.oreDictionaryTags) {
                invalidate();
            }
        }
    }
}
