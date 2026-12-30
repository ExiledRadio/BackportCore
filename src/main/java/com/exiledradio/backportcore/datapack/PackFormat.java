package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.datapack.codec.Codec;
import com.exiledradio.backportcore.datapack.codec.Codecs;
import com.exiledradio.backportcore.datapack.codec.DecodeException;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

/**
 * A data pack format: a major number, and from 1.21.9 on a minor one ({@code 94.1}). Written in {@code pack.mcmeta}
 * as a number, or as {@code [major, minor]}.
 *
 * @since 1.8.0
 */
public final class PackFormat implements Comparable<PackFormat> {

    public final int major;
    public final int minor;

    public PackFormat(int major, int minor) {
        this.major = major;
        this.minor = minor;
    }

    public static PackFormat of(int major) {
        return new PackFormat(major, 0);
    }

    /** A number ({@code 48}) or {@code [major]} / {@code [major, minor]}. */
    public static final Codec<PackFormat> CODEC = (json, path) -> {
        if (json.isJsonArray()) {
            JsonArray a = json.getAsJsonArray();
            if (a.size() < 1 || a.size() > 2) {
                throw new DecodeException(path, "expected [major] or [major, minor]");
            }
            int major = number(a.get(0), Codecs.index(path, 0));
            int minor = a.size() > 1 ? number(a.get(1), Codecs.index(path, 1)) : 0;
            return new PackFormat(major, minor);
        }
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
            // Today's Codec.INT takes any number's intValue: Smelting Plus writes "pack_format": 94.1, read as 94.
            return of(json.getAsNumber().intValue());
        }
        return of(Codecs.INT.decode(json, path));
    };

    /** Today's Codec.INT: any number, as its intValue (94.1 is 94). */
    private static int number(JsonElement e, String path) throws DecodeException {
        return e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsNumber().intValue() : Codecs.INT.decode(e, path);
    }

    @Override
    public int compareTo(PackFormat o) {
        return this.major != o.major ? Integer.compare(this.major, o.major) : Integer.compare(this.minor, o.minor);
    }

    public boolean isAfter(PackFormat o) {
        return compareTo(o) > 0;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PackFormat && compareTo((PackFormat) o) == 0;
    }

    @Override
    public int hashCode() {
        return this.major * 31 + this.minor;
    }

    /** {@code 48}, or {@code 94.1} once formats have minor numbers (82 on) */
    @Override
    public String toString() {
        return this.minor == 0 && this.major < 82 ? Integer.toString(this.major) : this.major + "." + this.minor;
    }

    /** Formats from {@code min} to {@code max}, both included. */
    public static final class Range {
        public final PackFormat min;
        public final PackFormat max;

        public Range(PackFormat min, PackFormat max) {
            this.min = min.compareTo(max) <= 0 ? min : max;
            this.max = min.compareTo(max) <= 0 ? max : min;
        }

        /**
         * A number, {@code [min, max]}, or {@code {"min_inclusive", "max_inclusive"}} (1.20.2 to 1.21.8), or an
         * overlay's {@code {"min_format", "max_format"}} (1.21.9 on).
         */
        public static final Codec<Range> CODEC = (json, path) -> {
            if (json.isJsonObject()) {
                Codecs.Fields f = Codecs.Fields.of(json, path);
                if (f.has("min_format") || f.has("max_format")) {
                    PackFormat min = f.required("min_format", PackFormat.CODEC);
                    return new Range(min, f.optional("max_format", PackFormat.CODEC, min));
                }
                return new Range(f.required("min_inclusive", PackFormat.CODEC), f.required("max_inclusive", PackFormat.CODEC));
            }
            if (json.isJsonArray() && json.getAsJsonArray().size() == 2) {
                JsonArray a = json.getAsJsonArray();
                // supported_formats' [min, max] of whole formats.
                int x = Codecs.INT.decode(a.get(0), Codecs.index(path, 0));
                int y = Codecs.INT.decode(a.get(1), Codecs.index(path, 1));
                return new Range(of(x), of(y));
            }
            PackFormat one = PackFormat.CODEC.decode(json, path);
            return new Range(one, one);
        };

        public boolean contains(PackFormat f) {
            return f.compareTo(this.min) >= 0 && f.compareTo(this.max) <= 0;
        }

        @Override
        public String toString() {
            return this.min.equals(this.max) ? this.min.toString() : this.min + "-" + this.max;
        }
    }
}
