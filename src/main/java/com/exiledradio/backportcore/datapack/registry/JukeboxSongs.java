package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.datapack.PackFormat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.item.Item;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Jukebox songs ({@code jukebox_song/}, 1.21+): sound, description, length and comparator signal. Core ships 26.3's
 * files. What a stack plays, as in 26.4:
 * <ul>
 *   <li>the song its {@code jukebox_playable} component names, whatever the item (kept in the stack's
 *       {@link #COMPONENT_BAG});</li>
 *   <li>else its item's own: {@code record_13} plays {@code minecraft:13}, {@code music_disc_otherside}
 *       {@code minecraft:otherside}, or what {@link #bind} says;</li>
 *   <li>nothing when the component was taken off ({@code !jukebox_playable}) or names a song no pack has.</li>
 * </ul>
 *
 * <p>A song that comes from a component, or that a pack's file defines, is {@link #custom}: {@code mechanics.Jukeboxes}
 * plays it. Every other disc plays as 1.12.2 and its mod have it.
 *
 * @since 1.9.0
 */
public final class JukeboxSongs {

    /** One song. */
    public static final class Song {
        public final ResourceLocation soundEvent;
        public final float lengthInSeconds;
        public final int comparatorOutput;
        /** Its name as today's text component; null for a song made without one. */
        @Nullable
        public final JsonElement description;

        public Song(ResourceLocation soundEvent, float lengthInSeconds, int comparatorOutput) {
            this(soundEvent, lengthInSeconds, comparatorOutput, null);
        }

        public Song(ResourceLocation soundEvent, float lengthInSeconds, int comparatorOutput, @Nullable JsonElement description) {
            this.soundEvent = soundEvent;
            this.description = description;
            this.lengthInSeconds = lengthInSeconds;
            this.comparatorOutput = comparatorOutput;
        }

        /** @return the length in ticks */
        public int lengthTicks() {
            return MathHelper.ceil(this.lengthInSeconds * 20.0F);
        }
    }

    public static final DataRegistry<Song> REGISTRY = new DataRegistry<Song>("jukebox_song", false, JukeboxSongs::read,
            "jukebox_song");

    /** The component, and the item tag compound that keeps it ({@code datapack.component.Components.BAG}). */
    public static final String COMPONENT = "minecraft:jukebox_playable";
    private static final String COMPONENT_BAG = "BCComponents";

    private static final Map<Item, String> BOUND = new HashMap<Item, String>();

    private JukeboxSongs() {
    }

    static void init() {
    }

    private static Song read(ResourceLocation id, JsonObject json, @Nullable PackFormat format, @Nullable Song existing,
                             DataRegistry.Notes notes) {
        JsonObject sound = json.get("sound_event").isJsonObject() ? json.getAsJsonObject("sound_event") : null;
        ResourceLocation event = new ResourceLocation(sound != null ? sound.get("sound_id").getAsString()
                : json.get("sound_event").getAsString());
        int out = Math.max(0, Math.min(15, json.get("comparator_output").getAsInt()));
        float length = json.get("length_in_seconds").getAsFloat();
        if (!(length > 0.0F)) {
            notes.skip("length_in_seconds must be above 0");
            return null;
        }
        return new Song(event, length, out, json.get("description"));
    }

    /** A disc of a backport whose name does not say its song. */
    public static synchronized void bind(Item disc, String song) {
        BOUND.put(disc, DataRegistry.normalize(song));
    }

    /** @return the song id a disc plays, or null for an item that is no disc Core knows */
    @Nullable
    public static String songId(Item item) {
        synchronized (JukeboxSongs.class) {
            String bound = BOUND.get(item);
            if (bound != null) {
                return bound;
            }
        }
        if (!(item instanceof ItemRecord) || item.getRegistryName() == null) {
            return null;
        }
        String path = item.getRegistryName().getPath();
        if (path.startsWith("record_")) {
            path = path.substring(7);
        } else if (path.startsWith("music_disc_")) {
            path = path.substring(11);
        } else {
            return null;
        }
        String id = "minecraft:" + path;
        return REGISTRY.contains(id) ? id : null;
    }

    /** @return the song id the stack's {@code jukebox_playable} component names, "" when it was taken off, null without one */
    @Nullable
    private static String component(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey(COMPONENT_BAG, Constants.NBT.TAG_COMPOUND)) {
            return null;
        }
        NBTTagCompound bag = tag.getCompoundTag(COMPONENT_BAG);
        if (bag.hasKey("!" + COMPONENT)) {
            return "";
        }
        String id = bag.hasKey(COMPONENT, Constants.NBT.TAG_STRING) ? bag.getString(COMPONENT)
                : bag.getCompoundTag(COMPONENT).getString("song"); // 1.21-1.21.4's {song: "..."}
        return id.isEmpty() ? null : DataRegistry.normalize(id);
    }

    /** @return the id of the song this stack plays (its component's, else its item's), or null; the song may be missing */
    @Nullable
    public static String songId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String own = component(stack);
        return own == null ? songId(stack.getItem()) : own.isEmpty() ? null : own;
    }

    /** @return the song a stack plays, or null */
    @Nullable
    public static Song song(ItemStack disc) {
        String id = songId(disc);
        return id == null ? null : REGISTRY.get(id);
    }

    /**
     * @return true when the song is today's data, not 1.12.2's disc: a component names it, or a pack's file defines the
     *         disc's own song. {@code mechanics.Jukeboxes} plays those
     */
    public static boolean custom(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (component(stack) != null) {
            return true;
        }
        String id = songId(stack.getItem());
        return id != null && REGISTRY.fromPack(id);
    }

    /** 26.4's {@code isMusicDisc}: a jukebox takes it. A 1.12.2 disc whose song Core does not know counts. */
    public static boolean playable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return component(stack) != null ? song(stack) != null : stack.getItem() instanceof ItemRecord;
    }

    /** @return true while a pack defines a song */
    public static boolean packSongs() {
        return !REGISTRY.packIds().isEmpty();
    }

    /** @return the song's length in ticks, or -1 when the disc's song is unknown */
    public static int lengthTicks(ItemStack disc) {
        Song s = song(disc);
        return s == null ? -1 : s.lengthTicks();
    }

    /**
     * Core's P41: the comparator signal of a {@link #custom} song (0 when no pack has it), or -1 for any other disc (its
     * own or 1.12.2's answer stands).
     */
    public static int packSignal(ItemStack disc) {
        if (!custom(disc)) {
            return -1;
        }
        Song s = song(disc);
        return s == null ? 0 : s.comparatorOutput;
    }
}
