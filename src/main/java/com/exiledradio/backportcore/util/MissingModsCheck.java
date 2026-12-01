package com.exiledradio.backportcore.util;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.registries.IForgeRegistryEntry;
import org.apache.logging.log4j.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A world saved with a mod that is gone (or a mod that renamed its blocks) asks "missing blocks/items" when it loads,
 * and loading anyway deletes those blocks. This names the mods, with how many of each, in one line per registry.
 * Listens last: an entry another handler remapped (Core's supplied blocks, a backport's renames) is not missing.
 */
public final class MissingModsCheck {

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void blocks(RegistryEvent.MissingMappings<Block> event) {
        report("blocks", event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void items(RegistryEvent.MissingMappings<Item> event) {
        report("items", event);
    }

    private static <T extends IForgeRegistryEntry<T>> void report(String kind, RegistryEvent.MissingMappings<T> event) {
        BackportCheck.run("missing " + kind, () -> {
            Map<String, Integer> byMod = new TreeMap<String, Integer>();
            for (RegistryEvent.MissingMappings.Mapping<T> m : event.getAllMappings()) {
                if (m.getAction() == RegistryEvent.MissingMappings.Action.DEFAULT) {
                    byMod.merge(m.key.getNamespace(), 1, Integer::sum);
                }
            }
            if (byMod.isEmpty()) {
                return;
            }
            List<String> gone = new ArrayList<String>();
            List<String> renamed = new ArrayList<String>();
            for (Map.Entry<String, Integer> e : byMod.entrySet()) {
                if (Loader.isModLoaded(e.getKey())) {
                    renamed.add(ModOwner.ofMod(e.getKey()) + " (" + e.getValue() + ")");
                } else {
                    gone.add(e.getKey() + " (" + e.getValue() + ")");
                }
            }
            StringBuilder line = new StringBuilder("this world has " + kind + " from mods that are not installed: ");
            line.append(gone.isEmpty() ? "none" : String.join(", ", gone));
            if (!renamed.isEmpty()) {
                line.append("; and ").append(kind).append(" that installed mods no longer have (renamed or removed in an "
                        + "update): ").append(String.join(", ", renamed));
            }
            line.append(". Put those mods (or their old versions) back to keep them; loading the world anyway deletes those ")
                    .append(kind).append('.');
            // The same world can load again (another save, a rejoin): its key keeps it to once per set.
            BackportCheck.log(Level.WARN, "missing:" + kind, line.toString());
        });
    }
}
