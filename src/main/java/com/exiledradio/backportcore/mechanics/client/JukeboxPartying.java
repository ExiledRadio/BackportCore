package com.exiledradio.backportcore.mechanics.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Parrots dance while a backported music disc plays from a jukebox.
 *
 * <p>1.12.2 already does this for vanilla's twelve records: {@code ItemRecord.onItemUse} fires level event 1010 with
 * the item id, and {@code RenderGlobal.playRecord} calls {@code EntityLivingBase.setPartying} in a 3-block box. The
 * family's discs are {@code ItemRecord} subclasses and use that same path, so they should dance too. This is a
 * client-side backup, keyed to the record sound itself (the part that does play), for when that path does not notify
 * them. Vanilla {@code minecraft:record.*} sounds are left alone, so their dancing is still only vanilla's.
 *
 * <p>While one of our disc sounds is playing, nearby living entities are told the jukebox is partying each tick, so a
 * parrot that walks into range still starts. When the sound stops or the disc is taken out, they are told to stop.
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class JukeboxPartying {

    /** Jukebox positions whose backported disc sound we started, and the sound still meant to be playing there. */
    private static final Map<BlockPos, ISound> PLAYING = new HashMap<BlockPos, ISound>();

    private JukeboxPartying() {
    }

    /**
     * After other sound hooks (missing-file silence) have had their say: start partying when a backported disc
     * record sound begins at a block position.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void sound(PlaySoundEvent event) {
        ISound sound = event.getResultSound();
        if (sound == null || sound.getCategory() != SoundCategory.RECORDS || !isBackportedDisc(sound.getSoundLocation())) {
            return;
        }
        World world = Minecraft.getMinecraft().world;
        if (world == null) {
            return;
        }
        BlockPos pos = new BlockPos(sound.getXPosF(), sound.getYPosF(), sound.getZPosF());
        PLAYING.put(pos, sound);
        setPartying(world, pos, true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PLAYING.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        World world = mc.world;
        if (world == null) {
            PLAYING.clear();
            return;
        }
        SoundHandler sounds = mc.getSoundHandler();
        Iterator<Map.Entry<BlockPos, ISound>> it = PLAYING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, ISound> entry = it.next();
            BlockPos pos = entry.getKey();
            ISound sound = entry.getValue();
            if (sounds.isSoundPlaying(sound)) {
                setPartying(world, pos, true);
            } else {
                setPartying(world, pos, false);
                it.remove();
            }
        }
    }

    /**
     * @return true for a backported disc event ({@code <mod>:music_disc.<name>}); not vanilla's
     * {@code minecraft:record.*}, and not other record-category sounds (goat horns, note-block heads)
     */
    static boolean isBackportedDisc(ResourceLocation location) {
        return location != null && !"minecraft".equals(location.getNamespace())
                && location.getPath().startsWith("music_disc.");
    }

    /** The same box {@code RenderGlobal.setPartying} uses: the jukebox block grown by 3. */
    static void setPartying(World world, BlockPos pos, boolean partying) {
        for (EntityLivingBase entity : world.getEntitiesWithinAABB(EntityLivingBase.class,
                new AxisAlignedBB(pos).grow(3.0D))) {
            entity.setPartying(pos, partying);
        }
    }
}
