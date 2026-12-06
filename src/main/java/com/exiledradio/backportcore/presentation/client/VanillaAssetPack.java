package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Vanilla's own assets and text as the newest installed version had them, newest wins, whatever order the mods
 * load in ({@link com.exiledradio.backportcore.presentation.Contribution#replaceAsset} and {@link
 * com.exiledradio.backportcore.presentation.Contribution#vanillaText}).
 *
 * <p>A resource pack of the {@code minecraft} domain placed right above vanilla's own default pack (and above
 * Core's texture packs), so a player's own resource packs still win, as they would over vanilla's. Assets are read
 * from the backports' jars through the class loader. Language files are composed: {@code minecraft:lang/<code>.lang}
 * is every installed version's file of that language, oldest version first; 1.12.2's {@code Locale} reads the
 * {@code minecraft} domain before every mod's, and a later line wins, so the newest version's wording stands over
 * vanilla's and over older versions'.
 *
 * <p>Nothing is answered until a version registers something, so with no backport installed every lookup misses.
 */
@SideOnly(Side.CLIENT)
public final class VanillaAssetPack implements IResourcePack {

    static final VanillaAssetPack INSTANCE = new VanillaAssetPack();
    private static final Set<String> DOMAINS = Collections.singleton("minecraft");
    private static boolean installed;

    private VanillaAssetPack() {
    }

    /** Puts the pack into the client's default packs, last (above vanilla's). From Core's construction event. */
    @SuppressWarnings("unchecked")
    public static synchronized void install() {
        if (installed) {
            return;
        }
        try {
            List<IResourcePack> packs = (List<IResourcePack>) ReflectionHelper.findField(Minecraft.class,
                    "defaultResourcePacks", "field_110449_ao").get(Minecraft.getMinecraft());
            packs.add(INSTANCE);
            installed = true;
        } catch (Exception e) {
            BackportCore.LOGGER.error("Presentation: could not add the vanilla asset pack; vanilla's assets and text stay 1.12.2's", e);
        }
    }

    public static boolean isInstalled() {
        return installed;
    }

    @Nullable
    private static String langCode(ResourceLocation location) {
        String p = location.getPath();
        if ("minecraft".equals(location.getNamespace()) && p.startsWith("lang/") && p.endsWith(".lang") && p.indexOf('/', 5) < 0) {
            return p.substring(5, p.length() - 5).toLowerCase(Locale.ROOT);
        }
        return null;
    }

    /** @return the composed language file for this code, or null when no installed version rewords it */
    @Nullable
    public static byte[] composedLang(String code) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean any = false;
        for (ResourceLocation folder : Presentation.vanillaTexts()) {
            byte[] file = read(new ResourceLocation(folder.getNamespace(), folder.getPath() + "/" + code + ".lang"));
            if (file != null) {
                out.write(file, 0, file.length);
                out.write('\n');
                any = true;
            }
        }
        return any ? out.toByteArray() : null;
    }

    @Nullable
    private static byte[] read(ResourceLocation source) {
        String path = "assets/" + source.getNamespace() + "/" + source.getPath();
        try (InputStream in = VanillaAssetPack.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) {
                out.write(buf, 0, r);
            }
            return out.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    @Nullable
    private static ResourceLocation source(ResourceLocation location) {
        if (!"minecraft".equals(location.getNamespace())) {
            return null;
        }
        return Presentation.asset(location.getPath());
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        String code = langCode(location);
        byte[] bytes;
        if (code != null) {
            bytes = composedLang(code);
        } else {
            ResourceLocation src = source(location);
            bytes = src == null ? null : read(src);
        }
        if (bytes == null) {
            throw new FileNotFoundException(location.toString());
        }
        return new ByteArrayInputStream(bytes);
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        String code = langCode(location);
        if (code != null) {
            return composedLang(code) != null;
        }
        ResourceLocation src = source(location);
        return src != null && VanillaAssetPack.class.getClassLoader().getResource("assets/" + src.getNamespace() + "/" + src.getPath()) != null;
    }

    @Override
    public Set<String> getResourceDomains() {
        return DOMAINS;
    }

    @Nullable
    @Override
    public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) {
        return null;
    }

    @Override
    public BufferedImage getPackImage() throws IOException {
        throw new FileNotFoundException("pack.png");
    }

    @Override
    public String getPackName() {
        return BackportCore.MOD_ID + ":vanilla_by_version";
    }

    /**
     * Once every mod has loaded: the game's resource load ran before the backports' pre-init registered their
     * vanilla text and assets, so the languages are read again now (only the languages; 1.12.2 reads them once per
     * load), and any texture Core now serves that was already loaded is read again from its new source.
     */
    public static void afterLoading(Minecraft mc) {
        if (!installed) {
            return;
        }
        if (!Presentation.vanillaTexts().isEmpty()) {
            reloadLanguages(mc);
        }
        int textures = 0;
        for (String path : Presentation.assets().keySet()) {
            ResourceLocation rl = new ResourceLocation(path);
            net.minecraft.client.renderer.texture.ITextureObject tex = mc.getTextureManager().getTexture(rl);
            if (tex instanceof net.minecraft.client.renderer.texture.SimpleTexture) {
                try {
                    ((net.minecraft.client.renderer.texture.SimpleTexture) tex).loadTexture(mc.getResourceManager());
                    textures++;
                } catch (IOException e) {
                    BackportCore.LOGGER.warn("Presentation: could not reload {}", rl, e);
                }
            }
        }
        BackportCore.LOGGER.info("Presentation: vanilla text from {} folder(s) and {} asset(s) in place ({} reloaded textures)",
                Presentation.vanillaTexts().size(), Presentation.assets().size(), textures);
    }

    /**
     * Reads the languages again without losing what other mods put into the tables by hand. A language-only reload
     * empties the client's {@code Locale} map and the {@code LanguageMap}, but runs no other mod's reload listener:
     * IndustrialCraft 2 (and others) add their keys to those maps from their own listener, so their names would show
     * as raw keys until the next full reload (F3+T). Every key the reload no longer has is put back as it was; keys
     * the files have take the files' (newest) text.
     */
    private static void reloadLanguages(Minecraft mc) {
        Map<String, String> localeBefore = copy(localeMap());
        Map<String, String> languageBefore = copy(languageMap());
        mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        int kept = putBack(localeMap(), localeBefore);
        synchronized (net.minecraft.util.text.translation.LanguageMap.class) {
            putBack(languageMap(), languageBefore);
        }
        if (kept > 0) {
            BackportCore.LOGGER.info("Presentation: kept {} language key(s) other mods added by hand", kept);
        }
    }

    @Nullable
    private static Map<String, String> copy(@Nullable Map<String, String> map) {
        return map == null ? null : new java.util.HashMap<>(map);
    }

    private static int putBack(@Nullable Map<String, String> now, @Nullable Map<String, String> before) {
        if (now == null || before == null) {
            return 0;
        }
        int kept = 0;
        for (Map.Entry<String, String> e : before.entrySet()) {
            if (now.putIfAbsent(e.getKey(), e.getValue()) == null) {
                kept++;
            }
        }
        return kept;
    }

    /** The client's current {@code Locale} map ({@code I18n.i18nLocale.properties}), or null when it can't be read. */
    @Nullable
    @SuppressWarnings("unchecked")
    private static Map<String, String> localeMap() {
        try {
            Object locale = ReflectionHelper.findField(net.minecraft.client.resources.I18n.class, "i18nLocale", "field_135054_a").get(null);
            return locale == null ? null : (Map<String, String>) ReflectionHelper.findField(net.minecraft.client.resources.Locale.class,
                    "properties", "field_135032_a").get(locale);
        } catch (Exception e) {
            BackportCore.LOGGER.warn("Presentation: could not read the client language map", e);
            return null;
        }
    }

    /** {@code LanguageMap}'s map ({@code languageList}), or null when it can't be read. */
    @Nullable
    @SuppressWarnings("unchecked")
    private static Map<String, String> languageMap() {
        try {
            Object instance = ReflectionHelper.findField(net.minecraft.util.text.translation.LanguageMap.class, "instance", "field_74817_a").get(null);
            return (Map<String, String>) ReflectionHelper.findField(net.minecraft.util.text.translation.LanguageMap.class,
                    "languageList", "field_74816_c").get(instance);
        } catch (Exception e) {
            BackportCore.LOGGER.warn("Presentation: could not read the language map", e);
            return null;
        }
    }

    /** For the self-tests: what the pack serves now, path to source. */
    public static Map<String, ResourceLocation> served() {
        return Presentation.assets();
    }
}
