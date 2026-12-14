package com.exiledradio.backportcore.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.SPacketEntityAttach;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Leads are drawn whichever end a player comes to see first. 1.12.2 tells a client who holds a mob's lead only with the
 * mob's chunk, and the client forgets it when it does not know the holder yet; nothing is sent again when a player comes
 * back into range of the two. Vanilla's holders are mostly players and fences; a wandering trader's llamas lost their
 * leads. Today's game sends it as a player starts to track the mob, and the client waits for the holder. Here it is sent
 * as the player starts to track either of them. Since 1.9.0.
 */
public final class LeadSync {

    /** Further than any lead reaches before it snaps. */
    private static final double REACH = 16.0D;

    /** @return what to tell a player who starts to see this entity: its own lead, and those it holds */
    public static List<SPacketEntityAttach> leads(Entity seen) {
        List<SPacketEntityAttach> out = new ArrayList<SPacketEntityAttach>();
        if (seen instanceof EntityLiving && held((EntityLiving) seen) != null) {
            out.add(new SPacketEntityAttach(seen, held((EntityLiving) seen)));
        }
        for (EntityLiving mob : seen.world.getEntitiesWithinAABB(EntityLiving.class, seen.getEntityBoundingBox().grow(REACH))) {
            if (mob != seen && held(mob) == seen) {
                out.add(new SPacketEntityAttach(mob, seen));
            }
        }
        return out;
    }

    private static Entity held(EntityLiving mob) {
        return mob.getLeashed() ? mob.getLeashHolder() : null;
    }

    @SubscribeEvent
    public void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntityPlayer() instanceof EntityPlayerMP && ((EntityPlayerMP) event.getEntityPlayer()).connection != null) {
            for (SPacketEntityAttach p : leads(event.getTarget())) {
                ((EntityPlayerMP) event.getEntityPlayer()).connection.sendPacket(p);
            }
        }
    }
}
