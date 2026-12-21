package com.exiledradio.backportcore.client.posteffect;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

/**
 * What of today's shaders can be checked without a driver, on a server: every version's files are whole,
 * and their translations hold nothing GLSL 1.20 has no word for. Run by {@code PostEffectTests}.
 */
public final class SelftestShaderSources {

    private SelftestShaderSources() {
    }

    private static String own(ChainFile.Era era, String path) {
        return OwnShaderFiles.text(era, "shaders/" + path);
    }

    /** @return what is wrong; empty when all is well */
    public static List<String> run() {
        List<String> bad = new ArrayList<String>();
        String[] core = {"C|terrain", "C|rendertype_solid", "M|entity", "M|rendertype_entity_solid", "M|particle", "M|position_tex", "M|text",
            "M|rendertype_text", "M|rendertype_lines"};
        for (ChainFile.Era era : ChainFile.Era.values()) {
            int found = 0;
            for (String c : core) {
                String name = c.substring(2);
                CoreSource.Space space = c.charAt(0) == 'C' ? CoreSource.Space.CHUNK : CoreSource.Space.MODEL;
                for (String ext : new String[] {".vsh", ".fsh"}) {
                    if (own(era, "core/" + name + ext) == null) {
                        continue;
                    }
                    found++;
                    List<String> why = new ArrayList<String>();
                    GlslSource s = GlslSource.load(new ResourceLocation("shaders/core/" + name + ext),
                            f -> own(era, f.getPath().substring("shaders/".length())), why);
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
            if (era != ChainFile.Era.V1165 && found < 8) {
                bad.add(era.folder + ": only " + found + " files");
            }
        }
        int[][] formats = {{4, 0}, {6, 0}, {7, 1}, {8, 2}, {15, 2}, {22, 2}, {34, 3}, {46, 4}, {55, 5}, {64, 6}, {69, 7}, {75, 8}, {84, 9}, {88, 10}, {97, 11}, {104, 12},
            {200, 12}};
        for (int[] f : formats) {
            if (ChainFile.Era.of(f[0]).ordinal() != f[1]) {
                bad.add("format " + f[0] + " is " + ChainFile.Era.of(f[0]));
            }
        }
        JsonObject o = new JsonParser().parse("{\"targets\":{\"swap\":{}},\"passes\":[{\"vertex_shader\":\"minecraft:core/screentriangle\","
                + "\"fragment_shader\":\"minecraft:post/invert\",\"inputs\":[{\"sampler_name\":\"In\",\"target\":\"minecraft:main\"}],"
                + "\"output\":\"swap\",\"uniforms\":{\"InvertConfig\":[{\"name\":\"InverseAmount\",\"type\":\"float\",\"value\":0.8}]}}]}").getAsJsonObject();
        ChainFile c = ChainFile.read("x:y", o, 104, (kind, id, e) -> null);
        if (c.passes.size() != 1 || !c.external().equals(new HashMap<String, String>(Collections.singletonMap(ChainFile.MAIN, "")).keySet())) {
            bad.add("chain: " + c.passes.size() + " passes, outside " + c.external());
        }
        // a chain of each form packs to 1.21.1 have, with 1.12.2's programs or that version's
        ChainFile.Json programs = (kind, id, e) -> {
            String s = OwnShaderFiles.text(e, "shaders/" + id.getPath() + ".json");
            return s == null ? null : new JsonParser().parse(s).getAsJsonObject();
        };
        // the game's effects as each version since 1.21.2 has them
        for (ChainFile.Era era : ChainFile.Era.values()) {
            for (String id : era.compareTo(ChainFile.Era.V1214) < 0 ? new String[0] : new String[] {"blur", "creeper", "entity_outline", "invert", "spider"}) {
                try {
                    ChainFile e = ChainFile.read("minecraft:" + id, new JsonParser().parse(OwnShaderFiles.text(era, "post_effect/" + id + ".json")).getAsJsonObject(),
                            era.from, programs);
                    for (ChainFile.Pass p : e.passes) {
                        if (e.era != era || own(era, p.vertex.getPath() + ".vsh") == null || own(era, p.fragment.getPath() + ".fsh") == null
                                || p.uniforms.isEmpty() && p.blocks.isEmpty() && !p.fragment.getPath().contains("sobel")) {
                            bad.add(era.folder + " " + id + ": " + p.vertex + " " + p.fragment);
                        }
                    }
                } catch (RuntimeException e) {
                    bad.add(era.folder + " " + id + ": " + e);
                }
            }
        }
        String turned = OwnShaderFiles.upright("shaders/program/blit.vsh", "void main(){\n    texCoord.y = 1.0 - texCoord.y;\n}");
        String flip = OwnShaderFiles.upright("shaders/program/flip.vsh", "void main(){\n}");
        if (turned.contains("1.0 -") || !flip.contains("texCoord.y = 1.0 - texCoord.y;\n}")) {
            bad.add("1.12.2's vertex shaders for a pack of 1.13: " + turned + flip);
        }
        // a server has no files of the client's
        boolean client = own(ChainFile.Era.V1165, "program/blit.json") != null;
        for (int format : client ? new int[] {4, 7, 15, 34} : new int[0]) {
            for (String id : new String[] {"blur", "creeper", "entity_outline", "invert", "spider"}) {
                String s = OwnShaderFiles.text(ChainFile.Era.of(format), "shaders/post/" + id + ".json");
                try {
                    ChainFile old = ChainFile.read("minecraft:" + id, new JsonParser().parse(s).getAsJsonObject(), format, programs);
                    String outside = "entity_outline".equals(id) ? "[minecraft:entity_outline]" : "[" + ChainFile.MAIN + "]";
                    if (old.passes.isEmpty() || !outside.equals(old.external().toString())) {
                        bad.add("format " + format + " " + id + ": " + old.passes.size() + " passes, outside " + old.external());
                    }
                    for (ChainFile.Pass p : old.passes) {
                        for (String f : new String[] {p.vertex.getPath() + ".vsh", p.fragment.getPath() + ".fsh"}) {
                            if (own(old.era, f) == null) {
                                bad.add("format " + format + " " + id + ": no " + f);
                            }
                        }
                    }
                } catch (RuntimeException e) {
                    bad.add("format " + format + " " + id + ": " + e);
                }
            }
        }
        return bad;
    }
}
