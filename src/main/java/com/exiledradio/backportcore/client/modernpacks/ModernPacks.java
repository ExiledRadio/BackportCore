package com.exiledradio.backportcore.client.modernpacks;

import org.apache.commons.io.IOUtils;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.GameVersion;
import com.exiledradio.backportcore.presentation.Presentation;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.AbstractResourcePack;
import net.minecraft.client.resources.FallbackResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.client.resources.SimpleReloadableResourceManager;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.client.resources.data.PackMetadataSection;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Resource packs made for 1.13 to 26.x, read on 1.12.2 (docs/RESOURCE_PACKS.md). Setting
 * {@code textures.modernResourcePacks}.
 *
 * <p>At construction ({@link #install()}), before FML's first resource load: the {@code pack} metadata reader is made
 * lenient ({@link PackMeta.Serializer}), the pack list is read again with it, and a reload listener goes first in the
 * resource manager's list. At every reload that listener puts a {@link ModernPack} view in place of each picked (or
 * server) pack made for a later version, in every namespace's pack list, and adds the view to the backports'
 * namespaces at the pack's place in the order. The other listeners (textures, models, sounds, languages) then read
 * through the views.
 */
@SideOnly(Side.CLIENT)
public final class ModernPacks implements IResourceManagerReloadListener {

    private static final Map<IResourcePack, ModernPack> VIEWS = new IdentityHashMap<>();
    private static volatile Map<IResourcePack, ModernPack> current = new IdentityHashMap<>();
    private static boolean installed;

    private ModernPacks() {
    }

    /** @return whether modern packs are read through the shim (setting {@code textures.modernResourcePacks}) */
    public static boolean enabled() {
        return CoreConfig.textures.modernResourcePacks;
    }

    /** From Core's construction handler, client side, after the config is synced. */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ResourcePackRepository repo = mc.getResourcePackRepository();
            MetadataSerializer serializer = repo.rprMetadataSerializer;
            serializer.registerMetadataSectionType(new PackMeta.Serializer(), PackMetadataSection.class);
            relist(mc, repo);
            List<IResourceManagerReloadListener> listeners = ObfuscationReflectionHelper.getPrivateValue(
                    SimpleReloadableResourceManager.class, (SimpleReloadableResourceManager) mc.getResourceManager(), "field_110546_b");
            listeners.add(0, new ModernPacks());
            BackportCore.LOGGER.info("Modern resource packs: {}.", enabled() ? "on" : "off");
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Modern resource packs: could not set up; packs made for later versions are read as 1.12.2 reads them.", e);
        }
    }

    /**
     * The pack list was read before any mod loaded, with 1.12.2's reader: packs made for a later version were listed as
     * incompatible, dropped from the picked list, or (with no {@code pack_format}) not listed at all. Read them again,
     * and pick again what options.txt picked.
     */
    private static void relist(Minecraft mc, ResourcePackRepository repo) {
        for (ResourcePackRepository.Entry e : repo.getRepositoryEntriesAll()) {
            if (e.getPackFormat() != PackMeta.OURS) {
                try {
                    e.updateResourcePack();
                } catch (IOException | RuntimeException ex) {
                    // stays as it was
                }
            }
        }
        repo.updateRepositoryEntriesAll();
        List<String> picked = optionsPacks(mc);
        if (picked == null) {
            return;
        }
        List<ResourcePackRepository.Entry> entries = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (String name : picked) {
            for (ResourcePackRepository.Entry e : repo.getRepositoryEntriesAll()) {
                if (e.getResourcePackName().equals(name)
                        && (e.getPackFormat() == PackMeta.OURS || mc.gameSettings.incompatibleResourcePacks.contains(name))) {
                    entries.add(e);
                    names.add(name);
                    break;
                }
            }
        }
        // A pack 1.12.2 could not read at all (no pack_format) was never removed from the settings, only left out of
        // the repository: compare with what the repository picked.
        if (!names.equals(mc.gameSettings.resourcePacks) || !entries.equals(repo.getRepositoryEntries())) {
            repo.setRepositories(entries);
            mc.gameSettings.resourcePacks.clear();
            mc.gameSettings.resourcePacks.addAll(names);
            BackportCore.LOGGER.info("Modern resource packs: picked packs are now {}", names);
        }
    }

    /** @return the {@code resourcePacks} list options.txt has on disk, or null */
    @Nullable
    private static List<String> optionsPacks(Minecraft mc) {
        try {
            File options = new File(mc.gameDir, "options.txt");
            if (!options.isFile()) {
                return null;
            }
            for (String line : Files.readAllLines(options.toPath(), StandardCharsets.UTF_8)) {
                if (line.startsWith("resourcePacks:")) {
                    Type type = new TypeToken<List<String>>() {
                    }.getType();
                    List<String> list = new Gson().fromJson(line.substring("resourcePacks:".length()), type);
                    return list;
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Modern resource packs: could not read options.txt's packs ({})", e.toString());
        }
        return null;
    }

    /**
     * @return what the game reads of {@code pack}: its modern view while one is in place, else the pack itself. For
     *         code that asks the picked packs directly (horse.client.HorseLook).
     */
    public static IResourcePack view(IResourcePack pack) {
        ModernPack v = current.get(pack);
        return v == null ? pack : v;
    }

    /**
     * @return the ids ({@code ns:path}) of the picked modern packs' files {@code assets/<ns>/<folder><path><suffix>},
     *         overlays' too
     */
    public static Set<String> files(String folder, String suffix) {
        Set<String> out = new TreeSet<>();
        for (ModernPack v : current.values()) {
            if (v != null) {
                v.list(folder, suffix, out);
            }
        }
        return out;
    }

    /** @return whether the game has {@code location}, from any pack */
    static boolean exists(ResourceLocation location) {
        try (IResource r = Minecraft.getMinecraft().getResourceManager().getResource(location)) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static volatile List<ModernPack> topDown = new ArrayList<>();

    /** @return the modern views in place, the top pack first */
    static List<ModernPack> topDown() {
        return topDown;
    }

    private static final ThreadLocal<Boolean> SHADERS = new ThreadLocal<>();

    static boolean readingShaders() {
        return SHADERS.get() != null;
    }

    /** {@code manager.getResource(file)} for a shader or post effect file, which modern packs hide from 1.12.2 itself. */
    public static IResource shaderFile(IResourceManager manager, ResourceLocation file)
            throws IOException {
        SHADERS.set(Boolean.TRUE);
        try {
            return manager.getResource(file);
        } finally {
            SHADERS.remove();
        }
    }

    /** @return the modern view in place named {@code name} (an {@code IResource}'s pack name), or null */
    @Nullable
    public static ModernPack viewNamed(String name) {
        for (ModernPack v : current.values()) {
            if (v != null && v.getPackName().equals(name)) {
                return v;
            }
        }
        return null;
    }

    @Override
    public void onResourceManagerReload(IResourceManager manager) {
        if (!(manager instanceof SimpleReloadableResourceManager)) {
            return;
        }
        try {
            wrap((SimpleReloadableResourceManager) manager);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Modern resource packs: could not put the modern views in place.", e);
        }
    }

    private static void wrap(SimpleReloadableResourceManager manager) {
        Minecraft mc = Minecraft.getMinecraft();
        ResourcePackRepository repo = mc.getResourcePackRepository();
        // The order Minecraft.refreshResources loads them in.
        List<IResourcePack> order = new ArrayList<>(ObfuscationReflectionHelper.<List<IResourcePack>, Minecraft>getPrivateValue(
                Minecraft.class, mc, "field_110449_ao"));
        List<IResourcePack> picked = new ArrayList<>();
        for (ResourcePackRepository.Entry e : repo.getRepositoryEntries()) {
            picked.add(e.getResourcePack());
        }
        if (repo.getServerResourcePack() != null) {
            picked.add(repo.getServerResourcePack());
        }
        order.addAll(picked);

        Map<IResourcePack, ModernPack> views = new IdentityHashMap<>();
        if (enabled()) {
            for (IResourcePack p : picked) {
                ModernPack v = viewOf(p);
                if (v != null) {
                    views.put(p, v);
                }
            }
        }
        closeAllBut(views.keySet());
        current = views;
        List<ModernPack> top = new ArrayList<>();
        for (IResourcePack p : picked) {
            if (views.get(p) != null) {
                top.add(0, views.get(p));
            }
        }
        topDown = top;

        Map<IResourcePack, Integer> rank = new IdentityHashMap<>();
        for (int i = 0; i < order.size(); i++) {
            rank.put(order.get(i), i);
        }
        if (enabled()) {
            // 1.12.2 packs: other 1.12.2 mods' textures of the same blocks serve the backports' (Future MC's barrel ...).
            try {
                Set<IResourcePack> modern = Collections.newSetFromMap(new IdentityHashMap<>());
                modern.addAll(views.keySet());
                LegacyModFolders.bridge(ObfuscationReflectionHelper.getPrivateValue(
                        SimpleReloadableResourceManager.class, manager, "field_110548_a"), picked, rank, modern, ModernPacks::packsOf);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Resource packs: could not serve other mods' folders for the backports ({})", e.toString());
            }
        }
        if (views.isEmpty()) {
            return;
        }
        for (Map.Entry<IResourcePack, ModernPack> e : views.entrySet()) {
            rank.put(e.getValue(), rank.containsKey(e.getKey()) ? rank.get(e.getKey()) : Integer.MAX_VALUE);
        }
        Map<String, FallbackResourceManager> domains = ObfuscationReflectionHelper.getPrivateValue(
                SimpleReloadableResourceManager.class, manager, "field_110548_a");
        Set<String> domainNames = ObfuscationReflectionHelper.getPrivateValue(
                SimpleReloadableResourceManager.class, manager, "field_135057_d");
        MetadataSerializer serializer = ObfuscationReflectionHelper.getPrivateValue(
                SimpleReloadableResourceManager.class, manager, "field_110547_c");
        putInPlace(views, domains);
        for (ModernPack v : views.values()) {
            for (String d : v.getResourceDomains()) {
                FallbackResourceManager f = domains.get(d);
                if (f == null) {
                    f = new FallbackResourceManager(serializer);
                    domains.put(d, f);
                    domainNames.add(d);
                }
                List<IResourcePack> packs = packsOf(f);
                if (packs.contains(v)) {
                    continue;
                }
                int at = 0;
                int mine = rank.get(v);
                while (at < packs.size() && (rank.containsKey(packs.get(at)) ? rank.get(packs.get(at)) : -1) < mine) {
                    at++;
                }
                packs.add(at, v);
            }
        }
        BackportCore.LOGGER.info("Modern resource packs: {}", ModernPack.describe(new ArrayList<>(views.values())));
        Presentation.setPackTextures(newestOf(views.values()));
    }

    /** Views of packs no longer picked let go of their files. */
    private static void closeAllBut(Set<IResourcePack> picked) {
        synchronized (VIEWS) {
            for (Map.Entry<IResourcePack, ModernPack> e : new ArrayList<>(VIEWS.entrySet())) {
                if (!picked.contains(e.getKey())) {
                    VIEWS.remove(e.getKey());
                    if (e.getValue() == null) {
                        continue;
                    }
                    try {
                        e.getValue().close();
                    } catch (IOException ignored) {
                        // the pack is no longer used
                    }
                }
            }
        }
    }

    /** Each domain reads the view where it read the pack itself. */
    private static void putInPlace(Map<IResourcePack, ModernPack> views, Map<String, FallbackResourceManager> domains) {
        for (FallbackResourceManager f : domains.values()) {
            List<IResourcePack> packs = packsOf(f);
            for (int i = 0; i < packs.size(); i++) {
                ModernPack v = views.get(packs.get(i));
                if (v != null) {
                    packs.set(i, v);
                }
            }
        }
    }

    /** @return the newest game version one of these packs is made for, or null when none says */
    @Nullable
    private static GameVersion newestOf(Collection<ModernPack> packs) {
        GameVersion newest = null;
        for (ModernPack v : packs) {
            GameVersion made = v.madeFor();
            if (made != null && (newest == null || made.compareTo(newest) > 0)) {
                newest = made;
            }
        }
        return newest;
    }

    /**
     * @return the image the packs below {@code self} serve for {@code location} (what shows where {@code self} has no
     *         part of a sheet it rebuilds), or null
     */
    @Nullable
    static BufferedImage below(IResourcePack self, ResourceLocation location) {
        try {
            if (!(Minecraft.getMinecraft().getResourceManager() instanceof SimpleReloadableResourceManager)) {
                return null;
            }
            Map<String, FallbackResourceManager> domains = ObfuscationReflectionHelper.getPrivateValue(
                    SimpleReloadableResourceManager.class, (SimpleReloadableResourceManager) Minecraft.getMinecraft().getResourceManager(),
                    "field_110548_a");
            FallbackResourceManager f = domains.get(location.getNamespace());
            if (f == null) {
                return null;
            }
            List<IResourcePack> packs = packsOf(f);
            int at = packs.indexOf(self);
            for (int i = (at < 0 ? packs.size() : at) - 1; i >= 0; i--) {
                IResourcePack p = packs.get(i);
                if (p.resourceExists(location)) {
                    try (InputStream in = p.getInputStream(location)) {
                        return ImageIO.read(in);
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.debug("Modern resource packs: nothing below for {} ({})", location, e.toString());
        }
        return null;
    }

    /** @return the bytes the packs below {@code self} serve for {@code location}, or null */
    @Nullable
    static byte[] belowBytes(IResourcePack self, ResourceLocation location) {
        try {
            if (!(Minecraft.getMinecraft().getResourceManager() instanceof SimpleReloadableResourceManager)) {
                return null;
            }
            Map<String, FallbackResourceManager> domains = ObfuscationReflectionHelper.getPrivateValue(
                    SimpleReloadableResourceManager.class, (SimpleReloadableResourceManager) Minecraft.getMinecraft().getResourceManager(),
                    "field_110548_a");
            FallbackResourceManager f = domains.get(location.getNamespace());
            if (f == null) {
                return null;
            }
            List<IResourcePack> packs = packsOf(f);
            int at = packs.indexOf(self);
            for (int i = (at < 0 ? packs.size() : at) - 1; i >= 0; i--) {
                IResourcePack p = packs.get(i);
                if (p.resourceExists(location)) {
                    try (InputStream in = p.getInputStream(location)) {
                        return IOUtils.toByteArray(in);
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.debug("Modern resource packs: nothing below for {} ({})", location, e.toString());
        }
        return null;
    }

    /** @return whether a modern view below {@code self} in namespace {@code ns} has its pack's own {@code assets/<ns>/<path>} */
    static boolean belowOwns(IResourcePack self, String ns, String path) {
        try {
            if (!(Minecraft.getMinecraft().getResourceManager() instanceof SimpleReloadableResourceManager)) {
                return false;
            }
            Map<String, FallbackResourceManager> domains = ObfuscationReflectionHelper.getPrivateValue(
                    SimpleReloadableResourceManager.class, (SimpleReloadableResourceManager) Minecraft.getMinecraft().getResourceManager(),
                    "field_110548_a");
            FallbackResourceManager f = domains.get(ns);
            if (f == null) {
                return false;
            }
            List<IResourcePack> packs = packsOf(f);
            int at = packs.indexOf(self);
            for (int i = (at < 0 ? packs.size() : at) - 1; i >= 0; i--) {
                IResourcePack p = packs.get(i);
                if (p instanceof ModernPack && ((ModernPack) p).owns(ns, path)) {
                    return true;
                }
            }
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("Modern resource packs: nothing below for {}:{} ({})", ns, path, e.toString());
        }
        return false;
    }

    private static final ThreadLocal<String[]> OPTIFINE_FILES = new ThreadLocal<>();

    /** P137, head of OptiFine's {@code ResUtils.collectFiles}: a modern view lists its own files, both spellings. */
    public static void optiFineList(IResourcePack pack, String[] prefixes, String[] suffixes) {
        String[] files = null;
        if (pack instanceof ModernPack && prefixes != null) {
            try {
                files = ((ModernPack) pack).optiFineFiles(prefixes, suffixes);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Modern resource packs: could not list {} for OptiFine ({})", pack.getPackName(), e.toString());
            }
        }
        OPTIFINE_FILES.set(files);
    }

    /** P137, each return of {@code ResUtils.collectFiles}: a modern view's list in place of OptiFine's own. */
    public static String[] optiFineFiles(String[] found) {
        String[] mine = OPTIFINE_FILES.get();
        OPTIFINE_FILES.remove();
        return mine != null ? mine : found;
    }

    /** P137: OptiFine's packs (Config.getResourcePacks), each modern pack replaced by its view. */
    public static IResourcePack[] forOptiFine(IResourcePack[] packs) {
        Map<IResourcePack, ModernPack> views = current;
        if (packs == null || views.isEmpty()) {
            return packs;
        }
        IResourcePack[] out = packs.clone();
        for (int i = 0; i < out.length; i++) {
            ModernPack v = views.get(out[i]);
            if (v != null) {
                out[i] = v;
            }
        }
        return out;
    }

    /** @return whether any pack below {@code self} (vanilla's and the mods' included) has {@code location} */
    static boolean belowExists(IResourcePack self, ResourceLocation location) {
        try {
            if (!(Minecraft.getMinecraft().getResourceManager() instanceof SimpleReloadableResourceManager)) {
                return false;
            }
            Map<String, FallbackResourceManager> domains = ObfuscationReflectionHelper.getPrivateValue(
                    SimpleReloadableResourceManager.class, (SimpleReloadableResourceManager) Minecraft.getMinecraft().getResourceManager(),
                    "field_110548_a");
            FallbackResourceManager f = domains.get(location.getNamespace());
            if (f == null) {
                return false;
            }
            List<IResourcePack> packs = packsOf(f);
            int at = packs.indexOf(self);
            for (int i = (at < 0 ? packs.size() : at) - 1; i >= 0; i--) {
                if (packs.get(i).resourceExists(location)) {
                    return true;
                }
            }
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("Modern resource packs: nothing below for {} ({})", location, e.toString());
        }
        return false;
    }

    private static List<IResourcePack> packsOf(FallbackResourceManager f) {
        return ObfuscationReflectionHelper.getPrivateValue(FallbackResourceManager.class, f, "field_110540_a");
    }

    @Nullable
    private static ModernPack viewOf(IResourcePack pack) {
        if (!(pack instanceof AbstractResourcePack) || pack instanceof ModernPack) {
            return null;
        }
        synchronized (VIEWS) {
            if (VIEWS.containsKey(pack)) {
                return VIEWS.get(pack);
            }
            File file = ObfuscationReflectionHelper.getPrivateValue(AbstractResourcePack.class, (AbstractResourcePack) pack, "field_110597_b");
            ModernPack v = ModernPack.of(pack, file);
            VIEWS.put(pack, v);
            return v;
        }
    }
}
