package com.exiledradio.backportcore.client.posteffect;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.util.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What of today's shaders can be checked without a driver, on a server: every version's files are whole (with the clients at hand),
 * and their translations hold nothing GLSL 1.20 has no word for. Run by {@code PostEffectTests}.
 */
public final class SelftestShaderSources {

    private SelftestShaderSources() {
    }

    private static final Map<ChainFile.Era, Map<String, String>> FILES = new HashMap<ChainFile.Era, Map<String, String>>();

    /** The files of the clients in BACKPORTCORE_CLIENTS/minecraft-VERSION/client.jar. */
    private static String vanilla(ChainFile.Era era, String path) {
        if (!FILES.containsKey(era)) {
            Map<String, String> files = null;
            try {
                files = VanillaShaders.of(new File(System.getenv("BACKPORTCORE_CLIENTS"), "minecraft-" + era.folder + "/client.jar"), era);
            } catch (IOException e) {
                files = null;
            }
            FILES.put(era, files);
        }
        return FILES.get(era) == null ? null : FILES.get(era).get("shaders/" + path);
    }

    /** @return what is wrong; empty when all is well */
    public static List<String> run() {
        List<String> bad = new ArrayList<String>();
        String[] core = {"C|terrain", "C|rendertype_solid", "M|entity", "M|rendertype_entity_solid", "M|particle", "M|position_tex", "M|text",
            "M|rendertype_text", "M|rendertype_lines"};
        for (ChainFile.Era era : System.getenv("BACKPORTCORE_CLIENTS") == null ? new ChainFile.Era[0] : ChainFile.Era.values()) {
            int found = 0;
            for (String c : core) {
                String name = c.substring(2);
                CoreSource.Space space = c.charAt(0) == 'C' ? CoreSource.Space.CHUNK : CoreSource.Space.MODEL;
                for (String ext : new String[] {".vsh", ".fsh"}) {
                    if (vanilla(era, "core/" + name + ext) == null) {
                        continue;
                    }
                    found++;
                    List<String> why = new ArrayList<String>();
                    GlslSource s = GlslSource.load(new ResourceLocation("shaders/core/" + name + ext),
                            f -> vanilla(era, f.getPath().substring("shaders/".length())), why);
                    if (s == null || !why.isEmpty()) {
                        bad.add(era.folder + " " + name + ext + ": " + why);
                        continue;
                    }
                    boolean vertex = ext.equals(".vsh");
                    String t = GlslDown.translate(CoreSource.adapt(s, vertex, space), vertex, false, Collections.<String, String>emptyMap());
                    if (!t.contains("#version 120") || !t.contains("void bc_main()") || t.contains("layout") || t.matches("(?s).*\\b(?:in|out) vec\\d \\w+;.*")
                            || t.matches("(?s).*uniform \\w+ \\{.*")) {
                        bad.add(era.folder + " " + name + ext + " is not GLSL 1.20");
                    }
                }
            }
            if (found < 8) {
                bad.add(era.folder + ": only " + found + " files");
            }
        }
        int[][] formats = {{15, 0}, {34, 1}, {46, 2}, {55, 3}, {64, 4}, {69, 5}, {75, 6}, {84, 7}, {88, 8}, {97, 9}, {104, 10}, {200, 10}};
        for (int[] f : formats) {
            if (ChainFile.Era.of(f[0]).ordinal() != f[1]) {
                bad.add("format " + f[0] + " is " + ChainFile.Era.of(f[0]));
            }
        }
        JsonObject o = new JsonParser().parse("{\"targets\":{\"swap\":{}},\"passes\":[{\"vertex_shader\":\"minecraft:core/screentriangle\","
                + "\"fragment_shader\":\"minecraft:post/invert\",\"inputs\":[{\"sampler_name\":\"In\",\"target\":\"minecraft:main\"}],"
                + "\"output\":\"swap\",\"uniforms\":{\"InvertConfig\":[{\"name\":\"InverseAmount\",\"type\":\"float\",\"value\":0.8}]}}]}").getAsJsonObject();
        ChainFile c = ChainFile.read(o, 104, (kind, id, e) -> null);
        if (c.passes.size() != 1 || !c.external().equals(new HashMap<String, String>(Collections.singletonMap(ChainFile.MAIN, "")).keySet())) {
            bad.add("chain: " + c.passes.size() + " passes, outside " + c.external());
        }
        return bad;
    }
}
