package com.exiledradio.backportcore.presentation.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundEventAccessor;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.IOUtils;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Quietly drops a backport music or record sound that has nothing to play, so vanilla's sound manager
 * neither tries it nor logs "Unable to play empty soundEvent". Harmless when the files are installed.
 */
@SideOnly(Side.CLIENT)
public final class MusicSilence {

    private static final Set<String> MUSIC_OWNERS = new HashSet<String>(Arrays.asList(
            "cavesandcliffsbackport", "gamedropsbackport", "netherupdatebackport", "trailsandtalesbackport",
            "trickytrialsbackport", "updateaquaticbackport", "wildupdatebackport"
    ));

    /** For the client self-test: the last sound dropped. */
    public static volatile String lastDropped;

    static boolean isOwner(String namespace) {
        return namespace != null && MUSIC_OWNERS.contains(namespace);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlaySound(PlaySoundEvent event) {
        ISound sound = event.getResultSound();
        if (sound == null || sound.getCategory() != SoundCategory.MUSIC && sound.getCategory() != SoundCategory.RECORDS) {
            return;
        }
        ResourceLocation name = sound.getSoundLocation();
        if (name == null || !isOwner(name.getNamespace())) {
            return;
        }
        if (!playable(Minecraft.getMinecraft().getSoundHandler(), name)) {
            event.setResultSound(null);
            lastDropped = name.toString();
        }
    }

    /** @return true when the event has a sound to play (an event the sound lists name, with any weight) */
    static boolean playable(SoundHandler handler, ResourceLocation event) {
        SoundEventAccessor accessor = handler.getAccessor(event);
        return accessor != null && accessor.getWeight() > 0;
    }

    /**
     * @return false only when a backport's music event has nothing to play;
     *         true for anything else (vanilla's events, another mod's, or a playable backport event)
     */
    static boolean playable(Minecraft mc, @Nullable SoundEvent event) {
        if (event == null || !isOwner(event.getSoundName().getNamespace())) {
            return true;
        }
        return playable(mc.getSoundHandler(), event.getSoundName());
    }

    /** @return true when the sound file ({@code namespace:path}, as sounds.json names it) is in a loaded pack */
    static boolean fileExists(Minecraft mc, String soundName) {
        ResourceLocation name = new ResourceLocation(soundName);
        ResourceLocation ogg = new ResourceLocation(name.getNamespace(), "sounds/" + name.getPath() + ".ogg");
        IResourceManager manager = mc.getResourceManager();
        IResource resource = null;
        try {
            resource = manager.getResource(ogg);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            IOUtils.closeQuietly(resource);
        }
    }
}
