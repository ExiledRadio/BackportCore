package com.exiledradio.backportcore.sound;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketSoundEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.PlaySoundAtEntityEvent;

/**
 * P233: the thunder of {@code EntityLightningBolt.onUpdate}. 1.12.2 sends it to every player of the dimension, at full
 * volume however far away. Since 1.17 each client plays it for the bolts it is sent, and a bolt is sent to players
 * within 256 blocks or the server's view distance, whichever is less, measured level ({@link ModernSounds.Rule#NEAR_THUNDER}).
 */
public final class Thunder {

    /** {@code EntityType.LIGHTNING_BOLT}'s tracking range, 16 chunks. */
    public static final double RANGE = 256.0D;

    private Thunder() {
    }

    /** @return how far away thunder is heard with this server view distance, in chunks */
    public static double range(int viewDistance) {
        return Math.min(RANGE, viewDistance * 16.0D);
    }

    public static boolean reaches(double range, double dx, double dz) {
        return dx * dx + dz * dz <= range * range;
    }

    /** In place of the thunder's {@code World.playSound}; the same parameters. */
    public static void play(World world, EntityPlayer except, double x, double y, double z, SoundEvent sound, SoundCategory category,
                            float volume, float pitch) {
        MinecraftServer server = world.getMinecraftServer();
        if (!(world instanceof WorldServer) || server == null || !ModernSounds.uses(ModernSounds.Rule.NEAR_THUNDER)) {
            world.playSound(except, x, y, z, sound, category, volume, pitch);
            return;
        }
        // As World.playSound does, so a mod that changes or silences thunder still can.
        PlaySoundAtEntityEvent event = ForgeEventFactory.onPlaySoundAtEntity(except, sound, category, volume, pitch);
        if (event.isCanceled() || event.getSound() == null) {
            return;
        }
        double range = range(server.getPlayerList().getViewDistance());
        for (EntityPlayer player : world.playerEntities) {
            if (player != except && player instanceof EntityPlayerMP && reaches(range, player.posX - x, player.posZ - z)) {
                ((EntityPlayerMP) player).connection.sendPacket(
                        new SPacketSoundEffect(event.getSound(), event.getCategory(), x, y, z, event.getVolume(), event.getPitch()));
            }
        }
    }
}
