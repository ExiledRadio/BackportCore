package com.exiledradio.backportcore.mcfunction.client;

import com.exiledradio.backportcore.mcfunction.BiomeNetwork;

import net.minecraft.client.Minecraft;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/**
 * The client's side of {@link BiomeNetwork}: the chunk's new biomes, and its blocks and its neighbors' (whose grass and
 * water blend into it) drawn again.
 *
 * @since 1.9.0
 */
public final class BiomeClient {

    private BiomeClient() {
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
                com.exiledradio.backportcore.worldgen.pack.host.Chunk112.change(chunk, message.biomes);
            }
            int x = message.x << 4;
            int z = message.z << 4;
            world.markBlockRangeForRenderUpdate(x - 15, -64, z - 15, x + 30, 319, z + 30);
        });
    }
}
