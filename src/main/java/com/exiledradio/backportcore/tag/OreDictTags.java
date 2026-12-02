package com.exiledradio.backportcore.tag;

import net.minecraft.block.Block;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Ore Dictionary as tags (config {@code tags.oreDictionaryTags}), for item tags and, where the stack is a block's,
 * block tags:
 *
 * <ul>
 *     <li>{@code #ore:<name>}: one Ore Dictionary name as it is, lower case ({@code #ore:ingotiron}).</li>
 *     <li>{@code #forge:<group>/<material>} and {@code #c:<group>/<material>}: the names today's conventions have
 *     ({@code ingotIron} is {@code #forge:ingots/iron} and {@code #c:ingots/iron}), and the whole group
 *     ({@code #forge:ingots}).</li>
 * </ul>
 *
 * These come before every tag file, so a file with {@code "replace": true} takes their place.
 *
 * @since 1.6.0
 */
public final class OreDictTags {

    /** Ore Dictionary prefix to today's group: forge's, then the common (c:) convention's. */
    private static final String[][] PREFIXES = {
            {"ore", "ores", "ores"},
            {"ingot", "ingots", "ingots"},
            {"nugget", "nuggets", "nuggets"},
            {"dust", "dusts", "dusts"},
            {"gem", "gems", "gems"},
            {"block", "storage_blocks", "storage_blocks"},
            {"plate", "plates", "plates"},
            {"gear", "gears", "gears"},
            {"rod", "rods", "rods"},
            {"stick", "rods", "rods"},
            {"dye", "dyes", "dyes"},
            {"crop", "crops", "crops"},
            {"seed", "seeds", "seeds"},
            {"raw", "raw_materials", "raw_materials"},
    };

    /** Whole names: forge's tag, then c:'s. */
    private static final String[][] NAMES = {
            {"stone", "stone", "stones"},
            {"cobblestone", "cobblestone", "cobblestones"},
            {"sand", "sand", "sands"},
            {"sandstone", "sandstone", "sandstone_blocks"},
            {"gravel", "gravel", "gravels"},
            {"netherrack", "netherrack", "netherracks"},
            {"obsidian", "obsidian", "obsidians"},
            {"glass", "glass", "glass_blocks"},
            {"paneGlass", "glass_panes", "glass_panes"},
            {"string", "string", "strings"},
            {"leather", "leather", "leathers"},
            {"feather", "feathers", "feathers"},
            {"gunpowder", "gunpowder", "gunpowders"},
            {"slimeball", "slimeballs", "slime_balls"},
            {"enderpearl", "ender_pearls", "ender_pearls"},
            {"bone", "bones", "bones"},
            {"egg", "eggs", "eggs"},
            {"chest", "chests", "chests"},
            {"chestWood", "chests/wooden", "chests/wooden"},
            {"stickWood", "rods/wooden", "rods/wooden"},
            {"record", "music_discs", "music_discs"},
            {"workbench", "workbench", "player_workstations/crafting_tables"},
            {"blockGlass", "glass", "glass_blocks"},
    };

    private static final Pattern CAMEL = Pattern.compile("([a-z0-9])([A-Z])");

    private OreDictTags() {
    }

    /** @return registry and tag id ({@code item #forge:ingots/iron}) to its entries */
    static Map<String, List<TagEntry>> build() {
        Map<String, List<TagEntry>> out = new HashMap<String, List<TagEntry>>();
        for (String name : OreDictionary.getOreNames()) {
            List<ItemStack> stacks = OreDictionary.getOres(name, false);
            if (stacks.isEmpty()) {
                continue;
            }
            List<String> tags = new ArrayList<String>();
            tags.add("ore:" + name.toLowerCase(Locale.ROOT));
            tags.addAll(conventional(name));
            for (ItemStack stack : stacks) {
                if (stack.isEmpty() || stack.getItem().getRegistryName() == null) {
                    continue;
                }
                int meta = stack.getMetadata() == OreDictionary.WILDCARD_VALUE ? TagEntry.ANY : stack.getMetadata();
                String source = "Ore Dictionary " + name;
                TagEntry item = TagEntry.parse(stack.getItem().getRegistryName() + (meta == TagEntry.ANY ? "" : "@" + meta),
                        false, source);
                TagEntry block = null;
                if (stack.getItem() instanceof ItemBlock) {
                    Block b = ((ItemBlock) stack.getItem()).getBlock();
                    if (b.getRegistryName() != null) {
                        int bm = meta == TagEntry.ANY ? TagEntry.ANY : stack.getItem().getMetadata(meta);
                        block = bm >= 0 && bm < 16 || bm == TagEntry.ANY
                                ? TagEntry.parse(b.getRegistryName() + (bm == TagEntry.ANY ? "" : "@" + bm), false, source)
                                : null;
                    }
                }
                for (String tag : tags) {
                    put(out, TagRegistry.ITEM, tag, item);
                    if (block != null) {
                        put(out, TagRegistry.BLOCK, tag, block);
                    }
                }
            }
        }
        return out;
    }

    /** {@code ingotIron} to {@code forge:ingots/iron}, {@code forge:ingots}, {@code c:ingots/iron}, {@code c:ingots}. */
    static List<String> conventional(String name) {
        List<String> out = new ArrayList<String>();
        for (String[] row : NAMES) {
            if (row[0].equals(name)) {
                out.add("forge:" + row[1]);
                out.add("c:" + row[2]);
                return out;
            }
        }
        for (String[] row : PREFIXES) {
            String p = row[0];
            if (name.length() > p.length() && name.startsWith(p) && Character.isUpperCase(name.charAt(p.length()))) {
                String material = snake(name.substring(p.length()));
                out.add("forge:" + row[1] + "/" + material);
                out.add("forge:" + row[1]);
                out.add("c:" + row[2] + "/" + material);
                out.add("c:" + row[2]);
                return out;
            }
        }
        return out;
    }

    /** {@code LightBlue} to {@code light_blue}. */
    static String snake(String camel) {
        Matcher m = CAMEL.matcher(camel);
        return m.replaceAll("$1_$2").toLowerCase(Locale.ROOT);
    }

    private static void put(Map<String, List<TagEntry>> out, TagRegistry registry, String tag, TagEntry entry) {
        String key = registry + " " + tag;
        List<TagEntry> list = out.get(key);
        if (list == null) {
            list = new ArrayList<TagEntry>();
            out.put(key, list);
        }
        list.add(entry);
    }

    /** @return every tag id the bridge makes for this registry */
    static List<String> ids(Map<String, List<TagEntry>> built, TagRegistry registry) {
        List<String> out = new ArrayList<String>();
        String prefix = registry + " ";
        for (String key : new LinkedHashMap<String, List<TagEntry>>(built).keySet()) {
            if (key.startsWith(prefix)) {
                out.add(key.substring(prefix.length()));
            }
        }
        return out;
    }
}
