package com.exiledradio.backportcore.client.modernpacks;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A resource pack made for 1.13 or later, read as 1.12.2 expects (see docs/RESOURCE_PACKS.md):
 * <ul>
 * <li>1.12.2's texture names are answered from the pack's later names ({@link PackNames}), when the pack's file still
 * fits 1.12.2's models; the pack's own files under 1.12.2's names win;</li>
 * <li>a backport's block and item textures are answered from the pack's vanilla texture of the same name
 * ({@link BackportTextures});</li>
 * <li>{@code lang/<code>.json} is served as {@code lang/<code>.lang}, and {@code sounds.json} with renamed sound events
 * under 1.12.2's names;</li>
 * <li>the overlay directories that apply to the pack's newest format are read before the pack's root;</li>
 * <li>block states, models, shaders and everything else 1.12.2 reads differently are left out.</li>
 * </ul>
 * The pack's own name, metadata and icon are its wrapped pack's.
 */
@SideOnly(Side.CLIENT)
final class ModernPack implements IResourcePack, Closeable {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** The top-level folders of a namespace a modern pack is read for; anything else (models, blockstates, shaders...) is not. */
    private static final String[] SERVED = {"textures/", "sounds/", "lang/", "texts/"};
    private static final Set<String> SERVED_FILES = new HashSet<>(java.util.Arrays.asList("sounds.json", "font/glyph_sizes.bin"));

    final IResourcePack wrapped;
    final int format;
    final int newest;
    final int line;
    private final List<String> overlays;
    private final Files files;
    private final Set<String> domains = new HashSet<>();

    private ModernPack(IResourcePack wrapped, Files files, JsonObject root, JsonObject pack) {
        this.wrapped = wrapped;
        this.files = files;
        this.format = PackMeta.format(pack);
        this.newest = Math.max(format, PackMeta.newest(pack));
        this.line = PackNames.line(newest);
        this.overlays = PackMeta.overlays(root, newest);
        domains.addAll(files.domains(""));
        for (String dir : overlays) {
            domains.addAll(files.domains(dir + "/"));
        }
        if (domains.contains("minecraft")) {
            domains.addAll(BackportTextures.namespaces());
        }
    }

    /** @return a modern view of {@code pack}, or null when it is not a pack made for a later version */
    @Nullable
    static ModernPack of(IResourcePack pack, File file) {
        Files files = null;
        try {
            files = file.isDirectory() ? new Folder(file) : new Zip(file);
            if (!files.has("pack.mcmeta")) {
                files.close();
                return null;
            }
            JsonObject root;
            try (InputStream in = files.open("pack.mcmeta")) {
                root = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            JsonObject meta = root.getAsJsonObject("pack");
            if (meta == null || PackMeta.format(meta) <= PackMeta.OURS) {
                files.close();
                return null;
            }
            return new ModernPack(pack, files, root, meta);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Modern resource packs: could not read {} ({}); it is used as 1.12.2 reads it.", file.getName(), e.toString());
            if (files != null) {
                try {
                    files.close();
                } catch (IOException ignored) {
                    // nothing to do
                }
            }
            return null;
        }
    }

    // ---- lookups ----

    /** @return the file (path in the pack) that answers {@code assets/<ns>/<path>}, overlays first, or null */
    @Nullable
    private String find(String ns, String path) {
        String file = "assets/" + ns + "/" + path;
        for (int i = overlays.size() - 1; i >= 0; i--) {
            String in = overlays.get(i) + "/" + file;
            if (files.has(in)) {
                return in;
            }
        }
        return files.has(file) ? file : null;
    }

    private static boolean served(String path) {
        if (SERVED_FILES.contains(path)) {
            return true;
        }
        for (String s : SERVED) {
            if (path.startsWith(s)) {
                return true;
            }
        }
        return false;
    }

    /** What answers a location: a file of the pack, and how it is turned into 1.12.2's. */
    private static final class Answer {
        final String file;
        final char kind; // r: as is, l: lang json, s: sounds.json

        Answer(String file, char kind) {
            this.file = file;
            this.kind = kind;
        }
    }

    /** Every location a view answers from another file is logged once: at debug, or at info with {@code -Dbackportcore.modernpacks.log=true}. */
    private static final boolean LOG = Boolean.getBoolean("backportcore.modernpacks.log");
    private final Set<String> logged = java.util.Collections.synchronizedSet(new HashSet<String>());

    @Nullable
    private Answer answer(ResourceLocation location) {
        Answer a = answer0(location);
        if (a != null && logged.add(location.toString())) {
            String asIs = "assets/" + location.getNamespace() + "/" + location.getPath();
            if (!a.file.equals(asIs) || a.kind != 'r') {
                BackportCore.LOGGER.log(LOG ? org.apache.logging.log4j.Level.INFO : org.apache.logging.log4j.Level.DEBUG,
                        "Modern resource packs: {} {} <- {}{}", getPackName(), location, a.file,
                        a.kind == 'l' ? " (lang json)" : a.kind == 's' ? " (sounds renamed)" : "");
            }
        }
        return a;
    }

    @Nullable
    private Answer answer0(ResourceLocation location) {
        String ns = location.getNamespace();
        String path = location.getPath();
        if (!served(path)) {
            return null;
        }
        if (path.startsWith("lang/") && path.endsWith(".lang")) {
            String f = find(ns, path);
            if (f != null) {
                return new Answer(f, 'r');
            }
            f = find(ns, path.substring(0, path.length() - 5) + ".json");
            return f == null ? null : new Answer(f, 'l');
        }
        if (path.equals("sounds.json")) {
            String f = find(ns, path);
            return f == null ? null : new Answer(f, ns.equals("minecraft") ? 's' : 'r');
        }
        if (path.startsWith("textures/")) {
            String f = texture(ns, path);
            return f == null ? null : new Answer(f, 'r');
        }
        String f = find(ns, path);
        return f == null ? null : new Answer(f, 'r');
    }

    /** @return the pack's file for a 1.12.2 texture or its {@code .mcmeta}, or null */
    @Nullable
    private String texture(String ns, String path) {
        boolean meta = path.endsWith(".png.mcmeta");
        if (!meta && !path.endsWith(".png")) {
            return find(ns, path);
        }
        String name = path.substring("textures/".length(), path.length() - (meta ? ".png.mcmeta".length() : ".png".length()));
        String base = textureBase(ns, name);
        if (base == null) {
            return null;
        }
        return meta ? find(base.substring(0, base.indexOf(':')), "textures/" + base.substring(base.indexOf(':') + 1) + ".png.mcmeta")
                : find(base.substring(0, base.indexOf(':')), "textures/" + base.substring(base.indexOf(':') + 1) + ".png");
    }

    /** @return {@code namespace:name} of the pack's image that serves texture {@code ns:name}, or null */
    @Nullable
    private String textureBase(String ns, String name) {
        if (!ns.equals("minecraft")) {
            if (find(ns, "textures/" + name + ".png") != null) {
                return ns + ":" + name;
            }
            for (String vanilla : BackportTextures.vanillaNames(ns, name)) {
                String b = vanillaBase(vanilla);
                if (b != null) {
                    return b;
                }
            }
            return null;
        }
        List<PackNames.Name> names = PackNames.texture(name);
        if (names == null) {
            return find(ns, "textures/" + name + ".png") != null ? ns + ":" + name : null;
        }
        boolean usedLater = false;
        for (PackNames.Name n : names) {
            usedLater |= n.name.equals(name);
        }
        // A name only 1.12.2 used: the pack has it on purpose, for 1.12.2.
        if (!usedLater && find(ns, "textures/" + name + ".png") != null) {
            return ns + ":" + name;
        }
        for (PackNames.Name n : names) {
            if (n.fits(line) && find(ns, "textures/" + n.name + ".png") != null) {
                return ns + ":" + n.name;
            }
        }
        return null;
    }

    /** @return {@code minecraft:name} when the pack has vanilla texture {@code name} (a later version's name) and it fits */
    @Nullable
    private String vanillaBase(String name) {
        if (find("minecraft", "textures/" + name + ".png") == null) {
            return null;
        }
        return "minecraft:" + name;
    }

    // ---- IResourcePack ----

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        Answer a = answer(location);
        if (a == null) {
            throw new FileNotFoundException(location.toString());
        }
        switch (a.kind) {
            case 'l':
                return lang(a.file);
            case 's':
                return sounds(a.file);
            default:
                return files.open(a.file);
        }
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        try {
            return answer(location) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public Set<String> getResourceDomains() {
        return domains;
    }

    @Nullable
    @Override
    public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) throws IOException {
        return wrapped.getPackMetadata(serializer, section);
    }

    @Override
    public BufferedImage getPackImage() throws IOException {
        return wrapped.getPackImage();
    }

    @Override
    public String getPackName() {
        return wrapped.getPackName();
    }

    @Override
    public void close() throws IOException {
        files.close();
    }

    @Override
    public String toString() {
        return "ModernPack[" + getPackName() + ", format " + format + (newest != format ? "-" + newest : "") + ", read as "
                + PackNames.lineName(line) + (overlays.isEmpty() ? "" : ", overlays " + overlays) + "]";
    }

    // ---- conversions ----

    private JsonElement json(String file) throws IOException {
        try (InputStream in = files.open(file)) {
            return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    /** {@code lang/<code>.json} as 1.12.2's {@code key=value} lines. Keys are kept: those 1.12.2 shares take effect. */
    private InputStream lang(String file) throws IOException {
        StringBuilder out = new StringBuilder();
        JsonElement j = json(file);
        if (j.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : j.getAsJsonObject().entrySet()) {
                if (e.getValue().isJsonPrimitive() && e.getKey().indexOf('=') < 0) {
                    out.append(e.getKey()).append('=').append(e.getValue().getAsString().replace('\n', ' ').replace("\r", ""))
                            .append('\n');
                }
            }
        }
        return new ByteArrayInputStream(out.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** {@code sounds.json} with every sound event a later version renamed under 1.12.2's name. */
    private InputStream sounds(String file) throws IOException {
        JsonElement j = json(file);
        if (j.isJsonObject()) {
            JsonObject out = new JsonObject();
            for (Map.Entry<String, JsonElement> e : j.getAsJsonObject().entrySet()) {
                String name = PackNames.sound(e.getKey());
                // The pack's own entry under 1.12.2's name, if it has one, wins over a renamed one.
                if (!name.equals(e.getKey()) && j.getAsJsonObject().has(name)) {
                    continue;
                }
                JsonElement v = e.getValue();
                if (v.isJsonObject() && v.getAsJsonObject().get("sounds") instanceof JsonArray) {
                    for (JsonElement s : v.getAsJsonObject().getAsJsonArray("sounds")) {
                        if (s.isJsonObject() && s.getAsJsonObject().has("type") && "event".equals(s.getAsJsonObject().get("type").getAsString())) {
                            s.getAsJsonObject().addProperty("name", PackNames.sound(s.getAsJsonObject().get("name").getAsString()));
                        }
                    }
                }
                out.add(name, v);
            }
            j = out;
        }
        return new ByteArrayInputStream(GSON.toJson(j).getBytes(StandardCharsets.UTF_8));
    }

    // ---- the pack's files ----

    private interface Files extends Closeable {
        boolean has(String path);

        InputStream open(String path) throws IOException;

        /** @return the namespaces under {@code <prefix>assets/} */
        Set<String> domains(String prefix);
    }

    private static final class Zip implements Files {
        private final ZipFile zip;
        private final Set<String> names = new HashSet<>();

        Zip(File file) throws IOException {
            zip = new ZipFile(file);
            Enumeration<? extends ZipEntry> e = zip.entries();
            while (e.hasMoreElements()) {
                ZipEntry z = e.nextElement();
                if (!z.isDirectory()) {
                    names.add(z.getName());
                }
            }
        }

        @Override
        public boolean has(String path) {
            return names.contains(path);
        }

        @Override
        public InputStream open(String path) throws IOException {
            ZipEntry e = zip.getEntry(path);
            if (e == null) {
                throw new FileNotFoundException(path);
            }
            return zip.getInputStream(e);
        }

        @Override
        public Set<String> domains(String prefix) {
            Set<String> out = new HashSet<>();
            String start = prefix + "assets/";
            for (String n : names) {
                if (n.startsWith(start)) {
                    int slash = n.indexOf('/', start.length());
                    if (slash > start.length()) {
                        out.add(n.substring(start.length(), slash));
                    }
                }
            }
            return out;
        }

        @Override
        public void close() throws IOException {
            zip.close();
        }
    }

    private static final class Folder implements Files {
        private final File root;

        Folder(File root) {
            this.root = root;
        }

        @Override
        public boolean has(String path) {
            return new File(root, path).isFile();
        }

        @Override
        public InputStream open(String path) throws IOException {
            return new FileInputStream(new File(root, path));
        }

        @Override
        public Set<String> domains(String prefix) {
            Set<String> out = new HashSet<>();
            File[] dirs = new File(root, prefix + "assets").listFiles(File::isDirectory);
            if (dirs != null) {
                for (File d : dirs) {
                    out.add(d.getName());
                }
            }
            return out;
        }

        @Override
        public void close() {
        }
    }

    static List<String> describe(List<ModernPack> packs) {
        List<String> out = new ArrayList<>();
        for (ModernPack p : packs) {
            out.add(p.toString());
        }
        return out;
    }
}
