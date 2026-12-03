package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.music.BackportMusic;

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

/**
 * Core 1.7.0: the backports' music without Backport Music ({@link BackportMusic}). The backports still register
 * every music event and list each one in their {@code sounds.json} (vanilla tracks included), but the backports' own
 * tracks and disc audio come only with Backport Music. A music or record sound of a backport that has nothing to play
 * is dropped here, at the end of Forge's sound event, so vanilla's sound manager neither tries it nor logs "Unable to
 * play empty soundEvent". With Backport Music installed nothing here runs.
 */
@SideOnly(Side.CLIENT)
public final class MusicSilence {

    /** Read once: mods do not come and go while the game runs. */
    private static Boolean musicInstalled;

    /** For the client self-test: the last sound dropped. */
    public static volatile String lastDropped;

    static boolean musicInstalled() {
        if (musicInstalled == null) {
            musicInstalled = BackportMusic.installed();
        }
        return musicInstalled;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlaySound(PlaySoundEvent event) {
        if (musicInstalled()) {
            return;
        }
        ISound sound = event.getResultSound();
        if (sound == null || sound.getCategory() != SoundCategory.MUSIC && sound.getCategory() != SoundCategory.RECORDS) {
            return;
        }
        ResourceLocation name = sound.getSoundLocation();
        if (name == null || !BackportMusic.isOwner(name.getNamespace())) {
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
     * @return false only when Backport Music is not installed and a backport's music event has nothing to play;
     *         true for anything else (vanilla's events, another mod's, or whenever Backport Music is installed)
     */
    static boolean playable(Minecraft mc, @Nullable SoundEvent event) {
        if (event == null || musicInstalled() || !BackportMusic.isOwner(event.getSoundName().getNamespace())) {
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
