package com.exiledradio.backportcore.client.modernpacks;

import org.apache.commons.io.IOUtils;
import org.apache.logging.log4j.Level;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.modernpacks.PackAnswer.How;
import com.exiledradio.backportcore.presentation.GameVersion;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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

    /** OptiFine's folder of connected and custom item textures, colormaps, skies and more, and what it was called up to 1.12.2. */
    private static final String OPTIFINE = "optifine/", MCPATCHER = "mcpatcher/";
    /** Where translated block models are, and item models. */
    static final String MODELS = "models/" + ModernBlockModels.PREFIX;
    static final String ITEM_MODELS = "models/item/";
    /** The folders of a namespace that are read, and the files and models beside them; {@link #served} knows the few exceptions. */
    private static final String[] SERVED = {OPTIFINE, MCPATCHER, "textures/", "sounds/", "lang/", "texts/"};
    private static final Set<String> SERVED_FILES = new HashSet<>(Arrays.asList("sounds.json", "font/glyph_sizes.bin"));
    /**
     * The textures banner and shield patterns are painted over: 1.12.2 paints into an image of the base's own type, so
     * a palette PNG (as packs optimized with oxipng ship) turns every dye into its nearest palette color. The masks
     * themselves are skipped unless 8 bit RGBA.
     */
    private static final Set<String> PATTERN_BASES = new HashSet<>(Arrays.asList(
            "entity/banner_base", "entity/shield_base", "entity/shield_base_nopattern"));
    /** What the log calls the file of a font texture: it is drawn from all the providers together. */
    private static final String FONT_PROVIDERS = "font providers";
    /** Every location a view answers from another file is logged once: at debug, or at info with {@code -Dbackportcore.modernpacks.log=true}. */
    private static final boolean LOG = Boolean.getBoolean("backportcore.modernpacks.log");

    final IResourcePack wrapped;
    /** The pack format the pack is made for, and the newest one it says it supports. */
    final int format;
    final int newest;
    /** The version line the pack is read as ({@link PackNames#line}). */
    final int line;
    private final List<String> overlays;
    private final PackFiles files;
    private final Set<String> domains = new HashSet<>();
    final PackTextures textures = new PackTextures(this);
    private final PackModelFiles modelFiles = new PackModelFiles(this);
    private final PackFlatModels flatModels = new PackFlatModels(this, modelFiles);
    private final PackModels models = new PackModels(this, modelFiles, flatModels);
    private final ModernFonts fonts = new ModernFonts(this);
    /** The unicode pages drawn from the pack's font, once they are asked for ({@link #fontPages()}). */
    private volatile Set<String> fontPages;
    private final Set<String> logged = Collections.synchronizedSet(new HashSet<String>());

    private ModernPack(IResourcePack wrapped, File file, PackFiles files, JsonObject root, JsonObject pack) {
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
        PackFiles files = null;
        try {
            files = PackFiles.of(file);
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
                    // Nothing was written to it, and the pack is not used.
                }
            }
            return null;
        }
    }

    // ---- IResourcePack ----

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        PackAnswer a = answer(location);
        if (a == null) {
            throw new FileNotFoundException(location.toString());
        }
        String path = location.getPath();
        switch (a.how) {
            case AS_IS:
                return a.file.endsWith(".png") ? PackImages.readable(files.open(a.file), a.file) : files.open(a.file);
            case LANG:
                return lang(a.file);
            case SOUNDS:
                return sounds(a.file);
            case REBUILT:
                return textures.rebuild(a.layout);
            case PATTERN_MASK:
                return PackImages.toPng(PackImages.patternMask(image(a.file)));
            case RGBA: {
                BufferedImage image = image(a.file);
                return image.getType() == BufferedImage.TYPE_4BYTE_ABGR ? files.open(a.file) : PackImages.toPng(PackImages.asArgb(image));
            }
            case BLOCK_STATE:
                return models.blockState(path);
            case PACK_MODEL:
                return models.model(path, false);
            case VANILLA_MODEL:
                return models.model(path, true);
            case ITEM_MODEL:
                return models.itemModel(path);
            case COMPOSITE_MODEL:
                return flatModels.composite(path);
            case PADDED_SQUARE:
                return flatModels.squared(path);
            case OPTIFINE_PROPERTIES: {
                String text;
                try (InputStream in = files.open(a.file)) {
                    text = new String(IOUtils.toByteArray(in), StandardCharsets.ISO_8859_1);
                }
                return new ByteArrayInputStream(OptiFineProperties.translate(path, text, line).getBytes(StandardCharsets.ISO_8859_1));
            }
            case FONT_ASCII:
                return PackImages.toPng(fonts.ascii(ModernPacks.below(this, location)));
            case FONT_PAGE: {
                int end = path.length() - ".png".length();
                int page = Integer.parseInt(path.substring(end - 2, end), 16);
                return PackImages.toPng(fonts.page(page, ModernPacks.below(this, location)));
            }
            case FONT_GLYPH_SIZES: {
                Set<String> pages = fontPages();
                return new ByteArrayInputStream(fonts.glyphSizes(ModernPacks.belowBytes(this, location),
                        page -> pages.contains(fontPage(page))));
            }
            default:
                throw new IllegalStateException(a.how.name());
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

    @Override
    public String toString() {
        return "ModernPack[" + getPackName() + ", format " + format + (newest != format ? "-" + newest : "") + ", read as "
                + PackNames.lineName(line) + (overlays.isEmpty() ? "" : ", overlays " + overlays) + "]";
    }

    // ---- what the rest of Core asks a pack ----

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

    BufferedImage image(String file) throws IOException {
        try (InputStream in = files.open(file)) {
            return PackImages.read(IOUtils.toByteArray(in), file);
        }
    }

    JsonElement json(String file) throws IOException {
        try (InputStream in = files.open(file)) {
            // Through a JsonReader, as today's game: what follows the value in its file does not matter.
            return new JsonParser().parse(new JsonReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
        }
    }

    /** @return the pack's later file for 1.12.2 texture {@code name}, or null ({@link PackTextures#later}) */
    @Nullable
    String later(String name) {
        return textures.later(name);
    }

    /** @return whether the pack has its own file for 1.12.2 location {@code ns:path} (a translated model) */
    boolean owns(String ns, String path) {
        return ns.equals("minecraft") && path.startsWith(MODELS) && path.endsWith(".json")
                && modelFiles.own(path.substring(MODELS.length(), path.length() - ".json".length())) != null;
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

    /**
     * P137: the pack's OptiFine files (OptiFine's {@code ResUtils.collectFiles}) under the prefixes OptiFine asks for.
     * OptiFine 1.12.2 asks for {@code mcpatcher/...}; packs made since 1.13 use {@code optifine/...}, which is listed
     * under the name asked for and served from the pack's spelling ({@link #optiFineAnswer}).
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
            String other = p.startsWith(OPTIFINE) ? MCPATCHER + p.substring(OPTIFINE.length())
                    : p.startsWith(MCPATCHER) ? OPTIFINE + p.substring(MCPATCHER.length()) : null;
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

    static List<String> describe(List<ModernPack> packs) {
        List<String> out = new ArrayList<>();
        for (ModernPack p : packs) {
            out.add(p.toString());
        }
        return out;
    }

    // ---- which file answers a location ----

    @Nullable
    private PackAnswer answer(ResourceLocation location) {
        PackAnswer a = findAnswer(location.getNamespace(), location.getPath());
        if (a != null && logged.add(location.toString())) {
            String asIs = "assets/" + location.getNamespace() + "/" + location.getPath();
            if (!a.file.equals(asIs) || a.how != How.AS_IS) {
                BackportCore.LOGGER.log(LOG ? Level.INFO : Level.DEBUG,
                        "Modern resource packs: {} {} <- {}{}", getPackName(), location, a.file, a.how.note);
            }
        }
        return a;
    }

    @Nullable
    private PackAnswer findAnswer(String ns, String path) {
        if (!served(path)) {
            return null;
        }
        if (path.startsWith("blockstates/")) {
            String file = path.substring("blockstates/".length(), path.length() - ".json".length());
            return ns.equals("minecraft") && models.customizes(file) ? new PackAnswer("blockstates/" + file + ".json (today's)", How.BLOCK_STATE) : null;
        }
        if (path.startsWith(OPTIFINE) || path.startsWith(MCPATCHER)) {
            return optiFineAnswer(ns, path);
        }
        if (path.startsWith(ITEM_MODELS)) {
            String item = ns.equals("minecraft") ? ModernItemModels.modern(path.substring(ITEM_MODELS.length(), path.length() - ".json".length())) : null;
            return item != null && models.customizesItem(item) ? new PackAnswer("items/" + item + ".json (today's)", How.ITEM_MODEL) : null;
        }
        if (path.startsWith(MODELS)) {
            return ns.equals("minecraft") ? blockModelAnswer(ns, path) : null;
        }
        if (path.startsWith("lang/") && path.endsWith(".lang")) {
            PackAnswer own = asIs(find(ns, path));
            if (own != null) {
                return own;
            }
            String json = find(ns, path.substring(0, path.length() - ".lang".length()) + ".json");
            return json == null ? null : new PackAnswer(json, How.LANG);
        }
        if (path.equals("font/glyph_sizes.bin") && ns.equals("minecraft")) {
            PackAnswer own = asIs(find(ns, path));
            return own != null || fontPages().isEmpty() ? own : new PackAnswer(FONT_PROVIDERS, How.FONT_GLYPH_SIZES);
        }
        if (path.equals("sounds.json")) {
            String f = find(ns, path);
            return f == null ? null : new PackAnswer(f, ns.equals("minecraft") ? How.SOUNDS : How.AS_IS);
        }
        if (path.startsWith("textures/")) {
            return textureAnswer(ns, path);
        }
        if (path.startsWith("sounds/") && path.endsWith(".ogg") && !ns.equals("minecraft")) {
            return backportSoundAnswer(ns, path);
        }
        return asIs(find(ns, path));
    }

    @Nullable
    private static PackAnswer asIs(@Nullable String file) {
        return file == null ? null : new PackAnswer(file, How.AS_IS);
    }

    @Nullable
    private PackAnswer optiFineAnswer(String ns, String path) {
        String f = find(ns, path);
        if (f == null) {
            // OptiFine 1.12.2 reads mcpatcher/, where packs since 1.13 have optifine/ (and the other way round).
            f = path.startsWith(MCPATCHER) ? find(ns, OPTIFINE + path.substring(MCPATCHER.length()))
                    : find(ns, MCPATCHER + path.substring(OPTIFINE.length()));
        }
        return f == null ? null : new PackAnswer(f, path.endsWith(".properties") ? How.OPTIFINE_PROPERTIES : How.AS_IS);
    }

    @Nullable
    private PackAnswer blockModelAnswer(String ns, String path) {
        String model = path.substring(MODELS.length(), path.length() - ".json".length());
        if (model.startsWith(PackFlatModels.COMPOSITE)) {
            return new PackAnswer("composite " + model, How.COMPOSITE_MODEL);
        }
        String f = modelFiles.own(model);
        if (f != null) {
            return new PackAnswer(f, How.PACK_MODEL);
        }
        return ModernBlockModels.vanillaModel(model) != null && !ModernPacks.belowOwns(this, ns, path)
                ? new PackAnswer("vanilla " + model, How.VANILLA_MODEL) : null;
    }

    @Nullable
    private PackAnswer textureAnswer(String ns, String path) {
        if (path.startsWith(PackFlatModels.SQUARE_TEXTURES)) {
            return ns.equals("minecraft") && path.endsWith(".png") ? new PackAnswer(path, How.PADDED_SQUARE) : null;
        }
        if (path.endsWith(".png")) {
            String name = path.substring("textures/".length(), path.length() - ".png".length());
            if (ns.equals("minecraft")) {
                return vanillaTextureAnswer(path, name);
            }
            // A backport's texture whose vanilla counterpart a later line re-laid-out (its wood signs).
            for (String vanilla : BackportTextures.vanillaNames(ns, name)) {
                PackAnswer rebuilt = textures.rebuilt(vanilla);
                if (rebuilt != null) {
                    return rebuilt;
                }
            }
        }
        return asIs(textures.texture(ns, path));
    }

    /** @param name {@code path} without {@code textures/} and {@code .png} */
    @Nullable
    private PackAnswer vanillaTextureAnswer(String path, String name) {
        if (name.equals("font/ascii")) {
            return fonts.drawsAscii() ? new PackAnswer(FONT_PROVIDERS, How.FONT_ASCII) : null;
        }
        if (name.startsWith("font/unicode_page_") && fontPages().contains(name)) {
            return new PackAnswer(FONT_PROVIDERS, How.FONT_PAGE);
        }
        String later = textures.later(name);
        if (later != null) {
            return new PackAnswer(later, How.AS_IS);
        }
        PackAnswer rebuilt = textures.rebuilt(name);
        if (rebuilt != null) {
            return rebuilt;
        }
        String f = textures.texture("minecraft", path);
        if (f == null) {
            return null;
        }
        int maskSince = PackNames.maskLine(name);
        if (maskSince >= 0) {
            return new PackAnswer(f, line >= maskSince ? How.PATTERN_MASK : How.RGBA);
        }
        return new PackAnswer(f, PATTERN_BASES.contains(name) ? How.RGBA : How.AS_IS);
    }

    /** A backport's sound: the pack's own file for it, else the pack's vanilla file of the same sound. */
    @Nullable
    private PackAnswer backportSoundAnswer(String ns, String path) {
        PackAnswer own = asIs(find(ns, path));
        if (own != null) {
            return own;
        }
        for (String vanilla : BackportSounds.vanillaNames(ns, path.substring("sounds/".length(), path.length() - ".ogg".length()))) {
            PackAnswer shared = asIs(find("minecraft", "sounds/" + vanilla + ".ogg"));
            if (shared != null) {
                return shared;
            }
        }
        return null;
    }

    private static boolean served(String path) {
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

    /** @return the unicode pages ({@code font/unicode_page_XX}) rebuilt from the pack's font: those it draws and has no file for */
    private Set<String> fontPages() {
        Set<String> p = fontPages;
        if (p == null) {
            p = new HashSet<>();
            for (int page = 0; page < 256; page++) {
                String name = fontPage(page);
                if (fonts.drawsPage(page) && textures.texture("minecraft", "textures/" + name + ".png") == null) {
                    p.add(name);
                }
            }
            fontPages = p;
        }
        return p;
    }

    private static String fontPage(int page) {
        return String.format("font/unicode_page_%02x", page);
    }

    // ---- conversions ----

    static InputStream asStream(JsonElement json) {
        return new ByteArrayInputStream(GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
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
        return asStream(j);
    }
}
