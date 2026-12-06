package com.exiledradio.backportcore.client.modernpacks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.exiledradio.backportcore.BackportCore;

import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.versioning.ArtifactVersion;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The backports' own block and item textures, by the vanilla texture a modern pack draws for the same thing.
 *
 * <p>The backports name their textures as vanilla does today ({@code cavesandcliffsbackport:block/deepslate} is
 * vanilla's {@code block/deepslate}; Core's supplied blocks are {@code backportcore:blocks/modern/<name>}). So a
 * backport's {@code block/}, {@code blocks/}, {@code item/} or {@code items/} texture takes the pack's vanilla
 * texture of the same name, under {@code block/} or {@code item/}, plus the few names vanilla changed since the backport
 * was written ({@link #ALIASES}). An {@code entity/} texture takes the pack's vanilla one at the same path (Game Drops'
 * 26.1 babies and rabbits, Caves &amp; Cliffs' goats ...). A backport is Core and every mod that requires it.
 */
@SideOnly(Side.CLIENT)
final class BackportTextures {

    /** Vanilla names that changed after a backport took the older one: {backport's name: today's}. */
    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        ALIASES.put("block/chain", "block/iron_chain");
        ALIASES.put("item/chain", "item/iron_chain");
        ALIASES.put("item/scute", "item/turtle_scute");
        ALIASES.put("block/grass", "block/short_grass");
    }

    private static Set<String> namespaces;

    private BackportTextures() {
    }

    /** @return the backports' namespaces: Core's and those of every mod that requires Core */
    static synchronized Set<String> namespaces() {
        if (namespaces == null) {
            Set<String> out = new LinkedHashSet<>();
            out.add(BackportCore.MOD_ID);
            for (ModContainer mod : Loader.instance().getModList()) {
                for (ArtifactVersion v : mod.getRequirements()) {
                    if (BackportCore.MOD_ID.equals(v.getLabel())) {
                        out.add(mod.getModId());
                    }
                }
            }
            namespaces = Collections.unmodifiableSet(out);
        }
        return namespaces;
    }

    /** @return the vanilla textures (today's names, most likely first) that may stand for backport texture {@code ns:name} */
    static List<String> vanillaNames(String ns, String name) {
        if (!namespaces().contains(ns)) {
            return Collections.emptyList();
        }
        String folder;
        String rest;
        if (name.startsWith("blocks/modern/")) {
            folder = "block/";
            rest = name.substring("blocks/modern/".length());
        } else if (name.startsWith("block/") || name.startsWith("blocks/")) {
            folder = "block/";
            rest = name.substring(name.indexOf('/') + 1);
        } else if (name.startsWith("item/") || name.startsWith("items/")) {
            folder = "item/";
            rest = name.substring(name.indexOf('/') + 1);
        } else if (name.startsWith("entity/")) {
            // Entities keep their folders (entity/rabbit/rabbit_brown_baby): the same path, no aliases.
            return Collections.singletonList(name);
        } else {
            return Collections.emptyList();
        }
        if (rest.indexOf('/') >= 0) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>(2);
        String alias = ALIASES.get(folder + rest);
        if (alias != null) {
            out.add(alias);
        }
        out.add(folder + rest);
        return out;
    }
}
