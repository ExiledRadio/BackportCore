package com.exiledradio.backportcore.client.modernpacks;

import org.apache.commons.io.IOUtils;
import org.apache.logging.log4j.Level;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.GameVersion;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;

import net.minecraft.client.resources.AbstractResourcePack;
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
 * <li>the pack's block states and block models are read as 1.12.2's ({@link ModernBlockModels}), for the blocks it
 * draws its own way;</li>
 * <li>shaders and post effects are there for Core only ({@link ModernPacks#shaderFile}): 1.12.2 would read them
 * wrong;</li>
 * <li>everything else 1.12.2 reads differently is left out.</li>
 * </ul>
 * The pack's own name, metadata and icon are its wrapped pack's.
 */
@SideOnly(Side.CLIENT)
public final class ModernPack extends AbstractResourcePack implements Closeable {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** The top-level folders of a namespace a modern pack is read for; anything else (models, blockstates, shaders...) is not. */
    private static final String[] SERVED = {"textures/", "sounds/", "lang/", "texts/"};
    /**
     * The textures banner and shield patterns are painted over: 1.12.2 paints into an image of the base's own type, so
     * a palette PNG (as packs optimized with oxipng ship) turns every dye into its nearest palette color. The masks
     * themselves are skipped unless 8 bit RGBA.
     */
    private static final Set<String> PATTERN_BASES = new HashSet<>(Arrays.asList(
            "entity/banner_base", "entity/shield_base", "entity/shield_base_nopattern"));
    private static final Set<String> SERVED_FILES = new HashSet<>(Arrays.asList("sounds.json", "font/glyph_sizes.bin"));

    final IResourcePack wrapped;
    final int format;
    final int newest;
    final int line;
    private final List<String> overlays;
    private final Files files;
    private final Set<String> domains = new HashSet<>();
    private final ModernFonts fonts = new ModernFonts(this);

    private ModernPack(IResourcePack wrapped, File file, Files files, JsonObject root, JsonObject pack) {
        // A file pack to OptiFine, which lists a pack's own files (optifine/ctm/...) and reads each through the view.
        super(file);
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
            return new ModernPack(pack, file, files, root, meta);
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
    String find(String ns, String path) {
        String file = "assets/" + ns + "/" + path;
        for (int i = overlays.size() - 1; i >= 0; i--) {
            String in = overlays.get(i) + "/" + file;
            if (files.has(in)) {
                return in;
            }
        }
        return files.has(file) ? file : null;
    }

    private static final String MODELS = "models/" + ModernBlockModels.PREFIX;
    private static final String ITEM_MODELS = "models/item/";
    /** OptiFine's folders: connected and custom item textures, colormaps, skies ... */
    private static final String[] OPTIFINE = {"optifine/", "mcpatcher/"};

    private static boolean served(String path) {
        for (String o : OPTIFINE) {
            if (path.startsWith(o)) {
                return true;
            }
        }
        if (SERVED_FILES.contains(path) || path.endsWith(".json")
                && (path.startsWith("blockstates/") || path.startsWith(MODELS) || path.startsWith(ITEM_MODELS))) {
            return true;
        }
        for (String s : SERVED) {
            if (path.startsWith(s)) {
                return true;
            }
        }
        return ModernPacks.readingShaders() && (path.startsWith("shaders/") || path.startsWith("post_effect/"));
    }

    /** What answers a location: a file of the pack, and how it is turned into 1.12.2's. */
    private static final class Answer {
        final String file;
        // r: as is, l: lang json, s: sounds.json, c: rebuilt from a layout, m: pattern mask, a: as RGBA,
        // b: a block state built from today's, o: the pack's model translated, v: vanilla's newest model translated
        final char kind;
        @Nullable
        final PackNames.Layout layout;

        Answer(String file, char kind) {
            this(file, kind, null);
        }

        Answer(String file, char kind, @Nullable PackNames.Layout layout) {
            this.file = file;
            this.kind = kind;
            this.layout = layout;
        }
    }

    /** Every location a view answers from another file is logged once: at debug, or at info with {@code -Dbackportcore.modernpacks.log=true}. */
    private static final boolean LOG = Boolean.getBoolean("backportcore.modernpacks.log");
    private final Set<String> logged = Collections.synchronizedSet(new HashSet<String>());

    @Nullable
    private Answer answer(ResourceLocation location) {
        Answer a = answer0(location);
        if (a != null && logged.add(location.toString())) {
            String asIs = "assets/" + location.getNamespace() + "/" + location.getPath();
            if (!a.file.equals(asIs) || a.kind != 'r') {
                BackportCore.LOGGER.log(LOG ? Level.INFO : Level.DEBUG,
                        "Modern resource packs: {} {} <- {}{}", getPackName(), location, a.file,
                        a.kind == 'l' ? " (lang json)" : a.kind == 's' ? " (sounds renamed)" : a.kind == 'c' ? " (rebuilt in 1.12.2's layout)"
                                : a.kind == 'm' ? " (pattern mask)" : a.kind == 'a' ? " (as RGBA)" : a.kind == 'b' ? " (block state from today's)"
                                : a.kind == 'o' ? " (model translated)" : a.kind == 'v' ? " (vanilla's newest model, translated)" : "");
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
        if (path.startsWith("blockstates/")) {
            String file = path.substring("blockstates/".length(), path.length() - ".json".length());
            return ns.equals("minecraft") && customizes(file) ? new Answer("blockstates/" + file + ".json (today's)", 'b') : null;
        }
        if (path.startsWith(OPTIFINE[0]) || path.startsWith(OPTIFINE[1])) {
            String f = find(ns, path);
            if (f == null) {
                // OptiFine 1.12.2 reads mcpatcher/, where packs since 1.13 have optifine/ (and the other way round).
                f = path.startsWith(OPTIFINE[1]) ? find(ns, OPTIFINE[0] + path.substring(OPTIFINE[1].length()))
                        : find(ns, OPTIFINE[1] + path.substring(OPTIFINE[0].length()));
            }
            return f == null ? null : new Answer(f, path.endsWith(".properties") ? 'P' : 'r');
        }
        if (path.startsWith(ITEM_MODELS)) {
            String item = ns.equals("minecraft") ? ModernItemModels.modern(path.substring(ITEM_MODELS.length(), path.length() - ".json".length())) : null;
            return item != null && customizesItem(item) ? new Answer("items/" + item + ".json (today's)", 'i') : null;
        }
        if (path.startsWith(MODELS)) {
            String model = path.substring(MODELS.length(), path.length() - ".json".length());
            if (!ns.equals("minecraft")) {
                return null;
            }
            if (model.startsWith(COMPOSITE)) {
                return new Answer("composite " + model, 'K');
            }
            String f = own(model);
            if (f != null) {
                return new Answer(f, 'o');
            }
            return ModernBlockModels.vanillaModel(model) != null && !ModernPacks.belowOwns(this, ns, path)
                    ? new Answer("vanilla " + model, 'v') : null;
        }
        if (path.startsWith("lang/") && path.endsWith(".lang")) {
            String f = find(ns, path);
            if (f != null) {
                return new Answer(f, 'r');
            }
            f = find(ns, path.substring(0, path.length() - 5) + ".json");
            return f == null ? null : new Answer(f, 'l');
        }
        if (path.equals("font/glyph_sizes.bin") && ns.equals("minecraft")) {
            String f = find(ns, path);
            return f != null ? new Answer(f, 'r') : fontPages().isEmpty() ? null : new Answer("font providers", 'G');
        }
        if (path.equals("sounds.json")) {
            String f = find(ns, path);
            return f == null ? null : new Answer(f, ns.equals("minecraft") ? 's' : 'r');
        }
        if (path.startsWith("textures/")) {
            if (path.startsWith(SQUARE_TEXTURES)) {
                return ns.equals("minecraft") && path.endsWith(".png") ? new Answer(path, 'q') : null;
            }
            if (ns.equals("minecraft") && path.endsWith(".png")) {
                String name = path.substring("textures/".length(), path.length() - ".png".length());
                if (name.equals("font/ascii")) {
                    return fonts.drawsAscii() ? new Answer("font providers", 'F') : null;
                }
                if (name.startsWith("font/unicode_page_") && fontPages().contains(name)) {
                    return new Answer("font providers", 'U');
                }
                String later = later(name);
                if (later != null) {
                    return new Answer(later, 'r');
                }
                Answer rebuilt = rebuilt(name);
                if (rebuilt != null) {
                    return rebuilt;
                }
                String f = texture(ns, path);
                int mask = PackNames.maskLine(name);
                return f == null ? null : new Answer(f, mask >= 0 ? (line >= mask ? 'm' : 'a') : PATTERN_BASES.contains(name) ? 'a' : 'r');
            }
            if (path.endsWith(".png")) {
                // A backport's texture whose vanilla counterpart a later line re-laid-out (its wood signs).
                String name = path.substring("textures/".length(), path.length() - ".png".length());
                for (String vanilla : BackportTextures.vanillaNames(ns, name)) {
                    Answer rebuilt = rebuilt(vanilla);
                    if (rebuilt != null) {
                        return rebuilt;
                    }
                }
            }
            String f = texture(ns, path);
            return f == null ? null : new Answer(f, 'r');
        }
        if (path.startsWith("sounds/") && path.endsWith(".ogg") && !ns.equals("minecraft")) {
            // A backport's sound: the pack's own file for it, else the pack's vanilla file of the same sound.
            String f = find(ns, path);
            if (f != null) {
                return new Answer(f, 'r');
            }
            for (String vanilla : BackportSounds.vanillaNames(ns, path.substring("sounds/".length(), path.length() - ".ogg".length()))) {
                f = find("minecraft", "sounds/" + vanilla + ".ogg");
                if (f != null) {
                    return new Answer(f, 'r');
                }
            }
            return null;
        }
        String f = find(ns, path);
        return f == null ? null : new Answer(f, 'r');
    }

    /**
     * @return the pack's later file for 1.12.2 texture {@code name}, served as it is for the later model Core draws
     *         ({@link ModernModels}), or null
     */
    @Nullable
    String later(String name) {
        ModernModels.Later l = ModernModels.claimed(name);
        if (l == null) {
            return null;
        }
        for (int i = 0; i < l.names.length; i++) {
            if (newest >= l.formats[i]) {
                String f = find("minecraft", "textures/" + l.names[i] + ".png");
                if (f != null) {
                    return f;
                }
            }
        }
        return null;
    }

    /** @return an answer rebuilding 1.12.2 texture {@code name} from the pack's re-laid-out files, when it has them all */
    @Nullable
    private Answer rebuilt(String name) {
        PackNames.Layout layout = PackNames.layout(name);
        if (layout == null || newest < layout.format) {
            return null;
        }
        String first = null;
        boolean own = false;
        for (PackNames.Copy c : layout.copies) {
            String f = source(c);
            own |= c.sources[0].equals(name);
            if (f == null && !layout.below) {
                return null;
            }
            if (first == null) {
                first = f;
            }
        }
        if (layout.below) {
            // A sheet 1.20.2 split up: rebuilt when the pack has any of its parts, unless the pack keeps the whole
            // sheet under its old name too (for older versions), which then serves as is.
            if (!own && find("minecraft", "textures/" + name + ".png") != null) {
                return null;
            }
            for (PackNames.Copy c : layout.copies) {
                if (first == null) {
                    first = source(c);
                }
            }
            if (first == null) {
                return null;
            }
        }
        return new Answer(first, 'c', layout);
    }

    /** @return the pack's file for a copy's source, under the first of its names the pack has, or null */
    @Nullable
    private String source(PackNames.Copy c) {
        for (String s : c.sources) {
            String f = find("minecraft", "textures/" + s + ".png");
            if (f != null) {
                return f;
            }
        }
        return null;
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
        // Water's later texture is gray: served, and tinted by today's biome colors (ModernWater).
        boolean water = ModernWater.TEXTURES.contains(name);
        for (PackNames.Name n : names) {
            if ((n.fits(line) || water) && find(ns, "textures/" + n.name + ".png") != null) {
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

    // ---- fonts ----

    private volatile Set<String> fontPages;

    /** @return the unicode pages ({@code font/unicode_page_XX}) rebuilt from the pack's font: those it draws and has no file for */
    private Set<String> fontPages() {
        Set<String> p = fontPages;
        if (p == null) {
            p = new HashSet<>();
            for (int page = 0; page < 256; page++) {
                String name = String.format("font/unicode_page_%02x", page);
                if (fonts.drawsPage(page) && texture("minecraft", "textures/" + name + ".png") == null) {
                    p.add(name);
                }
            }
            fontPages = p;
        }
        return p;
    }

    // ---- block states and models ----

    /** Block state files (1.12.2's) -> whether the pack draws a block of it its own way. */
    private final Map<String, Boolean> customizes = new ConcurrentHashMap<>();
    /** Models ({@link ModernBlockModels#ref}) -> whether the pack has it or a parent of it. */
    private final Map<String, Boolean> modelOwned = new ConcurrentHashMap<>();

    /** @return the pack's file of today's model {@code ns/path}, or null */
    @Nullable
    private String own(String model) {
        int slash = model.indexOf('/');
        return slash < 0 ? null : find(model.substring(0, slash), "models/" + model.substring(slash + 1) + ".json");
    }

    /** @return whether the pack has its own file for 1.12.2 location {@code ns:path} (a translated model) */
    boolean owns(String ns, String path) {
        return ns.equals("minecraft") && path.startsWith(MODELS) && path.endsWith(".json")
                && own(path.substring(MODELS.length(), path.length() - ".json".length())) != null;
    }

    /** Items (today's ids) -> whether the pack draws it its own way. */
    private final Map<String, Boolean> customizesItem = new ConcurrentHashMap<>();

    /** @return the pack's definition of item {@code id} (1.21.4's {@code items/}), else vanilla's newest */
    @Nullable
    private JsonObject itemDefinition(String id) {
        String f = find("minecraft", "items/" + id + ".json");
        if (f != null) {
            try {
                return json(f).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.warn("Modern resource packs: {} has an item model definition 1.12.2 cannot read ({}): {}", getPackName(), f, e.toString());
            }
        }
        return ModernItemModels.vanilla(id);
    }

    private boolean customizesItem(String id) {
        Boolean c = customizesItem.get(id);
        if (c == null) {
            c = Boolean.FALSE;
            JsonObject def = itemDefinition(id);
            if (def != null && ModernItemModels.itemModel(def, id) != null) {
                c = find("minecraft", "items/" + id + ".json") != null;
                for (String m : ModernItemModels.models(def, id)) {
                    if (c) {
                        break;
                    }
                    c = ownsModel(m, 0);
                }
                if (c && !texturesFound(def, id)) {
                    BackportCore.LOGGER.debug("Modern resource packs: {} draws {} with a texture no pack has; it keeps its 1.12.2 model",
                            getPackName(), id);
                    c = false;
                }
            }
            customizesItem.put(id, c);
        }
        return c;
    }

    private InputStream itemModel(String path) throws IOException {
        String id = ModernItemModels.modern(path.substring(ITEM_MODELS.length(), path.length() - ".json".length()));
        JsonObject def = id == null ? null : itemDefinition(id);
        JsonObject out = def == null ? null : ModernItemModels.itemModel(def, id);
        if (out == null) {
            throw new FileNotFoundException(path);
        }
        return new ByteArrayInputStream(GSON.toJson(out).getBytes(StandardCharsets.UTF_8));
    }

    /** @return the pack's block state of today's block {@code name}, else vanilla's newest */
    @Nullable
    private JsonObject modernState(String name) {
        int colon = name.indexOf(':');
        String f = find(name.substring(0, colon), "blockstates/" + name.substring(colon + 1) + ".json");
        if (f != null) {
            try {
                return json(f).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.warn("Modern resource packs: {} has a block state 1.12.2 cannot read ({}): {}", getPackName(), f, e.toString());
            }
        }
        return ModernBlockModels.vanillaState(name);
    }

    private boolean customizes(String file) {
        if (!ModernBlockModels.ready()) {
            return false;
        }
        Boolean c = customizes.get(file);
        if (c == null) {
            // The cauldron's water is today's gray water, tinted on today's models only.
            c = "cauldron".equals(file) && find("minecraft", "textures/block/water_still.png") != null;
            for (ModernBlockModels.State s : ModernBlockModels.states("minecraft", file)) {
                if (c) {
                    break;
                }
                int colon = s.modern.indexOf(':');
                if (find(s.modern.substring(0, colon), "blockstates/" + s.modern.substring(colon + 1) + ".json") != null) {
                    c = Boolean.TRUE;
                    break;
                }
                JsonObject state = ModernBlockModels.vanillaState(s.modern);
                if (state != null) {
                    for (String m : ModernBlockModels.models(state)) {
                        if (ownsModel(m, 0)) {
                            c = Boolean.TRUE;
                            break;
                        }
                    }
                }
                if (c) {
                    break;
                }
            }
            customizes.put(file, c);
        }
        return c;
    }

    /** @return whether the pack has model {@code m} ({@link ModernBlockModels#ref}) or one of its parents */
    private boolean ownsModel(String m, int depth) {
        Boolean o = modelOwned.get(m);
        if (o != null) {
            return o;
        }
        o = Boolean.FALSE;
        if (own(m) != null) {
            o = Boolean.TRUE;
        } else if (depth < 16) {
            JsonObject v = ModernBlockModels.vanillaModel(m);
            if (v != null && v.has("parent")) {
                String p = v.get("parent").getAsString();
                o = !p.contains("builtin/") && ownsModel(ModernBlockModels.ref(p), depth + 1);
            }
        }
        modelOwned.put(m, o);
        return o;
    }

    private InputStream blockState(String path) throws IOException {
        String file = path.substring("blockstates/".length(), path.length() - ".json".length());
        JsonObject out = ModernBlockModels.blockState(ModernBlockModels.states("minecraft", file), this::modernState);
        if (out == null) {
            throw new FileNotFoundException(path);
        }
        return new ByteArrayInputStream(GSON.toJson(out).getBytes(StandardCharsets.UTF_8));
    }

    private InputStream model(String path, boolean vanilla) throws IOException {
        String model = path.substring(MODELS.length(), path.length() - ".json".length());
        JsonObject in;
        if (vanilla) {
            in = ModernBlockModels.vanillaModel(model);
        } else {
            in = json(own(model)).getAsJsonObject();
        }
        if (in == null) {
            throw new FileNotFoundException(path);
        }
        JsonObject flat = flat(model);
        if (flat != null && square(flat)) {
            in = flat;
        }
        return new ByteArrayInputStream(GSON.toJson(ModernBlockModels.model(in, this::modelTexture)).getBytes(StandardCharsets.UTF_8));
    }

    // ---- models 1.12.2 cannot draw as written: entity skins in the atlas, composites ----

    private static final String COMPOSITE = ModernBlockModels.ref(ModernItemModels.COMPOSITE);
    /** A non-square texture a model draws, padded square: {@code textures/modernpack_square/<ns>/<path>.png}. */
    private static final String SQUARE = "modernpack_square/";
    private static final String SQUARE_TEXTURES = "textures/" + SQUARE;
    /** Texture locations (1.12.2's) -> width and height; 0, 0 when no pack has it; square when animated. */
    private final Map<String, int[]> sizes = new ConcurrentHashMap<>();

    /** @return model {@code ref} ({@link ModernBlockModels#ref}), the pack's own or vanilla's newest, as written */
    @Nullable
    private JsonObject raw(String ref) {
        String f = own(ref);
        if (f != null) {
            try {
                return json(f).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                return null;
            }
        }
        return ModernBlockModels.vanillaModel(ref);
    }

    /**
     * @return model {@code ref} with its parents merged in (today's names): the textures and display entries the nearest
     *         model sets, the nearest elements, a builtin parent kept; null when a parent is nowhere
     */
    @Nullable
    private JsonObject flat(String ref) {
        JsonObject out = new JsonObject();
        JsonObject textures = new JsonObject();
        JsonObject display = new JsonObject();
        String m = ref;
        for (int depth = 0; ; depth++) {
            JsonObject j = depth < 16 ? raw(m) : null;
            if (j == null) {
                return null;
            }
            for (Map.Entry<String, JsonElement> e : j.entrySet()) {
                String k = e.getKey();
                JsonObject into = "textures".equals(k) ? textures : "display".equals(k) ? display : null;
                if (into != null && e.getValue().isJsonObject()) {
                    for (Map.Entry<String, JsonElement> te : e.getValue().getAsJsonObject().entrySet()) {
                        if (!into.has(te.getKey())) {
                            into.add(te.getKey(), te.getValue());
                        }
                    }
                } else if (into == null && !"parent".equals(k) && !out.has(k)) {
                    out.add(k, e.getValue());
                }
            }
            if (!j.has("parent")) {
                break;
            }
            String p = j.get("parent").getAsString();
            if (p.contains("builtin/")) {
                out.addProperty("parent", p);
                break;
            }
            m = ModernBlockModels.ref(p);
        }
        out.add("textures", textures);
        if (display.entrySet().size() > 0) {
            out.add("display", display);
        }
        return out;
    }

    /** @return the texture a model's texture reference ({@code #name} or a name) comes to, or null */
    @Nullable
    static String resolve(JsonObject textures, String t) {
        for (int i = 0; i < 16 && t != null && t.startsWith("#"); i++) {
            JsonElement v = textures.get(t.substring(1));
            t = v == null ? null : v.isJsonObject() && v.getAsJsonObject().has("sprite") ? v.getAsJsonObject().get("sprite").getAsString()
                    : v.isJsonPrimitive() ? v.getAsString() : null;
        }
        return t == null || t.startsWith("#") ? null : t;
    }

    /** @return the 1.12.2 location a model's texture (today's name) is read from */
    private ResourceLocation legacyTexture(String name) {
        int c = name.indexOf(':');
        String l = modelTexture(c < 0 ? "minecraft" : name.substring(0, c), c < 0 ? name : name.substring(c + 1));
        int lc = l.indexOf(':');
        return new ResourceLocation(l.substring(0, lc), "textures/" + l.substring(lc + 1) + ".png");
    }

    @Nullable
    private BufferedImage image(ResourceLocation location) {
        try {
            if (resourceExists(location)) {
                try (InputStream in = getInputStream(location)) {
                    return ImageIO.read(in);
                }
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return ModernPacks.below(this, location);
    }

    private boolean textureExists(ResourceLocation location) {
        int[] known = sizes.get(location.toString());
        return known != null ? known[0] > 0 : resourceExists(location) || ModernPacks.belowExists(this, location);
    }

    private int[] size(ResourceLocation location) {
        int[] s = sizes.get(location.toString());
        if (s == null) {
            BufferedImage img = image(location);
            ResourceLocation meta = new ResourceLocation(location.getNamespace(), location.getPath() + ".mcmeta");
            s = img == null ? new int[] {0, 0}
                    : resourceExists(meta) || ModernPacks.belowExists(this, meta) ? new int[] {img.getWidth(), img.getWidth()}
                    : new int[] {img.getWidth(), img.getHeight()};
            sizes.put(location.toString(), s);
        }
        return s;
    }

    /**
     * Faces of a {@link #flat} model that draw a texture that is not square (an entity's skin, which today's atlas takes
     * and 1.12.2's refuses, drawing the whole model magenta) draw it padded square instead, their UVs scaled to match.
     *
     * @return whether any face changed
     */
    private boolean square(JsonObject flat) {
        if (!flat.has("elements") || !flat.get("elements").isJsonArray()) {
            return false;
        }
        JsonObject textures = flat.getAsJsonObject("textures");
        boolean changed = false;
        for (JsonElement el : flat.getAsJsonArray("elements")) {
            JsonObject faces = el.isJsonObject() && el.getAsJsonObject().has("faces") && el.getAsJsonObject().get("faces").isJsonObject()
                    ? el.getAsJsonObject().getAsJsonObject("faces") : null;
            if (faces == null) {
                continue;
            }
            for (Map.Entry<String, JsonElement> fe : faces.entrySet()) {
                JsonObject f = fe.getValue().isJsonObject() ? fe.getValue().getAsJsonObject() : null;
                String name = f == null || !f.has("texture") ? null : resolve(textures, f.get("texture").getAsString());
                if (name == null) {
                    continue;
                }
                ResourceLocation tex = legacyTexture(name);
                String p = tex.getPath();
                if (p.startsWith("textures/blocks/") || p.startsWith("textures/items/") || p.startsWith(SQUARE_TEXTURES)) {
                    continue;
                }
                int[] s = size(tex);
                if (s[0] == 0 || s[0] == s[1]) {
                    continue;
                }
                float su = s[0] >= s[1] ? 1.0F : (float) s[0] / s[1];
                float sv = s[1] >= s[0] ? 1.0F : (float) s[1] / s[0];
                float[] uv = uv(f, el.getAsJsonObject(), fe.getKey());
                JsonArray a = new JsonArray();
                a.add(uv[0] * su);
                a.add(uv[1] * sv);
                a.add(uv[2] * su);
                a.add(uv[3] * sv);
                f.add("uv", a);
                String key = "square_" + Integer.toHexString(tex.toString().hashCode());
                textures.addProperty(key, "minecraft:" + SQUARE + tex.getNamespace() + "/"
                        + p.substring("textures/".length(), p.length() - ".png".length()));
                f.addProperty("texture", "#" + key);
                changed = true;
            }
        }
        return changed;
    }

    /** A face's UVs: its own, else 1.12.2's default from the element's bounds (BlockPart's). */
    static float[] uv(JsonObject face, JsonObject el, String side) {
        if (face.has("uv") && face.get("uv").isJsonArray() && face.getAsJsonArray("uv").size() == 4) {
            JsonArray a = face.getAsJsonArray("uv");
            return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat()};
        }
        float[] from = vec(el, "from");
        float[] to = vec(el, "to");
        switch (side) {
            case "down":
                return new float[] {from[0], 16 - to[2], to[0], 16 - from[2]};
            case "up":
                return new float[] {from[0], from[2], to[0], to[2]};
            case "south":
                return new float[] {from[0], 16 - to[1], to[0], 16 - from[1]};
            case "west":
                return new float[] {from[2], 16 - to[1], to[2], 16 - from[1]};
            case "east":
                return new float[] {16 - to[2], 16 - to[1], 16 - from[2], 16 - from[1]};
            default:
                return new float[] {16 - to[0], 16 - to[1], 16 - from[0], 16 - from[1]};
        }
    }

    static float[] vec(JsonObject el, String key) {
        JsonArray a = el.has(key) && el.get(key).isJsonArray() ? el.getAsJsonArray(key) : null;
        return a == null || a.size() != 3 ? new float[3] : new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    /** {@code textures/modernpack_square/<ns>/<path>.png}: 1.12.2's texture {@code <ns>:<path>} padded square, at the top left. */
    private InputStream squared(String path) throws IOException {
        String rest = path.substring(SQUARE_TEXTURES.length());
        int slash = rest.indexOf('/');
        BufferedImage img = slash < 0 ? null : image(new ResourceLocation(rest.substring(0, slash), "textures/" + rest.substring(slash + 1)));
        if (img == null) {
            throw new FileNotFoundException(path);
        }
        int n = Math.max(img.getWidth(), img.getHeight());
        BufferedImage out = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return png(out);
    }

    /**
     * A composite item model (26.x draws several models as one: a minecart and its chest): 1.12.2 draws one model, so
     * the parts' elements are merged, each part's textures renamed apart, with the first part's display.
     */
    private InputStream composite(String path) throws IOException {
        String rest = path.substring(MODELS.length() + COMPOSITE.length(), path.length() - ".json".length());
        int slash = rest.lastIndexOf('/');
        String item = slash < 0 ? null : rest.substring(0, slash);
        JsonObject def = item == null ? null : itemDefinition(item);
        List<String> parts = def == null ? null : ModernItemModels.compositeParts(def, item, Integer.parseInt(rest.substring(slash + 1)));
        if (parts == null || parts.isEmpty()) {
            throw new FileNotFoundException(path);
        }
        JsonObject out = null;
        JsonObject textures = new JsonObject();
        JsonArray elements = new JsonArray();
        for (int i = 0; i < parts.size(); i++) {
            JsonObject f = flat(ModernBlockModels.ref(parts.get(i)));
            if (f == null || !f.has("elements") || !f.get("elements").isJsonArray()) {
                if (i == 0) {
                    // A sprite (builtin/generated) first: drawn alone, as before.
                    JsonObject alone = new JsonObject();
                    alone.addProperty("parent", "minecraft:" + ModernBlockModels.PREFIX + ModernBlockModels.ref(parts.get(0)));
                    return new ByteArrayInputStream(GSON.toJson(alone).getBytes(StandardCharsets.UTF_8));
                }
                continue;
            }
            square(f);
            String pre = "p" + i + "_";
            for (Map.Entry<String, JsonElement> te : f.getAsJsonObject("textures").entrySet()) {
                JsonElement v = te.getValue();
                textures.add(pre + te.getKey(), v.isJsonPrimitive() && v.getAsString().startsWith("#")
                        ? new JsonPrimitive("#" + pre + v.getAsString().substring(1)) : v);
            }
            for (JsonElement el : f.getAsJsonArray("elements")) {
                if (el.isJsonObject() && el.getAsJsonObject().has("faces") && el.getAsJsonObject().get("faces").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> fe : el.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                        JsonObject face = fe.getValue().isJsonObject() ? fe.getValue().getAsJsonObject() : null;
                        if (face != null && face.has("texture") && face.get("texture").getAsString().startsWith("#")) {
                            face.addProperty("texture", "#" + pre + face.get("texture").getAsString().substring(1));
                        }
                    }
                }
                elements.add(el);
            }
            if (out == null) {
                out = f;
            }
        }
        if (textures.has("p0_particle")) {
            textures.addProperty("particle", "#p0_particle");
        }
        out.add("textures", textures);
        out.add("elements", elements);
        return new ByteArrayInputStream(GSON.toJson(ModernBlockModels.model(out, this::modelTexture)).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * @return whether every texture the item's models draw is somewhere (the pack, a pack below, 1.12.2): a 26.x
     *         model drawing a texture 1.12.2 never had (a fish's skin) would draw magenta, so the item keeps its old look
     */
    private boolean texturesFound(JsonObject def, String id) {
        for (String m : ModernItemModels.models(def, id)) {
            JsonObject f = flat(m);
            if (f == null) {
                return false;
            }
            JsonObject textures = f.getAsJsonObject("textures");
            for (Map.Entry<String, JsonElement> te : textures.entrySet()) {
                String name = resolve(textures, "#" + te.getKey());
                if (name != null && !textureExists(legacyTexture(name))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** A model's texture: the pack's own under today's name, else 1.12.2's name for it (any pack may serve that), else today's. */
    private String modelTexture(String ns, String path) {
        if (find(ns, "textures/" + path + ".png") == null && ns.equals("minecraft")) {
            String legacy = PackNames.legacyTexture(path, line);
            if (legacy != null) {
                return "minecraft:" + legacy;
            }
        }
        return ns + ":" + path;
    }

    // ---- IResourcePack ----

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        Answer a = answer(location);
        if (a == null) {
            throw new FileNotFoundException(location.toString());
        }
        switch (a.kind) {
            case 'P': {
                String text;
                try (InputStream in = files.open(a.file)) {
                    text = new String(IOUtils.toByteArray(in), StandardCharsets.ISO_8859_1);
                }
                return new ByteArrayInputStream(OptiFineProperties.translate(location.getPath(), text, line).getBytes(StandardCharsets.ISO_8859_1));
            }
            case 'i':
                return itemModel(location.getPath());
            case 'F':
                return png(fonts.ascii(ModernPacks.below(this, location)));
            case 'U': {
                String p = location.getPath();
                int page = Integer.parseInt(p.substring(p.length() - ".png".length() - 2, p.length() - ".png".length()), 16);
                return png(fonts.page(page, ModernPacks.below(this, location)));
            }
            case 'G': {
                Set<String> pages = fontPages();
                return new ByteArrayInputStream(fonts.glyphSizes(ModernPacks.belowBytes(this, location),
                        page -> pages.contains(String.format("font/unicode_page_%02x", page))));
            }
            case 'b':
                return blockState(location.getPath());
            case 'o':
            case 'v':
                return model(location.getPath(), a.kind == 'v');
            case 'K':
                return composite(location.getPath());
            case 'q':
                return squared(location.getPath());
            case 'l':
                return lang(a.file);
            case 's':
                return sounds(a.file);
            case 'c':
                return rebuild(a.layout);
            case 'm':
                return mask(a.file);
            case 'a':
                return rgba(a.file);
            default:
                return a.file.endsWith(".png") ? pngFile(a.file) : files.open(a.file);
        }
    }

    /** The pack's own file by its path in the pack (AbstractResourcePack's), as it is. */
    @Override
    protected InputStream getInputStreamByName(String name) throws IOException {
        return files.open(name);
    }

    @Override
    protected boolean hasResourceName(String name) {
        return files.has(name);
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

    /** Adds {@code ns:path} of every {@code assets/<ns>/<folder><path><suffix>}, in any overlay. */
    void list(String folder, String suffix, Set<String> out) {
        for (String name : files.names()) {
            int assets = name.startsWith("assets/") ? 0 : name.indexOf("/assets/") + 1;
            if (assets == 0 && !name.startsWith("assets/") || !name.endsWith(suffix)) {
                continue;
            }
            String rest = name.substring(assets + "assets/".length());
            int slash = rest.indexOf('/');
            if (slash > 0 && rest.startsWith(folder, slash + 1)) {
                out.add(rest.substring(0, slash) + ":" + rest.substring(slash + 1 + folder.length(), rest.length() - suffix.length()));
            }
        }
    }

    /** @return the newest pack format the pack says it supports */
    public int newestFormat() {
        return newest;
    }

    /** @return the version this pack is read as (its newest format's), or null when that is not a version */
    @Nullable
    GameVersion madeFor() {
        try {
            return GameVersion.parse(PackNames.lineName(line));
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public String toString() {
        return "ModernPack[" + getPackName() + ", format " + format + (newest != format ? "-" + newest : "") + ", read as "
                + PackNames.lineName(line) + (overlays.isEmpty() ? "" : ", overlays " + overlays) + "]";
    }

    // ---- conversions ----

    JsonElement json(String file) throws IOException {
        try (InputStream in = files.open(file)) {
            // Through a JsonReader, as today's game: what follows the value in its file does not matter.
            return new JsonParser().parse(new JsonReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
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

    BufferedImage image(String file) throws IOException {
        try (InputStream in = files.open(file)) {
            return read(IOUtils.toByteArray(in), file);
        }
    }

    /**
     * An image as today's game reads it: gray as stored ({@link #grayAsArgb}), and the one gray or color a PNG without
     * alpha names as clear ({@code tRNS}) clear. Java 8 and 1.12.2 draw that color; vanilla's armor since 1.21.2 is
     * saved so.
     */
    private static BufferedImage read(byte[] png, String file) throws IOException {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
        if (img == null) {
            throw new IOException("not an image: " + file);
        }
        BufferedImage out = grayAsArgb(img);
        int key = key(png);
        Raster r = img.getRaster();
        int bands = png.length > 25 && png[25] == 2 ? 3 : 1;
        if (key < 0 || img.getColorModel().hasAlpha() || r.getNumBands() != bands) {
            return out;
        }
        BufferedImage clear = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                boolean same = true;
                for (int b = 0; b < bands; b++) {
                    same &= r.getSample(x, y, b) == ((png[key + b * 2] & 255) << 8 | png[key + b * 2 + 1] & 255);
                }
                clear.setRGB(x, y, same ? 0 : out.getRGB(x, y));
            }
        }
        return clear;
    }

    /** @return where the clear color of a PNG of color type 0 or 2 is, or -1 */
    private static int key(byte[] png) {
        if (!png(png, png.length) || png[25] != 0 && png[25] != 2) {
            return -1;
        }
        for (int i = 8; i + 12 <= png.length;) {
            int length = ByteBuffer.wrap(png, i, 4).getInt();
            String type = new String(png, i + 4, 4, StandardCharsets.ISO_8859_1);
            if (type.equals("tRNS")) {
                return length >= (png[25] == 2 ? 6 : 2) && i + 8 + length <= png.length ? i + 8 : -1;
            }
            if (length < 0 || length > png.length || type.equals("IDAT")) {
                return -1;
            }
            i += 12 + length;
        }
        return -1;
    }

    /**
     * A grayscale image (PNG color type 0 or 4, as Faithful's stone) as ARGB with its stored gray values. ImageIO reads
     * such a PNG into a linear gray color space, and every conversion to RGB (getRGB, drawImage, 1.12.2's own
     * TextureUtil) brightens it as if linear light: gray 124 comes out about 185. Today's game takes the stored value,
     * so the pack's stone matched its ores there and was far whiter here. Any other image is returned as it is.
     */
    static BufferedImage grayAsArgb(BufferedImage img) {
        if (img.getColorModel().getColorSpace().getType() != ColorSpace.TYPE_GRAY) {
            return img;
        }
        Raster r = img.getRaster();
        int bands = r.getNumBands();
        int max0 = (1 << r.getSampleModel().getSampleSize(0)) - 1;
        int max1 = bands > 1 ? (1 << r.getSampleModel().getSampleSize(1)) - 1 : 1;
        BufferedImage out = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int g = r.getSample(x, y, 0) * 255 / max0;
                int a = bands > 1 ? r.getSample(x, y, 1) * 255 / max1 : 255;
                out.setRGB(x, y, a << 24 | g << 16 | g << 8 | g);
            }
        }
        return out;
    }

    private static boolean png(byte[] head, int n) {
        return n >= 26 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G' && head[12] == 'I' && head[13] == 'H'
                && head[14] == 'D' && head[15] == 'R';
    }

    /** The pack's PNG as it is, or as ARGB when it is grayscale or names a clear color ({@link #read}). */
    private InputStream pngFile(String file) throws IOException {
        BufferedInputStream in = new BufferedInputStream(files.open(file));
        byte[] head = new byte[26];
        in.mark(head.length);
        int n = IOUtils.read(in, head);
        in.reset();
        if (!png(head, n) || head[25] != 0 && head[25] != 2 && head[25] != 4) {
            return in;
        }
        try {
            byte[] all = IOUtils.toByteArray(in);
            return head[25] == 2 && key(all) < 0 ? new ByteArrayInputStream(all) : png(read(all, file));
        } finally {
            in.close();
        }
    }

    private static InputStream png(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return new ByteArrayInputStream(out.toByteArray());
    }

    /** A texture rebuilt in 1.12.2's layout from the pack's files, at the pack's size (its first file's over 16x's). */
    private InputStream rebuild(PackNames.Layout layout) throws IOException {
        Map<PackNames.Copy, BufferedImage> sources = new HashMap<>();
        Map<String, BufferedImage> read = new HashMap<>();
        int scale = 0;
        for (PackNames.Copy c : layout.copies) {
            String f = source(c);
            if (f == null) {
                continue;
            }
            BufferedImage img = read.get(f);
            if (img == null) {
                img = image(f);
                read.put(f, img);
            }
            int sw = c.sourceWidth > 0 ? c.sourceWidth : layout.sourceWidth;
            int s = Math.max(1, img.getWidth() / sw);
            // a whole sprite of another shape (nine-sliced or animated in the pack) cannot be copied as a rectangle
            if (c.sourceWidth > 0 && img.getHeight() != c.h * s) {
                continue;
            }
            sources.put(c, img);
            scale = Math.max(scale, s);
        }
        scale = Math.max(1, scale);
        BufferedImage out = new BufferedImage(layout.width * scale, layout.height * scale, BufferedImage.TYPE_INT_ARGB);
        if (layout.below) {
            BufferedImage under = ModernPacks.below(this, new ResourceLocation("minecraft", "textures/" + layout.name + ".png"));
            if (under != null) {
                Graphics2D g = out.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(under, 0, 0, out.getWidth(), out.getHeight(), null);
                g.dispose();
            }
        }
        for (PackNames.Copy c : layout.copies) {
            BufferedImage src = sources.get(c);
            if (src == null) {
                continue;
            }
            int sw = c.sourceWidth > 0 ? c.sourceWidth : layout.sourceWidth;
            int s = Math.max(1, src.getWidth() / sw); // a source of another size than the output is read at its own
            // the sheet's own remaining background goes over what is below; a sprite replaces its whole rectangle
            boolean over = c.sources[0].equals(layout.name);
            int w = c.w * scale, h = c.h * scale;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int sx = (c.x * scale + (c.flipH ? w - 1 - x : x)) * s / scale;
                    int sy = (c.y * scale + (c.flipV ? h - 1 - y : y)) * s / scale;
                    if (sx < src.getWidth() && sy < src.getHeight()) {
                        int argb = src.getRGB(sx, sy);
                        if (!over || (argb >>> 24) != 0) {
                            out.setRGB(c.dx * scale + x, c.dy * scale + y, argb);
                        }
                    }
                }
            }
        }
        return png(out);
    }

    /** The file as an 8 bit RGBA PNG. */
    private InputStream rgba(String file) throws IOException {
        BufferedImage in = image(file);
        if (in.getType() == BufferedImage.TYPE_4BYTE_ABGR) {
            return files.open(file);
        }
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        out.getGraphics().drawImage(in, 0, 0, null);
        return png(out);
    }

    /** A pattern mask made white with its opacity in alpha (1.15 on), as 1.12.2's gray one reading it from red. */
    private InputStream mask(String file) throws IOException {
        BufferedImage in = image(file);
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < in.getHeight(); y++) {
            for (int x = 0; x < in.getWidth(); x++) {
                int a = in.getRGB(x, y) >>> 24;
                out.setRGB(x, y, a == 0 ? 0 : 0xFF000000 | a << 16 | a << 8 | a);
            }
        }
        return png(out);
    }

    // ---- the pack's files ----

    private interface Files extends Closeable {
        boolean has(String path);

        InputStream open(String path) throws IOException;

        /** @return the namespaces under {@code <prefix>assets/} */
        Set<String> domains(String prefix);

        /** @return every file's path in the pack */
        List<String> names();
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
        public List<String> names() {
            return new ArrayList<>(names);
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
        public List<String> names() {
            List<String> out = new ArrayList<>();
            ArrayDeque<File> todo = new ArrayDeque<>();
            todo.add(root);
            String base = root.getAbsolutePath();
            while (!todo.isEmpty()) {
                File[] in = todo.poll().listFiles();
                if (in == null) {
                    continue;
                }
                for (File f : in) {
                    if (f.isDirectory()) {
                        todo.add(f);
                    } else {
                        out.add(f.getAbsolutePath().substring(base.length() + 1).replace(File.separatorChar, '/'));
                    }
                }
            }
            return out;
        }

        @Override
        public void close() {
        }
    }

    /**
     * P137: the pack's OptiFine files (OptiFine's {@code ResUtils.collectFiles}) under the prefixes OptiFine asks for.
     * OptiFine 1.12.2 asks for {@code mcpatcher/...}; packs made since 1.13 use {@code optifine/...}, which is listed
     * under the name asked for and served from the pack's spelling ({@link #answer0}).
     */
    String[] optiFineFiles(String[] prefixes, @Nullable String[] suffixes) {
        Set<String> out = new TreeSet<>();
        for (String name : files.names()) {
            String p = name;
            for (String dir : overlays) {
                if (p.startsWith(dir + "/")) {
                    p = p.substring(dir.length() + 1);
                    break;
                }
            }
            if (!p.startsWith("assets/minecraft/")) {
                continue;
            }
            p = p.substring("assets/minecraft/".length());
            String other = p.startsWith(OPTIFINE[0]) ? OPTIFINE[1] + p.substring(OPTIFINE[0].length())
                    : p.startsWith(OPTIFINE[1]) ? OPTIFINE[0] + p.substring(OPTIFINE[1].length()) : null;
            for (String c : other == null ? new String[] {p} : new String[] {p, other}) {
                if (!c.equals(c.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                boolean prefix = false;
                for (String pre : prefixes) {
                    prefix |= c.startsWith(pre);
                }
                boolean suffix = suffixes == null || suffixes.length == 0;
                for (String suf : suffixes == null ? new String[0] : suffixes) {
                    suffix |= c.endsWith(suf);
                }
                if (prefix && suffix) {
                    out.add(c);
                }
            }
        }
        return out.toArray(new String[0]);
    }

    static List<String> describe(List<ModernPack> packs) {
        List<String> out = new ArrayList<>();
        for (ModernPack p : packs) {
            out.add(p.toString());
        }
        return out;
    }
}
