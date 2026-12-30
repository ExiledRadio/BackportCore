package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.structure.DataPacks;

import com.exiledradio.backportcore.datapack.WorldPackSync;
import com.exiledradio.backportcore.structure.WorldFiles;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Data packs' item tags into the Ore Dictionary (config {@code tags.packTagsToOreDictionary}): the other way from
 * {@link OreDictTags}, so recipes of 1.12.2 mods that ask for an ore name take what a pack adds to today's tag.
 * {@code #c:ingots/silver} and {@code #forge:ingots/silver} give {@code ingotSilver}, {@code #c:stones} gives
 * {@code stone}, {@code #minecraft:planks} gives {@code plankWood}, and {@code #ore:<name>} gives the ore name it was
 * made from. A tag only a mod jar has is left alone; only the tag's members the name lacks are added. In post-init,
 * after every mod's ore names; again when a world opens whose packs differ (its own packs, its own choice of drop-in
 * ones) and on its {@code /reload}; and as at startup again once it closes. A client of a server with Core holds the
 * server's names ({@link WorldPackSync} part {@code ores}).
 *
 * @since 1.9.0
 */
public final class PackTagOres {

    /** For the report and the self-test: ore name to how many stacks went in. */
    public static final Map<String, Integer> ADDED = new LinkedHashMap<String, Integer>();
    /** The stacks that went in, by ore name: what {@link #undo} takes out. */
    private static final Map<String, List<ItemStack>> IN = new LinkedHashMap<String, List<ItemStack>>();
    /** {@link #IN} as startup left it. */
    private static Map<String, List<ItemStack>> startup = new LinkedHashMap<String, List<ItemStack>>();

    /** Today's vanilla item tags to the ore names Forge gives 1.12.2's same items. */
    private static final String[][] VANILLA = {
            {"minecraft:planks", "plankWood"},
            {"minecraft:logs", "logWood"},
            {"minecraft:wooden_slabs", "slabWood"},
            {"minecraft:wooden_stairs", "stairWood"},
            {"minecraft:saplings", "treeSapling"},
            {"minecraft:leaves", "treeLeaves"},
            {"minecraft:wool", "wool"},
            {"minecraft:sand", "sand"},
    };

    private PackTagOres() {
    }

    /** Post-init. */
    public static void postInit() {
        load();
        startup = copy(IN);
    }

    /** The packs in force changed (a world opened, {@code /reload}): the names again from their tags. Since 1.9.0. */
    public static synchronized void load() {
        Map<String, List<ItemStack>> before = copy(IN);
        boolean undone = undo();
        add();
        if (undone || !IN.isEmpty()) {
            changed(before);
        }
    }

    /** The world closed, or the client left its server: what startup added, and nothing else. */
    public static synchronized void restore() {
        put(startup);
    }

    private static synchronized void put(Map<String, List<ItemStack>> names) {
        if (same(names, IN)) {
            return;
        }
        Map<String, List<ItemStack>> before = copy(IN);
        undo();
        ADDED.clear();
        for (Map.Entry<String, List<ItemStack>> e : names.entrySet()) {
            for (ItemStack s : e.getValue()) {
                register(e.getKey(), s);
            }
        }
        changed(before);
    }

    private static void register(String ore, ItemStack s) {
        if (contains(OreDictionary.getOres(ore, false), s)) {
            return; // in from somewhere else: not ours to take out
        }
        ItemStack in = s.copy();
        OreDictionary.registerOre(ore, in);
        List<ItemStack> list = IN.get(ore);
        if (list == null) {
            list = new ArrayList<ItemStack>();
            IN.put(ore, list);
        }
        list.add(in);
        ADDED.put(ore, list.size());
    }

    /** Takes out every stack this class added. The Ore Dictionary has no way to: its own lists are changed. */
    @SuppressWarnings("unchecked")
    private static boolean undo() {
        if (IN.isEmpty()) {
            return false;
        }
        List<? extends List<ItemStack>> all;
        try {
            Field f = OreDictionary.class.getDeclaredField("idToStack");
            f.setAccessible(true);
            all = (List<? extends List<ItemStack>>) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            BackportCore.LOGGER.error("The Ore Dictionary's lists cannot be changed; what data pack tags added stays in.", e);
            return false;
        }
        for (Map.Entry<String, List<ItemStack>> e : IN.entrySet()) {
            List<ItemStack> list = all.get(OreDictionary.getOreID(e.getKey()));
            for (ItemStack gone : e.getValue()) {
                for (int i = list.size() - 1; i >= 0; i--) {
                    // The list holds the registered stack itself or Forge's copy of it.
                    if (ItemStack.areItemStacksEqual(list.get(i), gone)) {
                        list.remove(i);
                        break;
                    }
                }
            }
        }
        IN.clear();
        OreDictionary.rebakeMap();
        Tags.invalidate();
        return true;
    }

    private static void changed(Map<String, List<ItemStack>> before) {
        if (!same(before, IN)) {
            // Ore ingredients keep the stacks they listed.
            Ingredient.invalidateAll();
            Tags.invalidate();
        }
    }

    private static Map<String, List<ItemStack>> copy(Map<String, List<ItemStack>> m) {
        Map<String, List<ItemStack>> out = new LinkedHashMap<String, List<ItemStack>>();
        for (Map.Entry<String, List<ItemStack>> e : m.entrySet()) {
            out.put(e.getKey(), new ArrayList<ItemStack>(e.getValue()));
        }
        return out;
    }

    private static boolean same(Map<String, List<ItemStack>> a, Map<String, List<ItemStack>> b) {
        if (!a.keySet().equals(b.keySet())) {
            return false;
        }
        for (Map.Entry<String, List<ItemStack>> e : a.entrySet()) {
            List<ItemStack> x = e.getValue();
            List<ItemStack> y = b.get(e.getKey());
            if (x.size() != y.size()) {
                return false;
            }
            for (int i = 0; i < x.size(); i++) {
                if (!ItemStack.areItemStacksEqual(x.get(i), y.get(i))) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---- sync

    /** Core's pre-init: the part of {@link WorldPackSync}'s packet. */
    public static void init() {
        WorldPackSync.register("ores", new WorldPackSync.Part() {
            @Override
            public NBTTagCompound write() {
                return PackTagOres.write();
            }

            @Override
            public void read(NBTTagCompound tag) {
                PackTagOres.read(tag);
            }

            @Override
            public void clear() {
                if (!WorldFiles.open()) {
                    restore();
                }
            }
        });
    }

    static synchronized NBTTagCompound write() {
        NBTTagCompound out = new NBTTagCompound();
        for (Map.Entry<String, List<ItemStack>> e : IN.entrySet()) {
            NBTTagList list = new NBTTagList();
            for (ItemStack s : e.getValue()) {
                list.appendTag(s.writeToNBT(new NBTTagCompound()));
            }
            out.setTag(e.getKey(), list);
        }
        return out;
    }

    static void read(NBTTagCompound tag) {
        Map<String, List<ItemStack>> names = new LinkedHashMap<String, List<ItemStack>>();
        for (String ore : tag.getKeySet()) {
            NBTTagList list = tag.getTagList(ore, 10);
            List<ItemStack> stacks = new ArrayList<ItemStack>();
            for (int i = 0; i < list.tagCount(); i++) {
                ItemStack s = new ItemStack(list.getCompoundTagAt(i));
                if (!s.isEmpty()) {
                    stacks.add(s);
                }
            }
            if (!stacks.isEmpty()) {
                names.put(ore, stacks);
            }
        }
        put(names);
    }

    private static void add() {
        ADDED.clear();
        if (!CoreConfig.tags.packTagsToOreDictionary || !PackRepository.active()) {
            return;
        }
        for (String id : TagFiles.ids(TagRegistry.ITEM.folders())) {
            String ore = oreName(id);
            if (ore == null || !fromPack(id)) {
                continue;
            }
            for (ItemStack s : Tags.item(id).stacks()) {
                register(ore, s);
            }
        }
        if (!ADDED.isEmpty()) {
            BackportCore.LOGGER.info("Data pack tags gave {} Ore Dictionary names their members: {}.", ADDED.size(), ADDED);
        }
    }

    /** @return true if a data pack (not a mod jar) has a file for the tag */
    private static boolean fromPack(String id) {
        for (String folder : TagRegistry.ITEM.folders()) {
            for (DataPacks.Sourced s : DataPacks.jsonAllSourced(TagFiles.path(folder, id))) {
                if (s.format != null) {
                    return true;
                }
            }
            if (TagFiles.world().containsKey(TagFiles.path(folder, id))) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(List<ItemStack> have, ItemStack s) {
        for (ItemStack h : have) {
            if (h.getItem() == s.getItem() && (h.getMetadata() == OreDictionary.WILDCARD_VALUE || h.getMetadata() == s.getMetadata())) {
                return true;
            }
        }
        return false;
    }

    /** @return the Ore Dictionary name a tag id stands for, or null */
    @Nullable
    static String oreName(String id) {
        for (String[] v : VANILLA) {
            if (v[0].equals(id)) {
                return v[1];
            }
        }
        int colon = id.indexOf(':');
        String ns = id.substring(0, colon);
        String path = id.substring(colon + 1);
        if ("ore".equals(ns)) {
            for (String name : OreDictionary.getOreNames()) {
                if (name.toLowerCase(Locale.ROOT).equals(path)) {
                    return name;
                }
            }
            return null;
        }
        if (!"c".equals(ns) && !"forge".equals(ns)) {
            return null;
        }
        boolean forge = "forge".equals(ns);
        for (String[] row : OreDictTags.NAMES) {
            if (row[forge ? 1 : 2].equals(path)) {
                return row[0];
            }
        }
        int slash = path.indexOf('/');
        if (slash <= 0 || path.indexOf('/', slash + 1) >= 0) {
            return null;
        }
        String group = path.substring(0, slash);
        String material = path.substring(slash + 1);
        for (String[] row : OreDictTags.PREFIXES) {
            if (row[forge ? 1 : 2].equals(group) && !"stick".equals(row[0])) {
                return row[0] + camel(material);
            }
        }
        return null;
    }

    /** {@code light_blue} to {@code LightBlue}. */
    static String camel(String snake) {
        StringBuilder sb = new StringBuilder();
        for (String part : snake.split("_")) {
            if (!part.isEmpty()) {
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return sb.toString();
    }
}
