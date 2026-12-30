package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

/** What an item plays: a jukebox song or a goat horn's instrument. */
final class MusicComponents {

    private MusicComponents() {
    }

    /** The song a jukebox plays from it ({@link JukeboxSongs}). */
    static final class JukeboxPlayable implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            // 26.x: the song's id; 1.21-1.21.4: {song, show_in_tooltip}.
            TooltipComponents.hide(s, TooltipComponents.HIDE_OTHER, v);
            String song = Components.full((v.isJsonObject() ? v.getAsJsonObject().get("song") : v).getAsString());
            Components.unbag(s, "!" + JukeboxSongs.COMPONENT);
            if (song.equals(JukeboxSongs.songId(s.getItem()))) {
                Components.unbag(s, JukeboxSongs.COMPONENT);
            } else {
                Components.bag(s, JukeboxSongs.COMPONENT, new JsonPrimitive(song));
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            Components.unbag(s, JukeboxSongs.COMPONENT);
            if (JukeboxSongs.playable(s)) {
                Components.bag(s, "!" + JukeboxSongs.COMPONENT, new JsonObject());
            }
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            String song = JukeboxSongs.songId(s);
            return song == null || song.equals(JukeboxSongs.songId(s.getItem())) ? null : new JsonPrimitive(song);
        }
    }

    /** The sound of Wild Update's goat horn. */
    static final class Instrument implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            if (!v.isJsonPrimitive()) {
                // An inline instrument (1.21.2): nothing plays it here.
                Components.bag(s, "minecraft:instrument", v);
                return s;
            }
            // Wild Update's goat horns.
            Components.tag(s).setString("instrument", Components.full(v.getAsString()));
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "instrument");
            Components.unbag(s, "minecraft:instrument");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound bag = Components.bagOf(s);
            if (bag != null && bag.hasKey("minecraft:instrument")) {
                return Nbt.toJson(bag.getTag("minecraft:instrument"));
            }
            return s.hasTagCompound() && s.getTagCompound().hasKey("instrument", Constants.NBT.TAG_STRING)
                    ? new JsonPrimitive(s.getTagCompound().getString("instrument")) : null;
        }
    }
}
