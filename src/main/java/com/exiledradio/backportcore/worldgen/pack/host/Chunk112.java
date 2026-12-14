package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.worldgen.WideBiomes;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** A new chunk's biomes: this game's bytes, or the numbers past 255 of Roughly Enough IDs and Just Enough IDs. */
public final class Chunk112 {
    private static final Method WIDE;
    private static final Method READ;
    /** Core's own numbers past 255. */
    private static final boolean OWN;
    /** What was put in, to be put in again once the chunk is in the world: those mods fill it from the bytes then. */
    private static final Map<Chunk, int[]> MADE = Collections.synchronizedMap(new WeakHashMap<Chunk, int[]>());

    static {
        Method wide = null;
        Method read = null;
        try {
            Class<?> c = Class.forName("org.dimdev.jeid.INewChunk", false, Chunk112.class.getClassLoader());
            if (c.isAssignableFrom(Chunk.class)) {
                read = c.getMethod("getIntBiomeArray");
                wide = c.getMethod("setIntBiomeArray", int[].class);
            }
        } catch (ClassNotFoundException e) {
            wide = null;
        } catch (ReflectiveOperationException | LinkageError e) {
            BackportCore.LOGGER.warn("Data pack worlds: biome numbers past 255 can't be stored ({}).", e.toString());
        }
        WIDE = wide;
        READ = wide == null ? null : read;
        OWN = wide == null && WideBiomes.on();
    }

    Chunk112() {
    }

    /** Whether another mod holds the numbers past 255. */
    public static boolean others() {
        return WIDE != null;
    }

    /** The highest number of a biome a chunk can hold: 255 in its bytes says that it has none yet. */
    static int most() {
        return WIDE == null && !OWN ? 254 : 65535;
    }

    /** @param ids {@code z << 4 | x} */
    static void biomes(Chunk chunk, int[] ids) {
        if (OWN) {
            change(chunk, ids);
            return;
        }
        if (WIDE == null) {
            byte[] out = chunk.getBiomeArray();
            for (int i = 0; i < 256; i++) {
                out[i] = (byte) ids[i];
            }
            return;
        }
        set(chunk, ids);
        MADE.put(chunk, ids);
    }

    /** @return a chunk's biome numbers, {@code z << 4 | x} */
    public static int[] ids(Chunk chunk) {
        if (READ != null) {
            try {
                return ((int[]) READ.invoke(chunk)).clone();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        if (OWN) {
            return WideBiomes.get(chunk);
        }
        int[] out = new int[256];
        byte[] in = chunk.getBiomeArray();
        for (int i = 0; i < 256; i++) {
            out[i] = in[i] & 255;
        }
        return out;
    }

    /** Puts numbers in a chunk that is in a world. */
    public static void change(Chunk chunk, int[] ids) {
        if (WIDE != null) {
            set(chunk, ids);
            return;
        }
        if (OWN) {
            WideBiomes.set(chunk, ids, chunk.getWorld().isRemote ? null : PackBiomes::narrow);
            return;
        }
        byte[] out = chunk.getBiomeArray();
        for (int i = 0; i < 256; i++) {
            out[i] = (byte) ids[i];
        }
    }

    private static void set(Chunk chunk, int[] ids) {
        try {
            WIDE.invoke(chunk, (Object) ids.clone());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onLoad(ChunkEvent.Load event) {
        if (!event.getWorld().isRemote && !MADE.isEmpty()) {
            int[] ids = MADE.remove(event.getChunk());
            if (ids != null) {
                set(event.getChunk(), ids);
            }
        }
    }
}
