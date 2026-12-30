package com.exiledradio.backportcore.worldgen;

import com.exiledradio.backportcore.mcfunction.BiomeNetwork;
import com.exiledradio.backportcore.worldgen.pack.host.Chunk112;
import com.exiledradio.backportcore.worldgen.pack.host.PackBiomes;
import com.exiledradio.backportcore.worldgen.pack.host.WorldBiome;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntUnaryOperator;

import javax.annotation.Nullable;

/**
 * Biome numbers past 255 without another mod (patch P260). A chunk's bytes keep a similar biome that has a number they can
 * hold, and Core keeps the real one beside them. {@code Chunk.getBiome} answers with the real one for as long as the byte is
 * the one it was put with: a mod that writes the bytes changes the biome as ever. With Roughly Enough IDs or Just Enough
 * IDs nothing here is used.
 */
public final class WideBiomes {
    /** The first number of a biome only {@code Chunk} knows with Core's help: the lower ones stay free for mods. */
    public static final int FIRST = 256;
    private static final String TAG = "backportcore_biomes";

    /** What the patch makes of {@code Chunk}. */
    public interface Holder {
        /** @return by {@code z << 4 | x}: 0, or the byte there must be in the highest 8 bits and the biome's number; or null */
        @Nullable
        int[] backportcore$wide();

        void backportcore$wide(@Nullable int[] wide);
    }

    private WideBiomes() {
    }

    /** @return whether chunks can hold them */
    public static boolean on() {
        return Holder.class.isAssignableFrom(Chunk.class);
    }

    /** P260: what {@code Chunk.getBiome} found in the bytes, or the real one. */
    public static Biome at(Biome found, Chunk chunk, BlockPos pos) {
        int[] wide = ((Holder) (Object) chunk).backportcore$wide();
        if (wide != null) {
            int i = (pos.getZ() & 15) << 4 | pos.getX() & 15;
            int number = number(wide[i], chunk.getBiomeArray()[i]);
            Biome b = number == 0 ? null : Biome.getBiome(number);
            if (b != null) {
                return b;
            }
        }
        if (found instanceof WorldBiome) {
            asked((WorldBiome) found, chunk, pos);
        }
        return found;
    }

    /** A column without a biome got its own from the world's provider just now, of which the game put the last 8 bits in the byte. */
    private static synchronized void asked(WorldBiome found, Chunk chunk, BlockPos pos) {
        int number = Biome.getIdForBiome(found);
        if (number < FIRST) {
            return;
        }
        int i = (pos.getZ() & 15) << 4 | pos.getX() & 15;
        byte[] bytes = chunk.getBiomeArray();
        if (!chunk.getWorld().isRemote) {
            bytes[i] = (byte) PackBiomes.narrow(number);
        }
        int[] wide = ((Holder) (Object) chunk).backportcore$wide();
        wide = wide == null ? new int[256] : wide.clone();
        wide[i] = (bytes[i] & 255) << 24 | number;
        ((Holder) (Object) chunk).backportcore$wide(wide);
    }

    private static int number(int wide, byte there) {
        return wide != 0 && wide >>> 24 == (there & 255) ? wide & 0xFFFFFF : 0;
    }

    /** @return a chunk's biome numbers, {@code z << 4 | x} */
    public static int[] get(Chunk chunk) {
        int[] wide = ((Holder) (Object) chunk).backportcore$wide();
        byte[] bytes = chunk.getBiomeArray();
        int[] out = new int[256];
        for (int i = 0; i < 256; i++) {
            int n = wide == null ? 0 : number(wide[i], bytes[i]);
            out[i] = n == 0 ? bytes[i] & 255 : n;
        }
        return out;
    }

    /**
     * @param ids {@code z << 4 | x}
     * @param like what the bytes say for a number past 255, or null to leave them
     */
    public static void set(Chunk chunk, int[] ids, @Nullable IntUnaryOperator like) {
        byte[] bytes = chunk.getBiomeArray();
        int[] wide = null;
        for (int i = 0; i < 256; i++) {
            if (ids[i] < FIRST) {
                bytes[i] = (byte) ids[i];
                continue;
            }
            if (like != null) {
                bytes[i] = (byte) like.applyAsInt(ids[i]);
            }
            wide = wide == null ? new int[256] : wide;
            wide[i] = (bytes[i] & 255) << 24 | ids[i];
        }
        ((Holder) (Object) chunk).backportcore$wide(wide);
    }

    /** @return what a chunk keeps beside its bytes, or null */
    @Nullable
    public static int[] kept(Chunk chunk) {
        return ((Holder) (Object) chunk).backportcore$wide();
    }

    /** Puts {@link #kept(Chunk)} in a chunk with the same bytes. */
    public static void put(Chunk chunk, int[] kept) {
        ((Holder) (Object) chunk).backportcore$wide(kept);
    }

    /** What was kept beside a saved chunk's bytes as plain numbers, or null where nothing of it counts any more. */
    @Nullable
    static int[] kept(int[] wide, byte[] bytes) {
        if (wide.length != 256 || bytes.length != 256) {
            return null;
        }
        int[] out = new int[256];
        boolean any = false;
        for (int i = 0; i < 256; i++) {
            int n = number(wide[i], bytes[i]);
            any |= n != 0;
            out[i] = n != 0 ? n : bytes[i] & 255;
        }
        return any ? out : null;
    }

    /** Forge's events. */
    public static final class Events {
        private static final Map<Chunk, int[]> UNUSED = Collections.synchronizedMap(new WeakHashMap<Chunk, int[]>());

        @SubscribeEvent
        public void onLoad(ChunkDataEvent.Load event) {
            int[] wide = event.getData().getIntArray(TAG);
            NBTTagCompound level = event.getData().getCompoundTag("Level");
            if (!on()) {
                // Roughly Enough IDs came to the world since: they go where it keeps them, and it saves them from now on.
                if (!Chunk112.others()) {
                    // Neither works in this game (Just Enough IDs on Cleanroom): nothing sees them, and nothing is lost.
                    if (wide.length == 256) {
                        UNUSED.put(event.getChunk(), wide);
                    }
                    return;
                }
                int[] ids = kept(wide, level.getByteArray("Biomes"));
                if (ids != null) {
                    Chunk112.change(event.getChunk(), ids);
                }
            } else if (wide.length == 256) {
                ((Holder) (Object) event.getChunk()).backportcore$wide(wide);
            } else if (level.hasKey("Biomes", 11) && level.getIntArray("Biomes").length == 256) {
                // And here it left the world. It has -1 for a column without one.
                int[] ids = level.getIntArray("Biomes").clone();
                for (int i = 0; i < 256; i++) {
                    ids[i] = ids[i] < 0 || ids[i] > 65535 ? 255 : ids[i];
                }
                set(event.getChunk(), ids, PackBiomes::narrow);
            }
        }

        @SubscribeEvent
        public void onSave(ChunkDataEvent.Save event) {
            int[] wide = on() ? ((Holder) (Object) event.getChunk()).backportcore$wide() : UNUSED.get(event.getChunk());
            if (wide != null) {
                event.getData().setIntArray(TAG, wide);
            }
        }

        /** The chunk's packet has only its bytes. */
        @SubscribeEvent
        public void onWatch(ChunkWatchEvent.Watch event) {
            Chunk chunk = event.getChunkInstance();
            if (chunk != null && on() && ((Holder) (Object) chunk).backportcore$wide() != null) {
                BiomeNetwork.send(event.getPlayer(), chunk);
            }
        }
    }
}
