package com.exiledradio.backportcore.client;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.resources.DefaultResourcePack;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Vanilla's textures as the newest installed backport's version has them (1.14's Texture Update, 1.17's ores and
 * so on), and the option to keep 1.12.2's.
 *
 * <p>Two packs ship inside the jar; exactly one is active:
 * <ul>
 * <li><b>modern</b> ({@link LayeredPack}) - one layer per release line that changed vanilla's textures, saved
 * under 1.12.2's file names ({@link TextureLayers}): 1.14.4's textures (plus 1.15's enchantment glint) always,
 * and each later line's changes up to the newest installed backport's version ({@code Presentation.newest()}).
 * It goes straight above vanilla, so every other mod's deliberate override of a vanilla texture, and every
 * resource pack the player picks, still wins over it. The layers also have the backports' own copies of vanilla's textures
 * (Village & Pillage's white dye), as later versions redrew them: one pack for each backport, straight above its jar.</li>
 * <li><b>classic</b> ({@link BuiltInPack}) - 1.12.2's look for the few of the backports' own textures that are 1.14 copies of
 * something 1.12.2 already had (the three cat skins an ocelot could be tamed into). It goes straight
 * above the highest of the mods whose textures it covers.</li>
 * </ul>
 *
 * <h2>Why at construction</h2>
 * FML loads every resource pack once, after mods are constructed and before pre-init, and the texture
 * atlas is first stitched from that load. A pack added in pre-init would sit unused until the player
 * reloaded resources. So {@link #install()} runs from the construction event, which is after FML has
 * listed the mods' own packs and before that load.
 */
@SideOnly(Side.CLIENT)
public final class ModernTextures {

    private static final String VANILLA = "minecraft";

    private static LayeredPack modern;
    /** The same layers for each backport's own domain, above its jar. */
    private static final Map<String, LayeredPack> FAMILY = new LinkedHashMap<>();
    private static BuiltInPack classic;
    private static boolean active;

    private ModernTextures() {
    }

    public static void install() {
        // ConfigManager has already synced in the normal course of construction, but whether that runs
        // before or after this mod's construction handler is up to Guava's event bus, so make sure.
        ConfigManager.sync(BackportCore.MOD_ID, Config.Type.INSTANCE);
        modern = new LayeredPack(VANILLA);
        for (String domain : TextureLayers.domains()) {
            if (!VANILLA.equals(domain) && Loader.isModLoaded(domain)) {
                FAMILY.put(domain, new LayeredPack(domain));
            }
        }
        classic = new BuiltInPack("classic");
        active = wanted();
        apply(active);
        // Above every mod's own pack: their textures drawn on 1.12.2's netherrack, on the modern one (Core 1.7.0).
        ModdedBaseTextures.install(defaultPacks());
        if (Loader.isModLoaded(EatingStages.MOD)) {
            EatingStages.install(defaultPacks());
        }
        MinecraftForge.EVENT_BUS.register(new ModernTextures.Listener());
        MinecraftForge.EVENT_BUS.register(new TexturesPackEntry.Events());
        BackportCore.LOGGER.info("Texture Update: {} ({} texture layers, {} classic textures).",
                active ? "modern textures" : "1.12.2 textures", TextureLayers.all().size(), classic.size());
    }

    /**
     * From Core's load-complete event: the backports registered their versions in pre-init, after the game's first
     * resource load. The texture atlas was stitched after that and already has every layer that applies; any other
     * texture the game read before then, and a later layer now serves, is read again.
     */
    public static void afterLoading(Minecraft mc) {
        if (modern == null) {
            return;
        }
        int reloaded = 0;
        List<TextureLayers.Layer> layers = modern.active();
        BackportCore.LOGGER.info("Texture Update: layers {} for {}{}", layers, Presentation.newest(),
                active ? "" : " (off: 1.12.2 textures)");
        if (!active) {
            return;
        }
        for (TextureLayers.Layer layer : layers) {
            if (layer.since == null) {
                continue;
            }
            for (String file : layer.files()) {
                int slash = file.indexOf('/', 7);
                if (!file.endsWith(".png") || slash < 0) {
                    continue;
                }
                ResourceLocation rl = new ResourceLocation(file.substring(7, slash), file.substring(slash + 1));
                ITextureObject tex = mc.getTextureManager().getTexture(rl);
                if (tex instanceof SimpleTexture) {
                    try {
                        ((SimpleTexture) tex).loadTexture(mc.getResourceManager());
                        reloaded++;
                    } catch (IOException e) {
                        BackportCore.LOGGER.warn("Texture Update: could not reload {}", rl, e);
                    }
                }
            }
        }
        if (reloaded > 0) {
            BackportCore.LOGGER.info("Texture Update: read {} texture(s) again from a later layer", reloaded);
        }
    }

    /** For the self-tests: the layers the modern pack serves from now, oldest first. */
    public static List<TextureLayers.Layer> activeLayers() {
        return modern == null ? Collections.<TextureLayers.Layer>emptyList() : modern.active();
    }

    private static List<IResourcePack> defaultPacks() {
        return ObfuscationReflectionHelper.getPrivateValue(Minecraft.class, Minecraft.getMinecraft(),
                "field_110449_ao");
    }

    private static void apply(boolean useModern) {
        List<IResourcePack> packs = defaultPacks();
        packs.remove(modern);
        packs.remove(classic);
        packs.removeAll(FAMILY.values());
        if (useModern) {
            int at = 0;
            for (int i = 0; i < packs.size(); i++) {
                if (packs.get(i) instanceof DefaultResourcePack) {
                    at = i + 1;
                    break;
                }
            }
            packs.add(at, modern);
            for (Map.Entry<String, LayeredPack> e : FAMILY.entrySet()) {
                IResourcePack owner = FMLClientHandler.instance().getResourcePackFor(e.getKey());
                packs.add(owner == null ? packs.size() : packs.indexOf(owner) + 1, e.getValue());
            }
        } else {
            // Above every mod whose own textures it puts back, and nothing more: anything a mod
            // loaded later chose to override stays overridden.
            int at = -1;
            for (String domain : classic.getResourceDomains()) {
                IResourcePack owner = FMLClientHandler.instance().getResourcePackFor(domain);
                if (owner != null) {
                    at = Math.max(at, packs.indexOf(owner));
                }
            }
            packs.add(at < 0 ? packs.size() : at + 1, classic);
        }
    }

    /** Switches packs when the option is changed from the in-game config screen. */
    public static final class Listener {

        // Post, not On: the config's own handler copies the screen's values into the fields on the
        // On event, and the order two handlers of one event run in is not defined.
        @SubscribeEvent
        public void onConfigChanged(ConfigChangedEvent.PostConfigChangedEvent event) {
            if (!BackportCore.MOD_ID.equals(event.getModID()) || wanted() == active) {
                return;
            }
            active = wanted();
            apply(active);
            // The resources are read again by the Look & Feel listener (presentation.client.LookFeelClient), once for
            // every look change at a time.
        }
    }

    /**
     * @return true while the modern pack is in place, so its 1.14 layer serves (whatever the newest version): for a
     *         model drawn only with those textures (horse.client.HorseLook). Since Core 1.6.0.
     */
    public static boolean isActive() {
        return modern != null && active;
    }

    /** @return whether the modern textures should be served: Core's switch, and the newer look on */
    static boolean wanted() {
        return CoreConfig.textures.modernTextures && CoreConfig.lookAndFeel.newerLook;
    }

    /** Puts the right pack in place now (the Look &amp; Feel page's master switch changed). */
    public static void sync() {
        if (modern != null && wanted() != active) {
            active = wanted();
            apply(active);
        }
    }
}
