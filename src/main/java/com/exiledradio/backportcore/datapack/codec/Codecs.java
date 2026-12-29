package com.exiledradio.backportcore.datapack.codec;

import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The building blocks of data-file codecs: primitives, lists, either, dispatch by {@code type}, and {@link Fields} for
 * objects. Every failure names its path the way the pack report prints it: {@code pools[2].entries[0].name}.
 *
 * @since 1.8.0
 */
public final class Codecs {

    private Codecs() {
    }

    // ---- paths

    /** @return {@code path.name}, or {@code name} at the root */
    public static String field(String path, String name) {
        return path.isEmpty() ? name : path + "." + name;
    }

    /** @return {@code path[i]} */
    public static String index(String path, int i) {
        return path + "[" + i + "]";
    }

    // ---- primitives

    public static final Codec<String> STRING = (json, path) -> {
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
            return json.getAsString();
        }
        throw new DecodeException(path, "expected a string, got " + kind(json));
    };

    public static final Codec<Boolean> BOOL = (json, path) -> {
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isBoolean()) {
            return json.getAsBoolean();
        }
        throw new DecodeException(path, "expected true or false, got " + kind(json));
    };

    public static final Codec<Double> DOUBLE = (json, path) -> {
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
            return json.getAsDouble();
        }
        throw new DecodeException(path, "expected a number, got " + kind(json));
    };

    public static final Codec<Integer> INT = (json, path) -> {
        double d = DOUBLE.decode(json, path);
        if (d != Math.rint(d) || d < Integer.MIN_VALUE || d > Integer.MAX_VALUE) {
            throw new DecodeException(path, "expected a whole number, got " + json);
        }
        return (int) d;
    };

    /**
     * A resource id ({@code "stone"} is {@code "minecraft:stone"}), lower case, checked as today's game checks it
     * ({@code [a-z0-9_.-]} namespace, {@code [a-z0-9_.-/]} path).
     */
    public static final Codec<String> ID = STRING.map(s -> ResourceIds.full(s)).check(Codecs::idProblem);

    /** @return null for a valid id */
    static String idProblem(String id) {
        int colon = id.indexOf(':');
        String ns = id.substring(0, colon);
        String path = id.substring(colon + 1);
        if (ns.isEmpty() || path.isEmpty()) {
            return "not an id: " + id;
        }
        for (int i = 0; i < ns.length(); i++) {
            char c = ns.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.')) {
                return "bad character in namespace of " + id;
            }
        }
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.' || c == '/')) {
                return "bad character in path of " + id;
            }
        }
        return null;
    }

    /** A JSON value taken as it is. */
    public static final Codec<JsonElement> ANY = (json, path) -> json;

    // ---- combinators

    /** A list ({@code []}); each element's errors name its index. */
    public static <T> Codec<List<T>> list(Codec<T> element) {
        return (json, path) -> {
            if (!json.isJsonArray()) {
                throw new DecodeException(path, "expected a list, got " + kind(json));
            }
            JsonArray a = json.getAsJsonArray();
            List<T> out = new ArrayList<T>(a.size());
            for (int i = 0; i < a.size(); i++) {
                out.add(element.decode(a.get(i), index(path, i)));
            }
            return Collections.unmodifiableList(out);
        };
    }

    /** A list, or one element on its own (today's {@code ExtraCodecs.compactListCodec}). */
    public static <T> Codec<List<T>> listOrSingle(Codec<T> element) {
        Codec<List<T>> list = list(element);
        return (json, path) -> json.isJsonArray() ? list.decode(json, path) : Collections.singletonList(element.decode(json, path));
    }

    /** The first codec, or if that fails the second; when both fail, the first's error. */
    public static <T> Codec<T> either(Codec<? extends T> first, Codec<? extends T> second) {
        return (json, path) -> {
            try {
                return first.decode(json, path);
            } catch (DecodeException e) {
                try {
                    return second.decode(json, path);
                } catch (DecodeException ignored) {
                    throw e;
                }
            }
        };
    }

    /**
     * An object whose {@code key} field ({@code "type"}) picks the codec that reads the whole object. Ids are
     * compared with {@code minecraft:} added where missing.
     */
    public static <T> Codec<T> dispatch(String key, Map<String, ? extends Codec<? extends T>> byType) {
        return (json, path) -> {
            Fields f = Fields.of(json, path);
            String type = f.required(key, ID);
            Codec<? extends T> c = byType.get(type);
            if (c == null) {
                throw new DecodeException(field(path, key), "unknown type " + type);
            }
            return c.decode(json, path);
        };
    }

    /** @return what a JSON value is, for messages */
    public static String kind(JsonElement json) {
        if (json == null || json.isJsonNull()) {
            return "null";
        }
        if (json.isJsonObject()) {
            return "an object";
        }
        if (json.isJsonArray()) {
            return "a list";
        }
        JsonPrimitive p = json.getAsJsonPrimitive();
        if (p.isBoolean()) {
            return "a boolean";
        }
        if (p.isNumber()) {
            return "the number " + p.getAsString();
        }
        String s = p.getAsString();
        return "the string \"" + (s.length() > 40 ? s.substring(0, 40) + "..." : s) + "\"";
    }

    /** Reads an object's fields, keeping track of the path. */
    public static final class Fields {
        private final JsonObject obj;
        private final String path;

        private Fields(JsonObject obj, String path) {
            this.obj = obj;
            this.path = path;
        }

        /** @throws DecodeException when {@code json} is not an object */
        public static Fields of(JsonElement json, String path) throws DecodeException {
            if (!json.isJsonObject()) {
                throw new DecodeException(path, "expected an object, got " + kind(json));
            }
            return new Fields(json.getAsJsonObject(), path);
        }

        public JsonObject json() {
            return this.obj;
        }

        public String path() {
            return this.path;
        }

        public boolean has(String name) {
            JsonElement e = this.obj.get(name);
            return e != null && !e.isJsonNull();
        }

        public <T> T required(String name, Codec<T> codec) throws DecodeException {
            JsonElement e = this.obj.get(name);
            if (e == null || e.isJsonNull()) {
                throw new DecodeException(field(this.path, name), "missing");
            }
            return codec.decode(e, field(this.path, name));
        }

        public <T> T optional(String name, Codec<T> codec, T fallback) throws DecodeException {
            JsonElement e = this.obj.get(name);
            if (e == null || e.isJsonNull()) {
                return fallback;
            }
            return codec.decode(e, field(this.path, name));
        }

        /** @return the fields not in {@code known}, sorted, for a report's "ignored" note */
        public List<String> unknown(String... known) {
            List<String> out = new ArrayList<String>();
            outer:
            for (Map.Entry<String, JsonElement> e : this.obj.entrySet()) {
                for (String k : known) {
                    if (k.equals(e.getKey())) {
                        continue outer;
                    }
                }
                out.add(e.getKey());
            }
            Collections.sort(out);
            return out;
        }
    }

    /** @return the text in lower case, for ids typed by hand */
    public static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
