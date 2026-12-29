package com.exiledradio.backportcore.light.client;

import com.exiledradio.backportcore.light.LightUpdates.LightPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import java.util.Arrays;

/**
 * The client side of {@link com.exiledradio.backportcore.light.LightUpdates}: the server's light goes into the
 * sections the client holds (as 1.14's {@code ClientPacketListener.handleLightUpdatePacket}), and they redraw.
 */
public final class LightUpdatesClient {

    /** Sections from the server that changed the client's light, and ones it already had. */
    public static long applied;
    public static long skipped;

    private LightUpdatesClient() {
    }

    public static void init() {
        LightPacket.Handler.client = packet -> Minecraft.getMinecraft().addScheduledTask(() -> apply(packet));
    }

    static void apply(LightPacket packet) {
        WorldClient world = Minecraft.getMinecraft().world;
        if (world == null) {
            return;
        }
        Chunk chunk = world.getChunkProvider().getLoadedChunk(packet.x, packet.z);
        if (chunk == null || chunk.isEmpty()) {
            return;
        }
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        for (int i = 0; i < packet.sectionY.length; i++) {
            int y = packet.sectionY[i] << 4;
            int index = packet.sectionY[i];
            if (index >= 0 && index < sections.length && sections[index] == Chunk.NULL_BLOCK_STORAGE) {
                // A section of nothing but air: the chunk packet leaves it out, but its light is still the server's
                // (a sea pickle's glow above the water), which reading it as the default would drop.
                sections[index] = new ExtendedBlockStorage(y, world.provider.hasSkyLight());
            }
            for (ExtendedBlockStorage s : sections) {
                if (s == Chunk.NULL_BLOCK_STORAGE || s.getYLocation() != y) {
                    continue;
                }
                byte[] block = s.getBlockLight().getData();
                byte[] sky = packet.sky[i] != null && s.getSkyLight() != null ? s.getSkyLight().getData() : null;
                if (Arrays.equals(block, packet.block[i]) && (sky == null || Arrays.equals(sky,
                        packet.sky[i]))) {
                    // The client's own engine already lit it the same: nothing to redraw (a redraw here is the
                    // section and its 26 neighbors).
                    skipped++;
                    break;
                }
                System.arraycopy(packet.block[i], 0, block, 0, 2048);
                if (sky != null) {
                    System.arraycopy(packet.sky[i], 0, sky, 0, 2048);
                }
                applied++;
                int bx = packet.x << 4;
                int bz = packet.z << 4;
                world.markBlockRangeForRenderUpdate(bx - 1, y - 1, bz - 1, bx + 16, y + 16, bz + 16);
                break;
            }
        }
    }
}
