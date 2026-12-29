package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.mcfunction.text.Texts;

import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketChat;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.network.play.server.SPacketCustomSound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ChatType;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

/**
 * A pack's jukebox song for players whose client lacks Core: the sound by its name, which a resource pack brings, with
 * 1.12.2's own packets, and the line over the hotbar.
 *
 * @since 1.9.0
 */
public final class JoinSongs {

    /** Dimension and place to the sound sent from there. On the server's thread. */
    private static final Map<String, String> PLAYING = new HashMap<String, String>();

    private JoinSongs() {
    }

    private static boolean here(EntityPlayer player) {
        return player instanceof EntityPlayerMP && ((EntityPlayerMP) player).connection != null
                && ((EntityPlayerMP) player).connection.netManager.channel() != null
                && ((EntityPlayerMP) player).connection.netManager.channel().pipeline().get(JoinConnection.NAME) != null;
    }

    private static String key(World world, BlockPos pos) {
        return world.provider.getDimension() + " " + pos.toLong();
    }

    /** A jukebox starts a song that is a pack's. */
    public static void play(World world, BlockPos pos, JukeboxSongs.Song song, double range) {
        if (JoinHooks.connections.get() == 0) {
            return;
        }
        stop(world, pos);
        String sound = name(song.soundEvent);
        for (EntityPlayer player : world.playerEntities) {
            if (here(player) && player.getDistanceSq(pos) < range * range) {
                EntityPlayerMP p = (EntityPlayerMP) player;
                p.connection.sendPacket(new SPacketCustomSound(sound, SoundCategory.RECORDS, pos.getX(), pos.getY(), pos.getZ(), 4.0F, 1.0F));
                if (song.description != null) {
                    ITextComponent line = new TextComponentTranslation("record.nowPlaying",
                            new TextComponentString(Texts.build(song.description).getUnformattedText()));
                    line.getStyle().setColor(TextFormatting.AQUA);
                    p.connection.sendPacket(new SPacketChat(line, ChatType.GAME_INFO));
                }
                PLAYING.put(key(world, pos), sound);
            }
        }
    }

    /** The song from there is over, or its disc was taken. */
    public static void stop(World world, BlockPos pos) {
        String sound = PLAYING.isEmpty() ? null : PLAYING.remove(key(world, pos));
        if (sound == null) {
            return;
        }
        for (EntityPlayer player : world.playerEntities) {
            if (here(player)) {
                PacketBuffer b = new PacketBuffer(Unpooled.buffer());
                b.writeString(SoundCategory.RECORDS.getName());
                b.writeString(sound);
                ((EntityPlayerMP) player).connection.sendPacket(new SPacketCustomPayload("MC|StopSound", b));
            }
        }
    }

    /** @return true while such a song plays somewhere */
    public static boolean any() {
        return !PLAYING.isEmpty();
    }

    /** Vanilla's sounds by 1.12.2's names; a pack's by its own. */
    static String name(ResourceLocation today) {
        if (!"minecraft".equals(today.getNamespace()) || ForgeRegistries.SOUND_EVENTS.containsKey(today)) {
            return today.toString();
        }
        String path = today.getPath();
        ResourceLocation old = new ResourceLocation("minecraft", path.startsWith("music_disc.") ? "record." + path.substring(11) : path);
        return ForgeRegistries.SOUND_EVENTS.containsKey(old) ? old.toString() : today.toString();
    }
}
