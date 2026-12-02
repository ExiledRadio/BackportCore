package com.exiledradio.backportcore.tag;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * One entry of a tag file's {@code values}: an id, or {@code #tag}, written as a string or as
 * {@code {"id": ..., "required": false}}. After the id, an entry may narrow it to metadata:
 *
 * <ul>
 *     <li>{@code minecraft:wool@14}: metadata 14 (blocks and items); {@code @*} is any metadata, as is no suffix.</li>
 *     <li>{@code minecraft:log[variant=oak]}: the block's metadata whose state has these properties (blocks).</li>
 * </ul>
 *
 * @since 1.6.0
 */
public final class TagEntry {

    /** Any metadata. */
    public static final int ANY = -1;

    /** {@code namespace:path}, lower case, without {@code #}, metadata or properties. */
    public final String id;
    public final boolean tag;
    public final boolean required;
    /** The metadata after {@code @}, or {@link #ANY}. */
    public final int meta;
    /** The text between {@code [} and {@code ]}, or null. */
    @Nullable
    public final String properties;
    /** Where it was read, for the log. */
    public final String source;

    private TagEntry(String id, boolean tag, boolean required, int meta, @Nullable String properties, String source) {
        this.id = id;
        this.tag = tag;
        this.required = required;
        this.meta = meta;
        this.properties = properties;
        this.source = source;
    }

    /**
     * @param text {@code ns:path}, {@code #ns:path}, {@code ns:path@3}, {@code ns:path[k=v]}; no namespace is
     *             {@code minecraft:}
     */
    public static TagEntry parse(String text, boolean required, String source) {
        String s = text.trim();
        boolean tag = s.startsWith("#");
        if (tag) {
            s = s.substring(1);
        }
        int meta = ANY;
        String props = null;
        int bracket = s.indexOf('[');
        int at = s.indexOf('@');
        if (bracket >= 0) {
            if (!s.endsWith("]")) {
                throw new IllegalArgumentException("unclosed [ in " + text);
            }
            props = s.substring(bracket + 1, s.length() - 1).trim();
            s = s.substring(0, bracket);
        } else if (at >= 0) {
            String m = s.substring(at + 1).trim();
            meta = "*".equals(m) ? ANY : Integer.parseInt(m);
            if (meta < ANY) {
                throw new IllegalArgumentException("negative metadata in " + text);
            }
            s = s.substring(0, at);
        }
        if (tag && (meta != ANY || props != null)) {
            throw new IllegalArgumentException("a tag reference takes no metadata: " + text);
        }
        s = s.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) {
            throw new IllegalArgumentException("empty id");
        }
        String id = s.indexOf(':') < 0 ? "minecraft:" + s : s;
        return new TagEntry(id, tag, required, meta, props == null || props.isEmpty() ? null : props, source);
    }

    /** A {@code values} element: a string, or an object with {@code id} and {@code required}. */
    public static TagEntry read(JsonElement e, String source) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            boolean required = !o.has("required") || o.get("required").getAsBoolean();
            return parse(o.get("id").getAsString(), required, source);
        }
        return parse(e.getAsString(), true, source);
    }

    @Override
    public String toString() {
        return (this.tag ? "#" : "") + this.id + (this.meta != ANY ? "@" + this.meta : "")
                + (this.properties != null ? "[" + this.properties + "]" : "");
    }
}
