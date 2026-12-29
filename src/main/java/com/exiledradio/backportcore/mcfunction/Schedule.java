package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * {@code /schedule}: functions and function tags due at a game time, saved with the world
 * ({@code data/backportcore_schedule.dat}) as today's game keeps them in {@code level.dat}.
 *
 * @since 1.9.0
 */
public final class Schedule extends WorldSavedData {

    public static final String NAME = "backportcore_schedule";

    /** One scheduled call. */
    static final class Event {
        final ResourceLocation id;
        final boolean tag;
        final long time;

        Event(ResourceLocation id, boolean tag, long time) {
            this.id = id;
            this.tag = tag;
            this.time = time;
        }
    }

    private final List<Event> events = new ArrayList<Event>();

    public Schedule(String name) {
        super(name);
    }

    public static Schedule of(MinecraftServer server) {
        MapStorage storage = server.getWorld(0).getMapStorage();
        Schedule s = (Schedule) storage.getOrLoadData(Schedule.class, NAME);
        if (s == null) {
            s = new Schedule(NAME);
            storage.setData(NAME, s);
        }
        return s;
    }

    static long now(MinecraftServer server) {
        return server.getWorld(0).getTotalWorldTime();
    }

    /**
     * @param replace drop the id's earlier entries first (today's default)
     */
    public void add(ResourceLocation id, boolean tag, long time, boolean replace) {
        if (replace) {
            remove(id, tag);
        }
        events.add(new Event(id, tag, time));
        markDirty();
    }

    /** @return how many entries of the id (function or tag) were removed */
    public int remove(ResourceLocation id, boolean tag) {
        int n = 0;
        for (Iterator<Event> it = events.iterator(); it.hasNext(); ) {
            Event e = it.next();
            if (e.id.equals(id) && e.tag == tag) {
                it.remove();
                n++;
            }
        }
        if (n > 0) {
            markDirty();
        }
        return n;
    }

    /** {@code /schedule clear}, which names {@code #tag} or a function. */
    public int clear(String name) {
        boolean tag = name.startsWith("#");
        return remove(Functions.id(tag ? name.substring(1) : name), tag);
    }

    static void tick(Engine engine, MinecraftServer server) {
        Schedule s = of(server);
        if (s.events.isEmpty()) {
            return;
        }
        long now = now(server);
        List<Event> due = new ArrayList<Event>();
        for (Iterator<Event> it = s.events.iterator(); it.hasNext(); ) {
            Event e = it.next();
            if (e.time <= now) {
                due.add(e);
                it.remove();
            }
        }
        if (due.isEmpty()) {
            return;
        }
        s.markDirty();
        Functions functions = Functions.get();
        if (functions == null) {
            return;
        }
        Source source = Source.gameLoop(server);
        for (Event e : due) {
            List<McFunction> list = new ArrayList<McFunction>();
            if (e.tag) {
                list.addAll(functions.tag(e.id));
            } else {
                McFunction f = functions.function(e.id);
                if (f == null) {
                    BackportCore.LOGGER.warn("Scheduled function {} is not loaded; it is dropped.", e.id);
                    continue;
                }
                list.add(f);
            }
            for (McFunction f : list) {
                try {
                    Exec.call(engine, f, source, null);
                } catch (CommandSyntaxException ex) {
                    BackportCore.LOGGER.error("Scheduled function {} failed: {}", f.id, ex.getMessage());
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.error("Scheduled function {} threw an error.", f.id, ex);
                }
            }
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        events.clear();
        NBTTagList list = nbt.getTagList("Events", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound c = list.getCompoundTagAt(i);
            try {
                events.add(new Event(ResourceIds.of(c.getString("Name")), "tag".equals(c.getString("Type")), c.getLong("TriggerTime")));
            } catch (RuntimeException ignored) {
                // a bad id: dropped
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Event e : events) {
            NBTTagCompound c = new NBTTagCompound();
            c.setString("Name", e.id.toString());
            c.setString("Type", e.tag ? "tag" : "function");
            c.setLong("TriggerTime", e.time);
            list.appendTag(c);
        }
        nbt.setTag("Events", list);
        return nbt;
    }
}
