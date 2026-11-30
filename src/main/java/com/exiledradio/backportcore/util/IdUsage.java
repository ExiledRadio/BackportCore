package com.exiledradio.backportcore.util;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.apache.logging.log4j.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 1.12.2 has room for 4,096 block ids (and 32,000 item ids). Past that Forge stops at startup with "Invalid id 4096 -
 * maximum id range exceeded", and the backports add many blocks. At load complete this logs how many are used and
 * which mods use the most: a warning from 90%, an info line below. JEID or REID lift the block limit.
 * {@code -Dbackportcore.check.blocklimit=N} pretends the limit is N (for testing the warning).
 */
public final class IdUsage {

    static final int BLOCK_LIMIT = 4096;
    static final int ITEM_LIMIT = 32000;

    private IdUsage() {
    }

    public static void check() {
        BackportCheck.run("block ids", () -> {
            boolean lifted = Loader.isModLoaded("jeid") || Loader.isModLoaded("reid");
            int limit = Integer.getInteger("backportcore.check.blocklimit", BLOCK_LIMIT);
            int blocks = ForgeRegistries.BLOCKS.getKeys().size();
            int items = ForgeRegistries.ITEMS.getKeys().size();
            int percent = blocks * 100 / limit;
            String line = "block ids used: " + blocks + " of " + limit + " (" + percent + "%), item ids " + items + " of "
                    + ITEM_LIMIT + ". Most blocks: " + topBlocks(5) + ".";
            if (lifted) {
                BackportCheck.log(Level.INFO, "ids", line + " " + (Loader.isModLoaded("jeid") ? "JEID" : "REID")
                        + " is installed, so the 4096 limit does not apply.");
            } else if (percent >= 90) {
                BackportCheck.log(Level.WARN, "ids", line + " Near the limit: install JEID (or REID) to lift it, or "
                        + "remove a mod with many blocks.");
            } else {
                BackportCheck.log(Level.INFO, "ids", line + " Nothing to do.");
            }
        });
    }

    /** "modid (mod id, Name version, jar) 312, ..." for the mods with the most blocks. Used by CrashCheck too. */
    static String topBlocks(int n) {
        Map<String, Integer> counts = new HashMap<String, Integer>();
        for (ResourceLocation key : ForgeRegistries.BLOCKS.getKeys()) {
            counts.merge(key.getNamespace(), 1, Integer::sum);
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<Map.Entry<String, Integer>>(counts.entrySet());
        Collections.sort(sorted, (a, b) -> b.getValue() - a.getValue());
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.min(n, sorted.size()); i++) {
            if (i > 0) {
                out.append(", ");
            }
            Map.Entry<String, Integer> e = sorted.get(i);
            out.append(e.getValue()).append(" from ").append(ModOwner.ofMod(e.getKey()));
        }
        return out.toString();
    }
}
