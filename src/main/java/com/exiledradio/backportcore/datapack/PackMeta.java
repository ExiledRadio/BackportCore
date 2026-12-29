package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.datapack.codec.Codec;
import com.exiledradio.backportcore.datapack.codec.Codecs;
import com.exiledradio.backportcore.datapack.codec.DecodeException;

import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.google.gson.JsonElement;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * A pack's {@code pack.mcmeta}: its formats ({@code pack_format}, 1.20.2's {@code supported_formats}, 1.21.9's
 * {@code min_format}/{@code max_format}), its {@code overlays} and its {@code filter}.
 *
 * @since 1.8.0
 */
public final class PackMeta {

    /** The pack's {@code description} as written (a string or a text component), or null. */
    @Nullable
    public final JsonElement description;
    @Nullable
    public final PackFormat packFormat;
    @Nullable
    public final PackFormat.Range supported;
    @Nullable
    public final PackFormat minFormat;
    @Nullable
    public final PackFormat maxFormat;
    public final List<Overlay> overlays;
    public final List<Filter> filters;
    /** Fields of {@code pack} Core does not know, for the report. */
    public final List<String> unknown;

    private PackMeta(@Nullable JsonElement description, @Nullable PackFormat packFormat, @Nullable PackFormat.Range supported,
            @Nullable PackFormat minFormat, @Nullable PackFormat maxFormat, List<Overlay> overlays, List<Filter> filters,
            List<String> unknown) {
        this.description = description;
        this.packFormat = packFormat;
        this.supported = supported;
        this.minFormat = minFormat;
        this.maxFormat = maxFormat;
        this.overlays = overlays;
        this.filters = filters;
        this.unknown = unknown;
    }

    /** No {@code pack.mcmeta}: a mod jar's {@code data/}. */
    public static final PackMeta NONE = new PackMeta(null, null, null, null, null, Collections.<Overlay>emptyList(),
            Collections.<Filter>emptyList(), Collections.<String>emptyList());

    /** One overlay: a folder beside {@code data/} whose files apply when the claimed format is in range. */
    public static final class Overlay {
        public final PackFormat.Range formats;
        public final String directory;

        Overlay(PackFormat.Range formats, String directory) {
            this.formats = formats;
            this.directory = directory;
        }

        @Override
        public String toString() {
            return this.directory + " (" + this.formats + ")";
        }
    }

    /** A {@code filter.block} entry: hides lower packs' files whose namespace and path match. */
    public static final class Filter {
        @Nullable
        final Pattern namespace;
        @Nullable
        final Pattern path;
        final String text;

        Filter(@Nullable Pattern namespace, @Nullable Pattern path, String text) {
            this.namespace = namespace;
            this.path = path;
            this.text = text;
        }

        /**
         * @param ns   the file's namespace
         * @param rest its path inside the namespace ({@code recipe/stick.json})
         */
        public boolean matches(String ns, String rest) {
            return (this.namespace == null || this.namespace.matcher(ns).matches())
                    && (this.path == null || this.path.matcher(rest).matches());
        }

        /** @param dataPath {@code data/<ns>/<rest>}; anything else never matches */
        public boolean matchesDataPath(String dataPath) {
            if (!dataPath.startsWith("data/")) {
                return false;
            }
            int slash = dataPath.indexOf('/', 5);
            return slash > 5 && matches(dataPath.substring(5, slash), dataPath.substring(slash + 1));
        }

        @Override
        public String toString() {
            return this.text;
        }
    }

    private static final Codec<Pattern> PATTERN = (json, path) -> {
        String s = Codecs.STRING.decode(json, path);
        try {
            return Pattern.compile(s);
        } catch (PatternSyntaxException e) {
            throw new DecodeException(path, "bad pattern: " + e.getDescription());
        }
    };

    private static final Codec<Overlay> OVERLAY = (json, path) -> {
        Codecs.Fields f = Codecs.Fields.of(json, path);
        String dir = f.required("directory", Codecs.STRING);
        if (!dir.matches("[a-z0-9_.-]+")) {
            throw new DecodeException(Codecs.field(path, "directory"), "not a folder name: " + dir);
        }
        PackFormat.Range formats = f.has("formats") ? f.required("formats", PackFormat.Range.CODEC) : PackFormat.Range.CODEC.decode(json, path);
        return new Overlay(formats, dir);
    };

    private static final Codec<Filter> FILTER = (json, path) -> {
        Codecs.Fields f = Codecs.Fields.of(json, path);
        Pattern ns = f.optional("namespace", PATTERN, null);
        Pattern p = f.optional("path", PATTERN, null);
        return new Filter(ns, p, "namespace=" + (ns == null ? "*" : ns.pattern()) + " path=" + (p == null ? "*" : p.pattern()));
    };

    /** The whole {@code pack.mcmeta}. */
    public static final Codec<PackMeta> CODEC = (json, path) -> {
        Codecs.Fields root = Codecs.Fields.of(json, path);
        Codecs.Fields pack = Codecs.Fields.of(root.required("pack", Codecs.ANY), Codecs.field(path, "pack"));
        JsonElement description = pack.optional("description", Codecs.ANY, null);
        PackFormat format = pack.optional("pack_format", PackFormat.CODEC, null);
        PackFormat.Range supported = pack.optional("supported_formats", PackFormat.Range.CODEC, null);
        PackFormat min = pack.optional("min_format", PackFormat.CODEC, null);
        PackFormat max = pack.optional("max_format", PackFormat.CODEC, null);
        if (format == null && supported == null && min == null) {
            throw new DecodeException(Codecs.field(path, "pack"), "no pack_format, supported_formats or min_format");
        }
        List<Overlay> overlays = Collections.emptyList();
        if (root.has("overlays")) {
            Codecs.Fields o = Codecs.Fields.of(root.required("overlays", Codecs.ANY), Codecs.field(path, "overlays"));
            overlays = o.required("entries", Codecs.list(OVERLAY));
        }
        List<Filter> filters = Collections.emptyList();
        if (root.has("filter")) {
            Codecs.Fields fl = Codecs.Fields.of(root.required("filter", Codecs.ANY), Codecs.field(path, "filter"));
            filters = fl.required("block", Codecs.list(FILTER));
        }
        return new PackMeta(description, format, supported, min, max, overlays, filters,
                pack.unknown("description", "pack_format", "supported_formats", "min_format", "max_format"));
    };

    /**
     * @return the format the pack's base files are read at: the lowest it states, since a pack that spans versions is
     *         written for the oldest; null when it states none (no {@code pack.mcmeta})
     */
    @Nullable
    public PackFormat baseFormat() {
        PackFormat low = null;
        for (PackFormat f : new PackFormat[] {this.packFormat, this.supported == null ? null : this.supported.min, this.minFormat}) {
            if (f != null && (low == null || f.compareTo(low) < 0)) {
                low = f;
            }
        }
        return low;
    }

    /** @return the newest format the pack says it is for, or null when it states none */
    @Nullable
    public PackFormat newestFormat() {
        PackFormat high = null;
        for (PackFormat f : new PackFormat[] {this.packFormat, this.supported == null ? null : this.supported.max, this.maxFormat}) {
            if (f != null && (high == null || f.compareTo(high) > 0)) {
                high = f;
            }
        }
        return high;
    }

    /** @return the overlays that apply when Core claims {@code claimed}, in file order (later ones on top) */
    public List<Overlay> overlaysFor(PackFormat claimed) {
        List<Overlay> out = new ArrayList<Overlay>();
        for (Overlay o : this.overlays) {
            if (o.formats.contains(claimed)) {
                out.add(o);
            }
        }
        return out;
    }

    /** @return the description as today's game shows it, with its colors and fallbacks (empty when there is none) */
    public ITextComponent descriptionComponent() {
        return this.description == null ? new TextComponentString("")
                : Texts.build(this.description);
    }

    /** @return the description as plain text, for lists */
    public String descriptionText() {
        return descriptionComponent().getUnformattedText();
    }
}
