package com.exiledradio.backportcore.client.modernpacks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.exiledradio.backportcore.structure.LegacyStates;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A modern pack's OptiFine {@code .properties} (connected textures, custom item textures, colormaps ...) with today's
 * names put back as 1.12.2's: blocks by the Flattening table ({@code oak_planks} is {@code planks:variant=oak}), items
 * by the item table ({@code red_dye} is {@code dye} with damage 1), textures by 1.12.2's names ({@code block/oak_planks}
 * is {@code blocks/planks_oak}). A connected texture keyed by its file name gets that name as {@code matchTiles}, 1.12.2's.
 * Everything else is kept as it is.
 */
@SideOnly(Side.CLIENT)
final class OptiFineProperties {

    /** Block lists: OptiFine's connected textures, colormaps, emissive blocks, natural textures. */
    private static final Set<String> BLOCK_KEYS = new LinkedHashSet<>(Arrays.asList(
            "matchBlocks", "connectBlocks", "blocks"));
    private static final Set<String> TILE_KEYS = new LinkedHashSet<>(Arrays.asList("matchTiles", "connectTiles"));

    private OptiFineProperties() {
    }

    /**
     * @param path the file's path under the namespace ({@code optifine/ctm/glass/glass.properties})
     * @param text the file
     * @param line the pack's release line (which later names its files may use)
     */
    static String translate(String path, String text, int line) {
        List<String> out = new ArrayList<>();
        Map<String, String> keys = new LinkedHashMap<>();
        String itemsMeta = null;
        boolean allMapped = true;
        boolean hasDamage = false;
        for (String raw : text.split("\r?\n", -1)) {
            String l = raw.trim();
            int eq = l.indexOf('=');
            if (l.startsWith("#") || eq <= 0) {
                out.add(raw);
                continue;
            }
            String key = l.substring(0, eq).trim();
            String value = l.substring(eq + 1).trim();
            keys.put(key, value);
            if (BLOCK_KEYS.contains(key)) {
                out.add(key + "=" + blocks(value));
            } else if (TILE_KEYS.contains(key) || "tiles".equals(key)) {
                out.add(key + "=" + tiles(value, line));
            } else if ("items".equals(key) || "matchItems".equals(key)) {
                Map<String, Integer> metas = new LinkedHashMap<>();
                String items = items(value, metas);
                out.add(key + "=" + items);
                allMapped = metas.size() == value.trim().split("\\s+").length;
                if (allMapped && metas.values().stream().anyMatch(m -> m != 0)) {
                    StringBuilder d = new StringBuilder();
                    for (Integer m : new LinkedHashSet<>(metas.values())) {
                        d.append(d.length() == 0 ? "" : " ").append(m);
                    }
                    itemsMeta = d.toString();
                }
            } else if ("texture".equals(key) || "model".equals(key)) {
                out.add(key + "=" + texture(value, line));
            } else if (key.startsWith("components.custom_name")) {
                out.add("nbt.display.Name" + key.substring("components.custom_name".length()) + "=" + value);
            } else {
                hasDamage |= "damage".equals(key);
                out.add(raw);
            }
        }
        if (itemsMeta != null && !hasDamage) {
            // 1.12.2 told these items apart by damage.
            out.add("damage=" + itemsMeta);
        }
        if (path.contains("/ctm/") && path.endsWith(".properties") && !keys.containsKey("matchBlocks") && !keys.containsKey("matchTiles")) {
            // OptiFine reads such a file's name as the tile it matches: by today's name here.
            String base = path.substring(path.lastIndexOf('/') + 1, path.length() - ".properties".length());
            String tile = tiles(base, line);
            if (!tile.equals(base)) {
                out.add("matchTiles=" + tile);
            }
        }
        return String.join("\n", out);
    }

    /** {@code oak_planks minecraft:stone_bricks:x=y} -> {@code planks:variant=oak stonebrick:variant=stonebrick} */
    static String blocks(String value) {
        List<String> out = new ArrayList<>();
        for (String spec : value.split("\\s+")) {
            if (spec.isEmpty()) {
                continue;
            }
            if (Character.isDigit(spec.charAt(0))) {
                out.add(spec); // a numeric id: 1.12.2's own
                continue;
            }
            String[] parts = spec.split(":");
            int at = 0;
            String ns = "minecraft";
            if (parts.length > 1 && !parts[1].contains("=")) {
                ns = parts[0];
                at = 1;
            }
            String name = parts[at];
            Map<String, String> props = new LinkedHashMap<>();
            for (int i = at + 1; i < parts.length; i++) {
                int eq = parts[i].indexOf('=');
                if (eq > 0) {
                    props.put(parts[i].substring(0, eq), parts[i].substring(eq + 1));
                }
            }
            Map<String, Map<String, String>> legacy = "minecraft".equals(ns) && !props.values().toString().contains(",")
                    ? LegacyStates.legacyBlocks(ns + ":" + name, props) : Collections.<String, Map<String, String>>emptyMap();
            if (legacy.isEmpty()) {
                out.add(spec);
                continue;
            }
            for (Map.Entry<String, Map<String, String>> e : legacy.entrySet()) {
                StringBuilder b = new StringBuilder(e.getKey().substring(e.getKey().indexOf(':') + 1));
                for (Map.Entry<String, String> p : e.getValue().entrySet()) {
                    b.append(':').append(p.getKey()).append('=').append(p.getValue());
                }
                if (!out.contains(b.toString())) {
                    out.add(b.toString());
                }
            }
        }
        return String.join(" ", out);
    }

    /** {@code red_dye minecraft:diamond_sword} -> {@code dye diamond_sword}, with each item's 1.12.2 damage */
    static String items(String value, Map<String, Integer> metas) {
        List<String> out = new ArrayList<>();
        for (String spec : value.split("\\s+")) {
            if (spec.isEmpty()) {
                continue;
            }
            String name = spec.startsWith("minecraft:") ? spec : spec.indexOf(':') < 0 ? "minecraft:" + spec : null;
            Object[] legacy = name == null ? null : LegacyStates.legacyItem(name);
            if (legacy == null) {
                out.add(spec);
                continue;
            }
            String id = ((String) legacy[0]).replace("minecraft:", "");
            if (!out.contains(id)) {
                out.add(id);
            }
            metas.put(spec, (Integer) legacy[1]);
        }
        return String.join(" ", out);
    }

    /** Tile and texture names: today's vanilla textures as 1.12.2's ({@code block/oak_planks} or {@code oak_planks}). */
    static String tiles(String value, int line) {
        List<String> out = new ArrayList<>();
        for (String t : value.split("\\s+")) {
            if (t.isEmpty()) {
                continue;
            }
            out.add(tile(t, line));
        }
        return String.join(" ", out);
    }

    private static String tile(String t, int line) {
        if (t.indexOf('-') >= 0 && Character.isDigit(t.charAt(0)) || t.startsWith("./") || t.contains(".png")) {
            return t; // a range of the folder's own tiles, or a file
        }
        String ns = "";
        String name = t;
        if (t.startsWith("minecraft:")) {
            ns = "minecraft:";
            name = t.substring(ns.length());
        }
        if (name.indexOf('/') < 0) {
            // A bare name is a block texture.
            String legacy = PackNames.legacyTexture("block/" + name, line);
            return legacy != null && legacy.startsWith("blocks/") ? ns + legacy.substring("blocks/".length()) : t;
        }
        String legacy = PackNames.legacyTexture(name, line);
        return legacy != null ? ns + legacy : t;
    }

    /** A CIT texture or model path: {@code item/diamond_sword} -> {@code items/diamond_sword}; the folder's own files as they are. */
    private static String texture(String value, int line) {
        String v = value.endsWith(".png") ? value.substring(0, value.length() - 4) : value;
        if (v.indexOf('/') < 0 || v.startsWith("./")) {
            return value;
        }
        String ns = v.startsWith("minecraft:") ? "minecraft:" : "";
        String name = v.substring(ns.length());
        if (name.startsWith("textures/")) {
            String legacy = PackNames.legacyTexture(name.substring("textures/".length()), line);
            return legacy == null ? value : ns + "textures/" + legacy + (value.endsWith(".png") ? ".png" : "");
        }
        String legacy = PackNames.legacyTexture(name, line);
        return legacy == null ? value : ns + legacy + (value.endsWith(".png") ? ".png" : "");
    }
}
