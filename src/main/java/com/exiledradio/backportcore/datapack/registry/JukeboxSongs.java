package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.datapack.PackFormat;

import com.google.gson.JsonObject;

import net.minecraft.item.Item;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Jukebox songs ({@code jukebox_song/}, 1.21+): each disc's length and comparator signal. Core ships 26.3's files;
 * a disc's song is found by its item's name ({@code record_13} plays {@code minecraft:13},
 * {@code music_disc_otherside} plays {@code minecraft:otherside}) or bound with {@link #bind}.
 *
 * <p>A data pack's file over a song changes its {@code length_in_seconds} (Game Drops' playlists move on after it)
 * and {@code comparator_output} (a jukebox's signal, Core's P41). A new song needs an item to play it, which 1.12.2's
 * records cannot be made from data: it loads, and nothing plays it. Read at load complete from global packs and the
 * jars; the server uses both values, so a world's packs are not read (the client shows the length too).
 *
 * @since 1.9.0
 */
public final class JukeboxSongs {

    /** One song. */
    public static final class Song {
        public final ResourceLocation soundEvent;
        public final float lengthInSeconds;
        public final int comparatorOutput;

        public Song(ResourceLocation soundEvent, float lengthInSeconds, int comparatorOutput) {
            this.soundEvent = soundEvent;
            this.lengthInSeconds = lengthInSeconds;
            this.comparatorOutput = comparatorOutput;
        }

        /** @return the length in ticks */
        public int lengthTicks() {
            return Math.round(this.lengthInSeconds * 20.0F);
        }
    }

    public static final DataRegistry<Song> REGISTRY = new DataRegistry<Song>("jukebox_song", false, JukeboxSongs::read,
            "jukebox_song");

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
        if (format != null && existing == null && songItem(id.toString()) == null) {
            notes.note("a new song: no disc of 1.12.2's plays it");
        }
        return new Song(event, json.get("length_in_seconds").getAsFloat(), out);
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

    /** @return the song a disc plays, or null */
    @Nullable
    public static Song song(ItemStack disc) {
        if (disc == null || disc.isEmpty()) {
            return null;
        }
        String id = songId(disc.getItem());
        return id == null ? null : REGISTRY.get(id);
    }

    /** @return the song's length in ticks, or -1 when the disc's song is unknown */
    public static int lengthTicks(ItemStack disc) {
        Song s = song(disc);
        return s == null ? -1 : s.lengthTicks();
    }

    /**
     * Core's P41: the comparator signal a data pack gave this disc's song, or -1 when no pack changed it (the disc's
     * own or 1.12.2's answer stands).
     */
    public static int packSignal(ItemStack disc) {
        if (disc == null || disc.isEmpty()) {
            return -1;
        }
        String id = songId(disc.getItem());
        if (id == null || !REGISTRY.fromPack(id)) {
            return -1;
        }
        Song s = REGISTRY.get(id);
        return s == null ? -1 : s.comparatorOutput;
    }

    /** @return a disc item that plays this song, or null */
    @Nullable
    private static Item songItem(String song) {
        for (Item item : net.minecraftforge.fml.common.registry.ForgeRegistries.ITEMS) {
            if (song.equals(songId(item))) {
                return item;
            }
        }
        return null;
    }
}
