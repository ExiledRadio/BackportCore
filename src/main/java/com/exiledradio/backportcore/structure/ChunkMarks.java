package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.RegionFileCache;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.io.DataInputStream;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Which structure overrides a chunk was generated under, saved in the chunk ({@value #TAG} in its {@code Level}):
 * today's game keeps a chunk's structure starts in the chunk, so a data pack added to an old world changes only the
 * chunks made after it. 1.12.2 keeps starts per generator instead, so Core marks each chunk with the vanilla
 * structure ids a pack replaced or removed when it was made ({@link StructureOverrides}).
 *
 * <ul>
 *   <li>A new chunk carries the ids overridden now.</li>
 *   <li>A saved chunk without the mark (made before Core 1.9.0, or with no override) carries none.</li>
 * </ul>
 * A start of an overridden id begins only in a chunk generated under the override (or not generated yet); the old
 * generator's start of that id begins only in a chunk generated without it. So an old world keeps its old pieces,
 * and its new land gets the pack's.
 */
public final class ChunkMarks {

    public static final String TAG = "BackportCoreStructureOverrides";

    private static final String[] NONE = new String[0];
    /** Every loaded chunk of every server world: its mark (sorted ids). */
    private static final Map<Chunk, String[]> LOADED = Collections.synchronizedMap(new WeakHashMap<Chunk, String[]>());
    /** Marks read from the disk for chunks not loaded, per world. */
    private static final Map<World, Map<Long, String[]>> READ = new WeakHashMap<World, Map<Long, String[]>>();

    private static boolean registered;

    private ChunkMarks() {
    }

    /** Starts keeping marks. Load complete, once (by {@link DataStructures#load}). */
    static synchronized void register() {
        if (!registered) {
            registered = true;
            MinecraftForge.EVENT_BUS.register(new ChunkMarks());
        }
    }

    // ---- events

    /** A chunk read from the disk: its saved mark, or none. Comes before {@link ChunkEvent.Load}. */
    @SubscribeEvent
    public void dataLoad(ChunkDataEvent.Load event) {
        if (event.getWorld() == null || event.getWorld().isRemote) {
            return;
        }
        LOADED.put(event.getChunk(), read(event.getData()));
    }

    /** A chunk with no mark yet was just generated: it carries what is overridden now. */
    @SubscribeEvent
    public void load(ChunkEvent.Load event) {
        World world = event.getWorld();
        if (world == null || world.isRemote) {
            return;
        }
        synchronized (LOADED) {
            if (!LOADED.containsKey(event.getChunk())) {
                LOADED.put(event.getChunk(), StructureOverrides.current());
            }
        }
    }

    @SubscribeEvent
    public void save(ChunkDataEvent.Save event) {
        if (event.getWorld() == null || event.getWorld().isRemote) {
            return;
        }
        String[] mark = LOADED.get(event.getChunk());
        if (mark == null || mark.length == 0) {
            return;
        }
        NBTTagList list = new NBTTagList();
        for (String id : mark) {
            list.appendTag(new NBTTagString(id));
        }
        event.getData().getCompoundTag("Level").setTag(TAG, list);
    }

    // ---- asking

    /**
     * @return true if the chunk was generated while the id was overridden, or is not generated yet (then it will
     * be, under what is overridden now: ask only for an id overridden now)
     */
    public static boolean generatedUnder(World world, int chunkX, int chunkZ, String id) {
        String[] mark = markAt(world, chunkX, chunkZ);
        return mark == null || Arrays.binarySearch(mark, id) >= 0;
    }

    /** @return the chunk's mark, or null for a chunk not generated yet */
    @Nullable
    public static String[] markAt(World world, int chunkX, int chunkZ) {
        if (!(world instanceof WorldServer)) {
            return null;
        }
        ChunkProviderServer provider = ((WorldServer) world).getChunkProvider();
        Chunk loaded = provider.getLoadedChunk(chunkX, chunkZ);
        if (loaded != null) {
            String[] mark = LOADED.get(loaded);
            // Loaded but not seen by the events (being generated right now): it is new.
            return mark != null ? mark : null;
        }
        long key = ChunkPos.asLong(chunkX, chunkZ);
        synchronized (READ) {
            Map<Long, String[]> known = READ.get(world);
            String[] mark = known == null ? null : known.get(key);
            if (mark != null) {
                return mark;
            }
        }
        if (!provider.isChunkGeneratedAt(chunkX, chunkZ)) {
            return null;
        }
        String[] mark = readFromDisk((WorldServer) world, chunkX, chunkZ);
        if (mark == null) {
            // Generated, waiting to be written: it was made while Core ran, under what is overridden now.
            return null;
        }
        synchronized (READ) {
            Map<Long, String[]> known = READ.get(world);
            if (known == null) {
                known = new LinkedHashMap<Long, String[]>(256, 0.75F, true) {
                    private static final long serialVersionUID = 1L;

                    @Override
                    protected boolean removeEldestEntry(Map.Entry<Long, String[]> eldest) {
                        return size() > 8192;
                    }
                };
                READ.put(world, known);
            }
            known.put(key, mark);
        }
        return mark;
    }

    /** For tests: forgets the marks read from the disk. */
    public static void forgetRead() {
        synchronized (READ) {
            READ.clear();
        }
    }

    /** @return a chunk's mark as the events keep it, or null for one they have not seen */
    @Nullable
    public static String[] markOf(Chunk chunk) {
        String[] mark = LOADED.get(chunk);
        return mark == null ? null : mark.clone();
    }

    /** For tests: sets a loaded chunk's mark. */
    public static void set(Chunk chunk, String... ids) {
        String[] mark = ids.clone();
        Arrays.sort(mark);
        LOADED.put(chunk, mark);
    }

    @Nullable
    private static String[] readFromDisk(WorldServer world, int chunkX, int chunkZ) {
        File folder = world.getChunkSaveLocation();
        if (folder == null) {
            return null;
        }
        try (DataInputStream in = RegionFileCache.getChunkInputStream(folder, chunkX, chunkZ)) {
            if (in == null) {
                return null;
            }
            return read(CompressedStreamTools.read(in));
        } catch (Exception e) {
            BackportCore.LOGGER.debug("Could not read the structure mark of chunk {}, {}.", chunkX, chunkZ, e);
            return NONE;
        }
    }

    private static String[] read(NBTTagCompound root) {
        NBTTagCompound level = root.getCompoundTag("Level");
        if (!level.hasKey(TAG, Constants.NBT.TAG_LIST)) {
            return NONE;
        }
        NBTTagList list = level.getTagList(TAG, Constants.NBT.TAG_STRING);
        String[] mark = new String[list.tagCount()];
        for (int i = 0; i < mark.length; i++) {
            mark[i] = list.getStringTagAt(i);
        }
        Arrays.sort(mark);
        return mark;
    }
}
