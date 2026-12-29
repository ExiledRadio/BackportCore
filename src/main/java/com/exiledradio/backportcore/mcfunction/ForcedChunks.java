package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.pearl.PearlTickets;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code /forceload} over Forge's chunk tickets: one ticket per dimension, its chunk list kept in the ticket's own data
 * so Forge saves it with the world and gives it back when the world loads.
 *
 * @since 1.9.0
 */
public final class ForcedChunks {

    private ForcedChunks() {
    }

    private static final Map<Integer, ForgeChunkManager.Ticket> TICKETS = new HashMap<Integer, ForgeChunkManager.Ticket>();

    private static Object mod() {
        ModContainer c = Loader.instance().getIndexedModList().get(BackportCore.MOD_ID);
        return c == null ? null : c.getMod();
    }

    public static void preInit() {
        Object mod = mod();
        if (mod == null) {
            return;
        }
        ForgeChunkManager.setForcedChunkLoadingCallback(mod, (tickets, world) -> {
            for (ForgeChunkManager.Ticket t : tickets) {
                // An ender pearl's ticket (pearl/PearlTickets) does not outlast a restart: the pearl went with its player.
                if (t.getModData().getBoolean(PearlTickets.MARK)) {
                    ForgeChunkManager.releaseTicket(t);
                    continue;
                }
                if (!t.getModData().getBoolean("bcForceload")) {
                    continue;
                }
                TICKETS.put(world.provider.getDimension(), t);
                NBTTagList list = t.getModData().getTagList("chunks", 10);
                for (int i = 0; i < list.tagCount(); i++) {
                    NBTTagCompound c = list.getCompoundTagAt(i);
                    ForgeChunkManager.forceChunk(t, new ChunkPos(c.getInteger("x"), c.getInteger("z")));
                }
            }
        });
    }

    private static ForgeChunkManager.Ticket ticket(World w, boolean create) {
        int dim = w.provider.getDimension();
        ForgeChunkManager.Ticket t = TICKETS.get(dim);
        if (t != null && t.world != w) {
            TICKETS.remove(dim);
            t = null;
        }
        if (t == null && create) {
            Object mod = mod();
            t = mod == null ? null : ForgeChunkManager.requestTicket(mod, w, ForgeChunkManager.Type.NORMAL);
            if (t != null) {
                t.getModData().setBoolean("bcForceload", true);
                t.setChunkListDepth(Math.max(t.getMaxChunkListDepth(), 1));
                TICKETS.put(dim, t);
            }
        }
        return t;
    }

    private static NBTTagList chunks(ForgeChunkManager.Ticket t) {
        NBTTagList list = t.getModData().getTagList("chunks", 10);
        t.getModData().setTag("chunks", list);
        return list;
    }

    /** @return true when that changed the chunk's state */
    public static boolean set(WorldServer w, ChunkPos pos, boolean force) {
        ForgeChunkManager.Ticket t = ticket(w, force);
        if (t == null) {
            return false;
        }
        NBTTagList list = chunks(t);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound c = list.getCompoundTagAt(i);
            if (c.getInteger("x") == pos.x && c.getInteger("z") == pos.z) {
                if (force) {
                    return false;
                }
                list.removeTag(i);
                ForgeChunkManager.unforceChunk(t, pos);
                return true;
            }
        }
        if (!force) {
            return false;
        }
        NBTTagCompound c = new NBTTagCompound();
        c.setInteger("x", pos.x);
        c.setInteger("z", pos.z);
        list.appendTag(c);
        // Forge caps a ticket's chunks by its config; today's game has no cap below 256 per command.
        if (list.tagCount() > t.getMaxChunkListDepth()) {
            t.setChunkListDepth(Math.min(list.tagCount(), ForgeChunkManager.getMaxChunkDepthFor(BackportCore.MOD_ID)));
        }
        ForgeChunkManager.forceChunk(t, pos);
        w.getChunkProvider().provideChunk(pos.x, pos.z);
        return true;
    }

    public static List<ChunkPos> list(WorldServer w) {
        List<ChunkPos> out = new ArrayList<ChunkPos>();
        ForgeChunkManager.Ticket t = ticket(w, false);
        if (t != null) {
            NBTTagList list = chunks(t);
            for (int i = 0; i < list.tagCount(); i++) {
                out.add(new ChunkPos(list.getCompoundTagAt(i).getInteger("x"), list.getCompoundTagAt(i).getInteger("z")));
            }
        }
        return out;
    }

    public static boolean isForced(WorldServer w, ChunkPos pos) {
        return list(w).contains(pos);
    }

    public static int removeAll(WorldServer w) {
        List<ChunkPos> all = list(w);
        for (ChunkPos p : all) {
            set(w, p, false);
        }
        return all.size();
    }

    public static void serverStopped() {
        TICKETS.clear();
    }
}
