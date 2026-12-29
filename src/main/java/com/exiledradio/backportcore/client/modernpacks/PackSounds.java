package com.exiledradio.backportcore.client.modernpacks;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Field;

/**
 * Today's sound event ids on this client.
 *
 * @since 1.9.0
 */
public final class PackSounds {

    /** The event of a sound, final in 1.12.2. */
    private static final Field EVENT = ReflectionHelper.findField(
            PositionedSound.class, "positionedSoundLocation", "field_147664_a");

    private PackSounds() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new PackSounds());
    }

    /**
     * A sound asked for by today's name, which this game has under an older one or a backport's: {@code /playsound}, a
     * function, another mod. 1.12.2 would log "Unable to play unknown soundEvent". Since 1.9.5.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onPlay(PlaySoundEvent event) {
        ISound sound = event.getSound();
        if (!(sound instanceof PositionedSound)) {
            return;
        }
        ResourceLocation id = sound.getSoundLocation();
        if (id == null || !"minecraft".equals(id.getNamespace()) || Minecraft.getMinecraft().getSoundHandler().getAccessor(id) != null) {
            return;
        }
        ResourceLocation here = resolve(id.toString());
        if (!here.equals(id)) {
            try {
                EVENT.set(sound, here);
            } catch (IllegalAccessException e) {
                BackportCore.LOGGER.debug("Sound {} could not be played as {}.", id, here, e);
            }
        }
    }

    /**
     * @return the sound event to play for today's id: itself when a resource pack or mod has it, else 1.12.2's name of
     *         it ({@code minecraft:music_disc.cat} is {@code record.cat}), else a backport's copy of vanilla's
     *         ({@code music_disc.otherside}), else itself
     */
    public static ResourceLocation resolve(String today) {
        ResourceLocation id = ResourceIds.of(today);
        SoundHandler sounds = Minecraft.getMinecraft().getSoundHandler();
        if (sounds.getAccessor(id) != null || !"minecraft".equals(id.getNamespace())) {
            return id;
        }
        String path = id.getPath();
        ResourceLocation old = PackNames.oldSound(id, name -> sounds.getAccessor(name) != null);
        if (!old.equals(id)) {
            return old;
        }
        if (path.startsWith("music_disc.")) {
            old = new ResourceLocation("minecraft", "record." + path.substring("music_disc.".length()));
            if (sounds.getAccessor(old) != null) {
                return old;
            }
        }
        for (SoundEvent e : ForgeRegistries.SOUND_EVENTS) {
            ResourceLocation rl = e.getRegistryName();
            if (rl != null && rl.getPath().equals(path) && sounds.getAccessor(rl) != null) {
                return rl;
            }
        }
        return id;
    }
}
