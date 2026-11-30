package com.exiledradio.backportcore.util;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryEntry;
import org.apache.logging.log4j.Level;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Mods can replace a vanilla block, item or entity under its own id (Forge's registry override). The backports build
 * on vanilla's (the spawner, chests, the furnace, pistons, villagers and so on), so a replaced one can act differently
 * with them. At load complete this logs one line per mod that replaced any, naming them. The backports' own
 * replacements are left out. Information, not an error.
 */
public final class VanillaReplacements {

    private VanillaReplacements() {
    }

    public static void check() {
        BackportCheck.run("replaced vanilla entries", () -> {
            Map<String, Map<String, List<String>>> byMod = new TreeMap<String, Map<String, List<String>>>();
            collect(byMod, "blocks", ForgeRegistries.BLOCKS, Object::getClass);
            collect(byMod, "items", ForgeRegistries.ITEMS, Object::getClass);
            collect(byMod, "entities", ForgeRegistries.ENTITIES, (EntityEntry e) -> e.getEntityClass());
            for (Map.Entry<String, Map<String, List<String>>> mod : byMod.entrySet()) {
                StringBuilder what = new StringBuilder();
                for (Map.Entry<String, List<String>> kind : mod.getValue().entrySet()) {
                    if (what.length() > 0) {
                        what.append("; ");
                    }
                    what.append(kind.getKey()).append(' ').append(String.join(", ", kind.getValue()));
                }
                BackportCheck.log(Level.INFO, "replaced:" + mod.getKey(), "vanilla entries replaced by " + mod.getKey()
                        + ": " + what + ". If one of these acts wrong with a backport, try without that mod and "
                        + "send us this line.");
            }
        });
    }

    private static <T extends IForgeRegistryEntry<T>> void collect(Map<String, Map<String, List<String>>> byMod, String kind,
                                                                    IForgeRegistry<T> registry, Function<T, Class<?>> classOf) {
        for (Map.Entry<ResourceLocation, T> e : registry.getEntries()) {
            if (!"minecraft".equals(e.getKey().getNamespace())) {
                continue;
            }
            Class<?> c = classOf.apply(e.getValue());
            if (c == null || ModOwner.isPlatform(c.getName()) || c.getName().startsWith("com.exiledradio.")) {
                continue;
            }
            ModContainer mod = ModOwner.containerOfClassName(c.getName());
            if (ModOwner.isFamily(mod) || ModOwner.isPlatformMod(mod)) {
                continue;
            }
            String owner = ModOwner.ofClass(c);
            byMod.computeIfAbsent(owner, k -> new LinkedHashMap<String, List<String>>())
                    .computeIfAbsent(kind, k -> new ArrayList<String>()).add(e.getKey().toString());
        }
    }
}
