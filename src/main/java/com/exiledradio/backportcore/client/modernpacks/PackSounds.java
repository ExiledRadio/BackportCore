package com.exiledradio.backportcore.client.modernpacks;

import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * Today's sound event ids on this client.
 *
 * @since 1.9.0
 */
public final class PackSounds {

    private PackSounds() {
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
        ResourceLocation old = new ResourceLocation("minecraft", PackNames.sound(path));
        if (sounds.getAccessor(old) != null) {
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
