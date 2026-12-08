package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.structure.DataPacks;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Data packs' item tags into the Ore Dictionary (config {@code tags.packTagsToOreDictionary}): the other way from
 * {@link OreDictTags}, so recipes of 1.12.2 mods that ask for an ore name take what a pack adds to today's tag.
 * {@code #c:ingots/silver} and {@code #forge:ingots/silver} give {@code ingotSilver}, {@code #c:stones} gives
 * {@code stone}, {@code #minecraft:planks} gives {@code plankWood}, and {@code #ore:<name>} gives the ore name it was
 * made from. A tag only a mod jar has is left alone; only the tag's members the name lacks are added. Once, in
 * post-init, after every mod's ore names.
 *
 * @since 1.9.0
 */
public final class PackTagOres {

    /** For the report and the self-test: ore name to how many stacks went in. */
    public static final Map<String, Integer> ADDED = new LinkedHashMap<String, Integer>();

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
        ADDED.clear();
        if (!CoreConfig.tags.packTagsToOreDictionary || !PackRepository.active()) {
            return;
        }
        for (String id : TagFiles.ids(TagRegistry.ITEM.folders())) {
            String ore = oreName(id);
            if (ore == null || !fromPack(id)) {
                continue;
            }
            List<ItemStack> have = OreDictionary.getOres(ore, false);
            int added = 0;
            for (ItemStack s : Tags.item(id).stacks()) {
                if (!contains(have, s)) {
                    OreDictionary.registerOre(ore, s.copy());
                    added++;
                }
            }
            if (added > 0) {
                ADDED.put(ore, added);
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
