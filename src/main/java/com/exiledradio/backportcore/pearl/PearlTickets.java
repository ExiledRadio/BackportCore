package com.exiledradio.backportcore.pearl;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 1.21.2's {@code ender_pearl} chunk ticket over Forge's tickets: one ticket per pearl forcing the 3 by 3 chunks around
 * it (a radius 2 ticket: the pearl's chunk entity-ticking, its neighbors block-ticking), renewed while the pearl lives
 * and its owner is online, and released {@value EnderPearls#TICKET_TICKS} ticks after the last renewal. Forced chunks
 * also keep their dimension loaded (today's ticket flag {@code KEEP_DIMENSION_ACTIVE}). The tickets are not kept over a
 * restart: the pearls are saved with their players, and logging in places them again.
 *
 * @since 1.9.0
 */
public final class PearlTickets {

    private static final Logger LOG = LogManager.getLogger("Backport Core");

    /** Marks a pearl's ticket in its mod data, so the loading callback releases it ({@code mcfunction.ForcedChunks}). */
    public static final String MARK = "bcEnderPearl";

    private static final class Entry {
        final ForgeChunkManager.Ticket ticket;
        final ChunkPos center;
        long until;

        Entry(ForgeChunkManager.Ticket ticket, ChunkPos center) {
            this.ticket = ticket;
            this.center = center;
        }
    }

    private static final Map<WorldServer, Map<UUID, Entry>> TICKETS = new WeakHashMap<WorldServer, Map<UUID, Entry>>();
    private static boolean warned;

    private PearlTickets() {
    }

    /** A pearl's tick: the ticket follows it into a new chunk and lasts 40 ticks from now. */
    static void renew(WorldServer world, Entity pearl) {
        place(world, new ChunkPos(MathHelper.floor(pearl.posX) >> 4,
                MathHelper.floor(pearl.posZ) >> 4), pearl.getUniqueID());
    }

    /** {@code ServerPlayer.placeEnderPearlTicket}. */
    public static void place(WorldServer world, ChunkPos center, UUID pearl) {
        Map<UUID, Entry> tickets = TICKETS.get(world);
        if (tickets == null) {
            tickets = new HashMap<UUID, Entry>();
            TICKETS.put(world, tickets);
        }
        Entry e = tickets.get(pearl);
        if (e == null || !e.center.equals(center)) {
            ForgeChunkManager.Ticket t = request(world);
            if (t == null) {
                return;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    ChunkPos p = new ChunkPos(center.x + dx, center.z + dz);
                    ForgeChunkManager.forceChunk(t, p);
                    world.getChunkProvider().provideChunk(p.x, p.z);
                }
            }
            // The old ticket goes after the new one holds its chunks, so the chunks both cover never drop.
            if (e != null) {
                ForgeChunkManager.releaseTicket(e.ticket);
            }
            e = new Entry(t, center);
            tickets.put(pearl, e);
        }
        e.until = world.getTotalWorldTime() + EnderPearls.TICKET_TICKS;
    }

    private static ForgeChunkManager.Ticket request(WorldServer world) {
        ModContainer c = Loader.instance().getIndexedModList().get(BackportCore.MOD_ID);
        ForgeChunkManager.Ticket t = c == null ? null : ForgeChunkManager.requestTicket(c.getMod(), world, ForgeChunkManager.Type.NORMAL);
        if (t == null) {
            if (!warned) {
                warned = true;
                LOG.warn("Ender pearls: Forge gave no chunk ticket (its forgeChunkLoading.cfg caps {}'s tickets); pearls past the cap"
                        + " do not keep their chunks loaded", BackportCore.MOD_ID);
            }
            return null;
        }
        t.getModData().setBoolean(MARK, true);
        if (t.getMaxChunkListDepth() < 9) {
            t.setChunkListDepth(Math.min(9, ForgeChunkManager.getMaxChunkDepthFor(BackportCore.MOD_ID)));
        }
        return t;
    }

    /** Releases the tickets whose 40 ticks are over. */
    static void expire(WorldServer world) {
        Map<UUID, Entry> tickets = TICKETS.get(world);
        if (tickets == null || tickets.isEmpty() || !loaded(world)) {
            return;
        }
        long now = world.getTotalWorldTime();
        for (Iterator<Entry> it = tickets.values().iterator(); it.hasNext(); ) {
            Entry e = it.next();
            if (e.until <= now) {
                ForgeChunkManager.releaseTicket(e.ticket);
                it.remove();
            }
        }
    }

    /** @return true while the pearl holds a ticket on this chunk (its own or a neighbor) */
    public static boolean holds(WorldServer world, UUID pearl, ChunkPos chunk) {
        Map<UUID, Entry> tickets = TICKETS.get(world);
        Entry e = tickets == null ? null : tickets.get(pearl);
        return e != null && Math.abs(e.center.x - chunk.x) <= 1 && Math.abs(e.center.z - chunk.z) <= 1;
    }

    /** @return how many pearl tickets this world holds */
    public static int count(WorldServer world) {
        Map<UUID, Entry> tickets = TICKETS.get(world);
        return tickets == null ? 0 : tickets.size();
    }

    /**
     * Server stop: forget the tickets without releasing them. FMLServerStoppingEvent comes after the server stopped
     * running, when a dimension unloading in the last tick has made ForgeChunkManager.unloadWorld clear every world's
     * ticket map (releasing then threw). A saved pearl ticket is dropped on the next load (mcfunction/ForcedChunks).
     */
    static void clear() {
        TICKETS.clear();
    }

    /** A world that unloads takes its pearls' tickets with it. */
    static void unload(WorldServer world) {
        TICKETS.remove(world);
    }

    private static boolean loaded(WorldServer world) {
        return world != null && DimensionManager.getWorld(world.provider.getDimension()) == world;
    }
}
