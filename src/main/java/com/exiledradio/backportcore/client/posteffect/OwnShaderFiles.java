package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.BackportCore;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.apache.commons.io.IOUtils;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The other half of a pack's shaders. A pack replaces some of its version's shader files and leans on the rest: includes,
 * the vertex shader beside its fragment shader, the file that pairs them. Core brings files of its own for that, with the
 * names, inputs, outputs and settings each version's have ({@code assets/backportcore/shader_files/}, written by
 * {@code tools/shaders/write_shaders.py}, which also says how they are compared with the game's). Only what Core draws with
 * is there. Screen effects of 1.13 to 1.21.1 also use the running game's own files, whose names and settings those kept.
 *
 * @since 1.9.1
 */
final class OwnShaderFiles {

    private static final String ROOT = "/assets/backportcore/shader_files/";

    /** By version: a file's path under {@code assets/minecraft/} to the folder its text is in. */
    private static Map<String, Map<String, String>> index;
    /** What was read, by folder and path. */
    private static final Map<String, String> TEXTS = new HashMap<String, String>();

    private OwnShaderFiles() {
    }

    @Nullable
    private static synchronized String folder(ChainFile.Era era, String path) {
        if (index == null) {
            index = new HashMap<String, Map<String, String>>();
            String s = read(ROOT + "index.json");
            if (s == null) {
                BackportCore.LOGGER.warn("Core's shader files are not in its jar; resource packs' shaders that need them do not work");
            } else {
                for (Map.Entry<String, JsonElement> e : new JsonParser().parse(s).getAsJsonObject().entrySet()) {
                    Map<String, String> files = new HashMap<String, String>();
                    for (Map.Entry<String, JsonElement> f : ((JsonObject) e.getValue()).entrySet()) {
                        files.put(f.getKey(), f.getValue().getAsString());
                    }
                    index.put(e.getKey(), files);
                }
            }
        }
        Map<String, String> files = index.get(era.folder);
        return files == null ? null : files.get(path);
    }

    /** @return whether Core brings the version's file: {@code shaders/core/terrain.fsh}, {@code post_effect/blur.json} */
    static boolean has(ChainFile.Era era, String path) {
        return folder(era, path) != null;
    }

    /** @return the file for the version, or null when there is none */
    @Nullable
    static synchronized String text(ChainFile.Era era, String path) {
        String folder = folder(era, path);
        String at = folder != null ? ROOT + folder + "/" + path
                : era.compareTo(ChainFile.Era.V1211) <= 0 && (path.startsWith("shaders/program/") || path.startsWith("shaders/post/"))
                        ? "/assets/minecraft/" + path : null; // 1.12.2's own
        if (at == null) {
            return null;
        }
        if (!TEXTS.containsKey(at)) {
            String s = read(at);
            TEXTS.put(at, folder == null && s != null && path.endsWith(".vsh") ? upright(path, s) : s);
        }
        return TEXTS.get(at);
    }

    /** 1.12.2's vertex shaders turn the picture upside down on each pass; since 1.13 only {@code flip} does. Nothing else changed until 1.17. */
    static String upright(String path, String text) {
        String flip = "texCoord.y = 1.0 - texCoord.y;";
        return text.contains(flip) ? text.replace(flip, "")
                : path.endsWith("/flip.vsh") ? text.substring(0, text.lastIndexOf('}')) + "    " + flip + "\n}\n" : text;
    }

    @Nullable
    private static String read(String resource) {
        try (InputStream in = OwnShaderFiles.class.getResourceAsStream(resource)) {
            return in == null ? null : IOUtils.toString(in, StandardCharsets.UTF_8);
        } catch (IOException e) {
            BackportCore.LOGGER.warn("{} does not read", resource, e);
            return null;
        }
    }
}
