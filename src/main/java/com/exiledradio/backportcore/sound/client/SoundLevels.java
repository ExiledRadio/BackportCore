package com.exiledradio.backportcore.sound.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.sound.ModernSounds;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.ISoundEventAccessor;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.audio.SoundEventAccessor;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link ModernSounds} on the client. After every resource load, and when a setting changes:
 *
 * <ul>
 *   <li>the entries vanilla's own {@code sounds.json} gave an event become the installed versions' ones. Entries a
 *       resource pack or mod added stay; an event a pack replaced is left alone;</li>
 *   <li>a file a version made quieter is turned down in {@code SoundManager.getClampedVolume} (patch P230), after the
 *       volume is clamped, as a quieter file is: how far the sound carries stays the same. Only while the file is the
 *       game's own, and only in vanilla's events.</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class SoundLevels {

    private static final ResourceLocation SOUNDS_JSON = new ResourceLocation("sounds.json");
    private static final Field ACCESSORS = ReflectionHelper.findField(SoundEventAccessor.class, "accessorList", "field_188716_a");

    /** The lists changed, as they were: the newer sounds switched off are exactly 1.12.2's. */
    private static final Map<SoundEventAccessor, List<ISoundEventAccessor<Sound>>> BEFORE =
            new IdentityHashMap<SoundEventAccessor, List<ISoundEventAccessor<Sound>>>();

    private static volatile Map<String, Float> gains = Collections.emptyMap();
    private static volatile Map<String, SoundCategory[]> categories = Collections.emptyMap();
    /** Event, then file, to the distance its version's {@code sounds.json} gives (only those other than 16). */
    private static volatile Map<ResourceLocation, Map<ResourceLocation, Integer>> distances = Collections.emptyMap();

    /** Events asked about ({@link #filesMissing}) since the sounds were last read. */
    private static final Map<ResourceLocation, Boolean> MISSING = new ConcurrentHashMap<ResourceLocation, Boolean>();

    private SoundLevels() {
    }

    /**
     * @return true when this event has nothing to play only because none of its files is on this PC. An event listed
     *         with no sounds at all is silent on purpose (1.16's warped forest music) and is not one.
     */
    public static boolean filesMissing(ResourceLocation event) {
        Boolean known = MISSING.get(event);
        if (known == null) {
            SoundEventAccessor accessor = Minecraft.getMinecraft().getSoundHandler().getAccessor(event);
            known = accessor != null && list(accessor).isEmpty() && listsSounds(event);
            MISSING.put(event, known);
        }
        return known;
    }

    private static boolean listsSounds(ResourceLocation event) {
        try {
            for (IResource file : Minecraft.getMinecraft().getResourceManager().getAllResources(new ResourceLocation(event.getNamespace(), "sounds.json"))) {
                try (IResource r = file; Reader in = new InputStreamReader(r.getInputStream(), StandardCharsets.UTF_8)) {
                    JsonObject root = new JsonParser().parse(in).getAsJsonObject();
                    if (root.has(event.getPath()) && !read(root.getAsJsonObject(event.getPath())).isEmpty()) {
                        return true;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.debug("Modern sounds: {} could not be looked up ({})", event, e.toString());
        }
        return false;
    }

    /** From Core's init: after the sound handler's own reload, and after {@code SoundDistances}. */
    public static void register(Minecraft mc) {
        IResourceManager rm = mc.getResourceManager();
        if (rm instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) rm).registerReloadListener(SoundLevels::apply);
        }
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    /** Forge event handlers; public for the event bus. */
    public static final class Events {

        @SubscribeEvent
        public void onConfigChanged(ConfigChangedEvent.PostConfigChangedEvent event) {
            // A backport's own setting can decide one of its changes (ModernSounds.Version.when).
            refresh();
        }
    }

    /** Applies the changes again without reading the resources again (a setting changed, every mod is loaded). */
    public static void refresh() {
        apply(Minecraft.getMinecraft().getResourceManager());
    }

    private static synchronized void apply(IResourceManager rm) {
        for (Map.Entry<SoundEventAccessor, List<ISoundEventAccessor<Sound>>> e : BEFORE.entrySet()) {
            List<ISoundEventAccessor<Sound>> list = list(e.getKey());
            list.clear();
            list.addAll(e.getValue());
        }
        BEFORE.clear();
        MISSING.clear();
        MissingSoundLog.report();
        String vanilla = vanillaPack();
        Map<ResourceLocation, Map<ResourceLocation, Integer>> far = new HashMap<ResourceLocation, Map<ResourceLocation, Integer>>();
        int changed = 0;
        Set<String> events = ModernSounds.changedEvents();
        if (!events.isEmpty()) {
            Map<String, List<ModernSounds.Entry>> own = vanillaEntries(rm, vanilla, events);
            for (Map.Entry<String, List<ModernSounds.Entry>> e : own.entrySet()) {
                if (change(rm, new ResourceLocation(e.getKey()), e.getValue(), far)) {
                    changed++;
                }
            }
        }
        Map<String, Float> quiet = new HashMap<String, Float>();
        for (Map.Entry<String, Float> e : ModernSounds.fileGains().entrySet()) {
            if (vanilla.equals(packOf(rm, new ResourceLocation("sounds/" + e.getKey() + ".ogg")))) {
                quiet.put(e.getKey(), e.getValue());
            }
        }
        distances = far;
        gains = quiet;
        categories = ModernSounds.categories();
        if (changed > 0 || !quiet.isEmpty()) {
            BackportCore.LOGGER.info("Modern sounds: {} sounds and {} sound files of vanilla's follow the installed backports", changed, quiet.size());
        }
    }

    /** @return the name of the pack with the game's own assets */
    private static String vanillaPack() {
        return Minecraft.getMinecraft().defaultResourcePack.getPackName();
    }

    @Nullable
    private static String packOf(IResourceManager rm, ResourceLocation file) {
        try (IResource r = rm.getResource(file)) {
            return r.getResourcePackName();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** @return 1.12.2's entries of these events, as its own {@code sounds.json} has them; without the ones a pack replaced */
    private static Map<String, List<ModernSounds.Entry>> vanillaEntries(IResourceManager rm, String vanilla, Set<String> events) {
        Map<String, List<ModernSounds.Entry>> out = new HashMap<String, List<ModernSounds.Entry>>();
        List<IResource> files;
        try {
            files = rm.getAllResources(SOUNDS_JSON);
        } catch (IOException e) {
            return out;
        }
        for (IResource file : files) {
            try (IResource r = file; Reader in = new InputStreamReader(r.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject root = new JsonParser().parse(in).getAsJsonObject();
                boolean own = vanilla.equals(r.getResourcePackName());
                for (String event : events) {
                    if (!root.has(event) || !root.get(event).isJsonObject()) {
                        continue;
                    }
                    JsonObject def = root.getAsJsonObject(event);
                    if (own) {
                        out.put(event, read(def));
                    } else if (def.has("replace") && def.get("replace").getAsBoolean()) {
                        out.remove(event);
                    }
                }
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.debug("Modern sounds: {}'s sounds.json unreadable ({})", file.getResourcePackName(), e.toString());
            }
        }
        return out;
    }

    private static List<ModernSounds.Entry> read(JsonObject def) {
        List<ModernSounds.Entry> out = new ArrayList<ModernSounds.Entry>();
        if (!def.has("sounds")) {
            return out;
        }
        for (JsonElement s : def.getAsJsonArray("sounds")) {
            if (!s.isJsonObject()) {
                out.add(ModernSounds.entry(s.getAsString()));
                continue;
            }
            JsonObject o = s.getAsJsonObject();
            out.add(new ModernSounds.Entry(new ResourceLocation(o.get("name").getAsString()),
                    o.has("volume") ? o.get("volume").getAsFloat() : 1.0F, o.has("pitch") ? o.get("pitch").getAsFloat() : 1.0F,
                    o.has("weight") ? o.get("weight").getAsInt() : 1, 16, o.has("stream") && o.get("stream").getAsBoolean()));
        }
        return out;
    }

    private static boolean change(IResourceManager rm, ResourceLocation event, List<ModernSounds.Entry> vanilla,
            Map<ResourceLocation, Map<ResourceLocation, Integer>> far) {
        SoundEventAccessor accessor = Minecraft.getMinecraft().getSoundHandler().getAccessor(event);
        if (accessor == null) {
            return false;
        }
        List<ISoundEventAccessor<Sound>> list = list(accessor);
        // Vanilla's pack loads first, so its entries head the list, in its order.
        if (list.size() < vanilla.size()) {
            return false;
        }
        for (int i = 0; i < vanilla.size(); i++) {
            Object s = list.get(i);
            if (!(s instanceof Sound) || !((Sound) s).getSoundLocation().equals(vanilla.get(i).file)) {
                BackportCore.LOGGER.debug("Modern sounds: {} is not as vanilla lists it; left alone", event);
                return false;
            }
        }
        List<ModernSounds.Entry> now = ModernSounds.entries(event.getPath(), vanilla);
        // A newer file this PC lacks (a jar without it, and not fetched from Mojang yet): 1.12.2's sound, as with
        // the newer sounds off.
        for (ModernSounds.Entry e : now) {
            if (!"minecraft".equals(e.file.getNamespace())
                    && packOf(rm, new ResourceLocation(e.file.getNamespace(), "sounds/" + e.file.getPath() + ".ogg")) == null) {
                return false;
            }
        }
        BEFORE.put(accessor, new ArrayList<ISoundEventAccessor<Sound>>(list));
        List<ISoundEventAccessor<Sound>> rest = new ArrayList<ISoundEventAccessor<Sound>>(list.subList(vanilla.size(), list.size()));
        list.clear();
        for (ModernSounds.Entry e : now) {
            list.add(new Sound(e.file.toString(), e.volume, e.pitch, e.weight, Sound.Type.FILE, e.stream));
            if (e.distance != 16) {
                far.computeIfAbsent(event, k -> new HashMap<ResourceLocation, Integer>()).put(e.file, e.distance);
            }
        }
        list.addAll(rest);
        return true;
    }

    @SuppressWarnings("unchecked")
    private static List<ISoundEventAccessor<Sound>> list(SoundEventAccessor accessor) {
        try {
            return (List<ISoundEventAccessor<Sound>>) ACCESSORS.get(accessor);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @return the distance an installed version gives this event's file, or null for 1.12.2's 16 */
    @Nullable
    public static Integer distance(ResourceLocation event, ResourceLocation file) {
        Map<ResourceLocation, Integer> m = distances.get(event);
        return m == null ? null : m.get(file);
    }

    /**
     * P230: {@code SoundManager.getClampedVolume}'s answer, for a sound on its newer slider and from a quieter file.
     *
     * @param volume what 1.12.2 (and any other mod's patch before this one) worked out
     */
    public static float volume(float volume, ISound sound) {
        if (sound == null || gains.isEmpty() && categories.isEmpty()) {
            return volume;
        }
        ResourceLocation event = sound.getSoundLocation();
        if (event == null || !"minecraft".equals(event.getNamespace())) {
            return volume;
        }
        float v = volume;
        SoundCategory[] moved = categories.get(event.getPath());
        if (moved != null && sound.getCategory() == moved[0]) {
            float was = slider(moved[0]);
            float now = slider(moved[1]);
            if (was != now) {
                v = MathHelper.clamp(sound.getVolume() * now, 0.0F, 1.0F);
            }
        }
        Sound file = sound.getSound();
        if (file != null && "minecraft".equals(file.getSoundLocation().getNamespace())) {
            Float gain = gains.get(file.getSoundLocation().getPath());
            if (gain != null) {
                v *= gain;
            }
        }
        return v;
    }

    /** {@code SoundManager.getVolume}: the Master slider is the whole sound system's, not a sound's. */
    private static float slider(@Nullable SoundCategory category) {
        return category == null || category == SoundCategory.MASTER ? 1.0F : Minecraft.getMinecraft().gameSettings.getSoundLevel(category);
    }
}
