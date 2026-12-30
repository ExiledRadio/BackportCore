package com.exiledradio.backportcore.mechanics.client;

import com.exiledradio.backportcore.client.modernpacks.PackSounds;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.mechanics.Jukeboxes;

import com.google.gson.JsonElement;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * The client's side of data pack songs ({@link Jukeboxes}): the sound at the jukebox ({@code LevelEventHandler.playJukeboxSong}),
 * the "Now Playing" line, and the song's line in the tooltip ({@code JukeboxPlayable.addToTooltip}).
 *
 * @since 1.9.0
 */
public final class JukeboxClient {

    private static final int HIDE_OTHER = 32;
    /** For the client tests: the last song played, {@code <pos> <sound> <description>}. */
    @Nullable
    private static volatile String lastPlayed;

    private JukeboxClient() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new JukeboxClient());
        Jukeboxes.setClient((pos, sound, description) ->
                Minecraft.getMinecraft().addScheduledTask(() -> play(pos, sound, description)));
    }

    private static void play(BlockPos pos, String sound, @Nullable JsonElement description) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            return;
        }
        ResourceLocation id = PackSounds.resolve(sound);
        SoundEvent known = ForgeRegistries.SOUND_EVENTS.getValue(id);
        // The renderer stops what played there, keeps the sound by its jukebox and makes parrots dance.
        mc.world.playRecord(pos, known != null ? known : new SoundEvent(id));
        String name = text(description);
        if (!name.isEmpty()) {
            mc.ingameGUI.setRecordPlayingMessage(name);
        }
        lastPlayed = pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + id + " " + name;
    }

    /** @return the description in the player's language, with its formatting codes */
    static String text(@Nullable JsonElement description) {
        if (description == null) {
            return "";
        }
        ITextComponent c = Texts.build(description);
        String s = c.getFormattedText();
        // 1.12.2 ends each part with a reset.
        while (s.endsWith("\u00a7r")) {
            s = s.substring(0, s.length() - 2);
        }
        return s;
    }

    /** Where 26.4 writes it, under the name; a disc's own line gives way to its pack's. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (event.getToolTip().isEmpty() || !JukeboxSongs.custom(stack)) {
            return;
        }
        if (stack.hasTagCompound() && (stack.getTagCompound().getInteger("HideFlags") & HIDE_OTHER) != 0) {
            return;
        }
        if (stack.getItem() instanceof ItemRecord && event.getToolTip().size() > 1
                && event.getToolTip().get(1).contains(((ItemRecord) stack.getItem()).getRecordNameLocal())) {
            event.getToolTip().remove(1);
        }
        JukeboxSongs.Song song = JukeboxSongs.song(stack);
        if (song != null && song.description != null) {
            event.getToolTip().add(1, TextFormatting.GRAY + text(song.description).replace("\u00a7r", "\u00a7r" + TextFormatting.GRAY));
        }
    }

    @Nullable
    public static String lastPlayed() {
        return lastPlayed;
    }
}
