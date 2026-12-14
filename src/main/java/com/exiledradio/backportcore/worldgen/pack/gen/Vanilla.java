package com.exiledradio.backportcore.worldgen.pack.gen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What 26.4's own worlds are made of, the data under every pack: {@code assets/backportcore/worldgen/vanilla.txt}. A
 * line {@code = folder} opens a folder, every other line is a name, a space and its value: JSON without the quotes no
 * one needs, {@code ~} for {@code minecraft:}. A value is read when it is first asked for.
 *
 * <p>{@code former.txt} beside it, written by {@code tools/datapacks/former.py}, has what older versions had and 26.4
 * lacks, for packs that name it, and what a name meant that means something else today: {@code flower_default@94} was a
 * patch of flowers up to data pack format 94, and is one flower now.
 */
public final class Vanilla implements Layer {
    private final Map<String, Map<String, String>> folders = new HashMap<String, Map<String, String>>();
    private final Map<String, Map<String, String>> former = new HashMap<String, Map<String, String>>();
    /** The formats {@code former.txt} has names of, oldest first. */
    private static final int[] FORMATS = {6, 7, 9, 10, 12, 15, 41, 48, 61, 71, 81, 88, 94, 101, 107, 121};
    private static Vanilla loaded;

    private static void read(String file, Map<String, Map<String, String>> to) throws IOException {
        try (InputStream in = Vanilla.class.getResourceAsStream("/assets/backportcore/worldgen/" + file)) {
            read(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)), to);
        }
    }

    private static void read(BufferedReader in, Map<String, Map<String, String>> to) throws IOException {
        Map<String, String> folder = null;
        for (String line = in.readLine(); line != null; line = in.readLine()) {
            if (line.startsWith("= ")) {
                folder = new LinkedHashMap<String, String>();
                to.put(line.substring(2), folder);
            } else if (folder != null && !line.isEmpty()) {
                int at = line.indexOf(' ');
                folder.put(line.substring(0, at), line.substring(at + 1));
            }
        }
    }

    public static synchronized Vanilla get() {
        if (loaded == null) {
            try {
                Vanilla all = new Vanilla();
                read("vanilla.txt", all.folders);
                read("former.txt", all.former);
                loaded = all;
            } catch (IOException e) {
                throw new IllegalStateException("vanilla.txt", e);
            }
        }
        return loaded;
    }

    @Override
    public JsonElement json(String namespace, String folder, String path) {
        if (!namespace.equals("minecraft")) {
            return null;
        }
        String text = text(this.folders, folder, path);
        text = text == null ? text(this.former, folder, path) : text;
        return text == null ? null : new Parser(text).value();
    }

    private static String text(Map<String, Map<String, String>> folders, String folder, String path) {
        Map<String, String> in = folders.get(folder);
        return in == null ? null : in.get(path);
    }

    /** The name a feature has here that {@code minecraft:<path>} was in a data pack format, or null if it is today's. */
    public String meant(String path, int format) {
        Map<String, String> in = this.former.get("worldgen/feature");
        int least = Integer.MAX_VALUE;
        for (int f : FORMATS) {
            if (f >= format && f < least && in.containsKey(path + '@' + f)) {
                least = f;
            }
        }
        return least == Integer.MAX_VALUE ? null : "minecraft:" + path + '@' + least;
    }

    /** A feature as 1.16 and 1.17 had it, with where it goes: what their biomes list. Null where theirs had no places. */
    public String decorated(String path) {
        String name = this.meant(path, 0);
        String text = name == null ? null : text(this.former, "worldgen/feature", name.substring(10));
        return text != null && text.endsWith("type:~decorated}") ? name : null;
    }

    @Override
    public List<String> ids(String folder) {
        Map<String, String> in = this.folders.get(folder);
        if (in == null) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<String>();
        for (String path : in.keySet()) {
            out.add("minecraft:" + path);
        }
        return out;
    }

    private static final class Parser {
        private final String text;
        private int at;

        Parser(String text) {
            this.text = text;
        }

        JsonElement value() {
            char c = this.text.charAt(this.at);
            if (c == '{') {
                this.at++;
                JsonObject o = new JsonObject();
                while (this.more('}')) {
                    String key = this.string();
                    this.at++;
                    o.add(key, this.value());
                }
                return o;
            }
            if (c == '[') {
                this.at++;
                JsonArray a = new JsonArray();
                while (this.more(']')) {
                    a.add(this.value());
                }
                return a;
            }
            if (c == '"') {
                return new JsonPrimitive(this.string());
            }
            if (c == '-' || c >= '0' && c <= '9') {
                return new JsonPrimitive(new Num(this.bare()));
            }
            String s = this.string();
            if (s.equals("true") || s.equals("false")) {
                return new JsonPrimitive(s.equals("true"));
            }
            return s.equals("null") ? JsonNull.INSTANCE : new JsonPrimitive(s);
        }

        private boolean more(char end) {
            char c = this.text.charAt(this.at);
            if (c == ',' || c == end) {
                this.at++;
            }
            return c != end;
        }

        private String bare() {
            int from = this.at;
            while (this.at < this.text.length() && ",:]}".indexOf(this.text.charAt(this.at)) < 0) {
                this.at++;
            }
            return this.text.substring(from, this.at);
        }

        private String string() {
            if (this.text.charAt(this.at) != '"') {
                String s = this.bare();
                return s.startsWith("~") ? "minecraft:" + s.substring(1) : s.startsWith("#~") ? "#minecraft:" + s.substring(2) : s;
            }
            StringBuilder out = new StringBuilder();
            for (this.at++; this.text.charAt(this.at) != '"'; this.at++) {
                char c = this.text.charAt(this.at);
                if (c == '\\') {
                    c = this.text.charAt(++this.at);
                    if (c == 'n') {
                        c = '\n';
                    } else if (c == 'u') {
                        c = (char) Integer.parseInt(this.text.substring(this.at + 1, this.at + 5), 16);
                        this.at += 4;
                    }
                }
                out.append(c);
            }
            this.at++;
            return out.toString();
        }
    }

    /** A number kept as it is written, read as what is asked for, as Gson's own. */
    private static final class Num extends Number {
        private static final long serialVersionUID = 1L;
        private final String text;

        Num(String text) {
            this.text = text;
        }

        @Override
        public int intValue() {
            try {
                return Integer.parseInt(this.text);
            } catch (NumberFormatException e) {
                return (int) this.longValue();
            }
        }

        @Override
        public long longValue() {
            try {
                return Long.parseLong(this.text);
            } catch (NumberFormatException e) {
                return (long) Double.parseDouble(this.text);
            }
        }

        @Override
        public float floatValue() {
            return Float.parseFloat(this.text);
        }

        @Override
        public double doubleValue() {
            return Double.parseDouble(this.text);
        }

        @Override
        public String toString() {
            return this.text;
        }
    }
}
