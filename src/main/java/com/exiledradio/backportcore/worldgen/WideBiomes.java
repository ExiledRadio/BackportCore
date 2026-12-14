package com.exiledradio.backportcore.worldgen;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;

/**
 * Biome numbers past 255 without another mod (a proof; patch P260). A chunk's bytes keep a similar biome that has a number they can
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
        if (wide == null) {
            return found;
        }
        int i = (pos.getZ() & 15) << 4 | pos.getX() & 15;
        int number = number(wide[i], chunk.getBiomeArray()[i]);
        Biome b = number == 0 ? null : Biome.getBiome(number);
        return b == null ? found : b;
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
    public static void set(Chunk chunk, int[] ids, @Nullable java.util.function.IntUnaryOperator like) {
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

    /** Forge's events; registered by Core where {@link #on}. */
    public static final class Events {
        @SubscribeEvent
        public void onLoad(ChunkDataEvent.Load event) {
            int[] wide = event.getData().getIntArray(TAG);
            if (wide.length == 256) {
                ((Holder) (Object) event.getChunk()).backportcore$wide(wide);
            }
        }

        @SubscribeEvent
        public void onSave(ChunkDataEvent.Save event) {
            int[] wide = ((Holder) (Object) event.getChunk()).backportcore$wide();
            if (wide != null) {
                event.getData().setIntArray(TAG, wide);
            }
        }

        /** The chunk's packet has only its bytes. */
        @SubscribeEvent
        public void onWatch(ChunkWatchEvent.Watch event) {
            Chunk chunk = event.getChunkInstance();
            if (chunk != null && ((Holder) (Object) chunk).backportcore$wide() != null) {
                com.exiledradio.backportcore.mcfunction.BiomeNetwork.send(event.getPlayer(), chunk);
            }
        }
    }
}
