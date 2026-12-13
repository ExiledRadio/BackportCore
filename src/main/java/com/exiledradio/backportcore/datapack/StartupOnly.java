package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.enchantment.DataEnchantment;
import com.exiledradio.backportcore.enchantment.ModernEnchantments;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.structure.ModernBlockScan;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.supply.SuppliedTable;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.enchantment.Enchantment;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/**
 * What of a pack this game takes only at startup, from the drop-in folder ({@code config/backportcore/datapacks/}):
 * new enchantments, the registries both sides need before a world exists (paintings, armor trims, banner patterns,
 * mob variants, songs), blasting, smoking, campfire, stonecutting and smithing recipes, loot modifiers, and the modern
 * blocks Core supplies for the pack's structures. A world's own pack cannot bring these; a drop-in pack a world turns
 * off leaves them in the game. Everything else follows the world.
 *
 * @since 1.9.0
 */
public final class StartupOnly {

    private StartupOnly() {
    }

    /**
     * Reads the pack's files (a big pack takes a while: not on the client thread).
     *
     * @return the files concerned ({@code ns:enchantment/x}) and blocks ({@code minecraft:copper_bulb}), sorted
     */
    public static List<String> of(PackRepository.Pack pack) {
        boolean world = pack.source == PackRepository.Source.WORLD;
        List<String> dirs = new ArrayList<String>();
        dirs.add("");
        for (PackMeta.Overlay o : pack.overlays()) {
            dirs.add(o.directory + "/");
        }
        TreeSet<String> out = new TreeSet<String>();
        for (String file : pack.files()) {
            for (String dir : dirs) {
                if (!file.startsWith(dir + "data/")) {
                    continue;
                }
                String path = file.substring(dir.length() + 5);
                int slash = path.indexOf('/');
                if (slash > 0) {
                    try {
                        check(pack, world, file, path.substring(0, slash), path.substring(slash + 1), out);
                    } catch (IOException | RuntimeException e) {
                        BackportCore.LOGGER.debug("Data pack {}: {} not read: {}", pack.id, file, e.toString());
                    }
                }
            }
        }
        return Collections.unmodifiableList(new ArrayList<String>(out));
    }

    private static void check(PackRepository.Pack pack, boolean world, String file, String ns, String rest, TreeSet<String> out)
            throws IOException {
        String name = ns + ":" + (rest.lastIndexOf('.') > rest.lastIndexOf('/') ? rest.substring(0, rest.lastIndexOf('.')) : rest);
        if (rest.startsWith("enchantment/") && rest.endsWith(".json")) {
            Enchantment e = ModernEnchantments.resolve(ns + ":" + name.substring(name.indexOf('/') + 1));
            if (world ? e == null : e instanceof DataEnchantment) {
                out.add(name);
            }
            return;
        }
        if ((rest.startsWith("recipe/") || rest.startsWith("recipes/")) && rest.endsWith(".json")) {
            try (InputStream in = pack.open(file)) {
                JsonElement json = in == null ? null : new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8));
                if (json != null && json.isJsonObject()) {
                    switch (ModernLoot.name(ModernLoot.string(json.getAsJsonObject(), "type", ""))) {
                        case "blasting":
                        case "smoking":
                        case "campfire_cooking":
                        case "stonecutting":
                        case "smithing":
                        case "smithing_transform":
                            out.add(name);
                            break;
                        default:
                            break;
                    }
                }
            }
            return;
        }
        if (world && (rest.endsWith(".nbt") && (rest.startsWith("structure/") || rest.startsWith("structures/"))
                || rest.startsWith("worldgen/processor_list/") || rest.startsWith("worldgen/template_pool/"))) {
            try (InputStream in = pack.open(file)) {
                if (in != null) {
                    for (String block : ModernBlockScan.names(file, in)) {
                        if (block.startsWith("minecraft:") && SuppliedTable.rows().containsKey(block.substring(10))) {
                            String via = ModernPalette.resolveUpToDate(block, Collections.<String, String>emptyMap()).via;
                            if (via == null || via.startsWith("stand-in")) {
                                out.add(block);
                            }
                        }
                    }
                }
            }
            return;
        }
        if (PackReport.startupOnly(rest)) {
            out.add(name);
        }
    }
}
