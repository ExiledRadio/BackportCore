package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.JigsawPools;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.worldgen.pack.feature.Template;
import com.exiledradio.backportcore.worldgen.pack.feature.Templates;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.util.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * The templates features are made of: the packs', the backports', and of the game's own the fossils, which 1.12.2 has
 * under other names, and the desert well, which it builds in code.
 */
final class PackTemplates implements Templates {
    private static final String WELL = "minecraft:desert_well/well";
    /** What is buried under the well, its loot given by the feature: one block. */
    private static final String WELL_SAND = "minecraft:desert_well/suspicious_sand";
    /** The well from the bottom up, each layer north to south. */
    private static final String[][] WELL_LAYERS = {
            {"#####", "#####", "#####", "#####", "#####"},
            {"#####", "##s##", "#sss#", "##s##", "#####"},
            {"#####", "##w##", "#www#", "##w##", "#####"},
            {"##_##", "##.##", "_..._", "##.##", "##_##"},
            {"     ", " #.# ", " ... ", " #.# ", "     "},
            {"     ", " #.# ", " ... ", " #.# ", "     "},
            {"     ", " ___ ", " _#_ ", " ___ ", "     "}};
    private static final String WELL_BLOCKS = "#s_w.";
    private static final String[] WELL_NAMES = {"sandstone", "sand", "sandstone_slab", "water", "air"};

    private final Map<String, Template> known = new HashMap<String, Template>();

    @Override
    public synchronized Template template(String id) {
        if (!this.known.containsKey(id)) {
            this.known.put(id, read(id));
        }
        return this.known.get(id);
    }

    private static Template read(String id) {
        try {
            JsonObject file = ModernTemplate.today(JigsawPools.templateId(new ResourceLocation(id)));
            if (file == null && id.startsWith("minecraft:fossil/")) {
                // fossil/spine_1_coal was fossils/fossil_spine_01_coal.
                file = ModernTemplate.today(new ResourceLocation("fossils/fossil_" + id.substring(17).replace("_", "_0").replace("_0coal", "_coal")));
            }
            if (file == null && id.equals(WELL)) {
                file = well();
            }
            if (file == null && id.equals(WELL_SAND)) {
                file = wellSand();
            }
            if (file != null) {
                return Template.read(file);
            }
            BackportCore.LOGGER.error("Data pack world generation: there is no structure template {}.", id);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Data pack world generation: structure template {} can't be read.", id, e);
        }
        return null;
    }

    private static JsonObject wellSand() {
        JsonObject state = new JsonObject();
        state.addProperty("id", "minecraft:suspicious_sand");
        JsonArray palette = new JsonArray();
        palette.add(state);
        JsonObject inside = new JsonObject();
        inside.addProperty("id", "minecraft:brushable_block");
        JsonObject block = new JsonObject();
        block.add("pos", ModernTemplate.list(0, 0, 0));
        block.addProperty("state", 0);
        block.add("nbt", inside);
        JsonArray blocks = new JsonArray();
        blocks.add(block);
        JsonObject out = new JsonObject();
        out.add("size", ModernTemplate.list(1, 1, 1));
        out.add("palette", palette);
        out.add("blocks", blocks);
        return out;
    }

    private static JsonObject well() {
        JsonObject out = new JsonObject();
        JsonArray palette = new JsonArray();
        for (String name : WELL_NAMES) {
            JsonObject state = new JsonObject();
            state.addProperty("id", "minecraft:" + name);
            palette.add(state);
        }
        JsonArray blocks = new JsonArray();
        for (int y = 0; y < WELL_LAYERS.length; y++) {
            for (int z = 0; z < 5; z++) {
                for (int x = 0; x < 5; x++) {
                    int state = WELL_BLOCKS.indexOf(WELL_LAYERS[y][z].charAt(x));
                    if (state >= 0) {
                        JsonObject block = new JsonObject();
                        block.add("pos", ModernTemplate.list(x, y, z));
                        block.addProperty("state", state);
                        blocks.add(block);
                    }
                }
            }
        }
        out.add("size", ModernTemplate.list(5, WELL_LAYERS.length, 5));
        out.add("palette", palette);
        out.add("blocks", blocks);
        return out;
    }
}
