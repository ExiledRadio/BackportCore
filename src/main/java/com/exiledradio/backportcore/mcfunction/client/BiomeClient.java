package com.exiledradio.backportcore.mcfunction.client;

import com.exiledradio.backportcore.mcfunction.BiomeNetwork;
import com.exiledradio.backportcore.worldgen.WideBiomes;
import com.exiledradio.backportcore.worldgen.pack.host.Chunk112;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * The client's side of {@link BiomeNetwork}: the chunk's new biomes, and its blocks and its neighbors' (whose grass and
 * water blend into it) drawn again.
 *
 * @since 1.9.0
 */
public final class BiomeClient {

    /**
     * By chunk: the numbers past 255 it was told last. A server that sends a whole chunk again (Nether Update's light, a
     * mod's) has the client start it over, from its bytes.
     */
    private static final Map<Long, int[]> TOLD = new HashMap<Long, int[]>();

    private BiomeClient() {
    }

    /** Core's pre-init, on a client. */
    public static void init() {
        if (WideBiomes.on()) {
            MinecraftForge.EVENT_BUS.register(new Events());
        }
    }

    /** All on the client's thread. */
    public static final class Events {
        @SubscribeEvent
        public void onLoad(ChunkEvent.Load event) {
            if (event.getWorld().isRemote && !TOLD.isEmpty() && event.getWorld() == Minecraft.getMinecraft().world) {
                int[] told = TOLD.get(key(event.getChunk().x, event.getChunk().z));
                if (told != null) {
                    WideBiomes.put(event.getChunk(), told);
                }
            }
        }

        @SubscribeEvent
        public void onUnload(ChunkEvent.Unload event) {
            if (event.getWorld().isRemote && !TOLD.isEmpty()) {
                TOLD.remove(key(event.getChunk().x, event.getChunk().z));
            }
        }

        @SubscribeEvent
        public void onClose(WorldEvent.Unload event) {
            if (event.getWorld().isRemote) {
                TOLD.clear();
            }
        }
    }

    private static long key(int x, int z) {
        return ChunkPos.asLong(x, z);
    }

    public static void receive(BiomeNetwork.Biomes message) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(() -> {
            World world = mc.world;
            if (world == null) {
                return;
            }
            Chunk chunk = world.getChunkProvider().getLoadedChunk(message.x, message.z);
            if (chunk == null) {
                return;
            }
            if (message.biomes.length == 256) {
                Chunk112.change(chunk, message.biomes);
                int[] wide = WideBiomes.on() ? WideBiomes.kept(chunk) : null;
                if (wide != null) {
                    TOLD.put(key(message.x, message.z), wide);
                } else {
                    TOLD.remove(key(message.x, message.z));
                }
            }
            int x = message.x << 4;
            int z = message.z << 4;
            world.markBlockRangeForRenderUpdate(x - 15, -64, z - 15, x + 30, 319, z + 30);
        });
    }
}
