package com.exiledradio.backportcore.join;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.block.Block;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.MathHelper;

import javax.annotation.Nullable;

/**
 * The block and biome bytes of a chunk packet, with each state and biome the client lacks exchanged. A section with a
 * palette (nearly all of them) only has its palette rewritten; one that lists states by number is packed again, in the
 * width vanilla's client expects when it has no Forge.
 *
 * @since 1.9.0
 */
final class ChunkSections {

    /** The bits of vanilla's 1.12.2 state numbers: what a client without Forge reads, whatever the packet says. */
    private static final int VANILLA_BITS = 13;

    private ChunkSections() {
    }

    /** @return the bytes to send, or null when they are not vanilla's layout (a mod that changes it needs the client) */
    @Nullable
    static PacketBuffer rewrite(ClientView view, byte[] in, int sections, boolean full, PacketBuffer out) {
        for (int light = 4096; light >= 2048; light -= 2048) {
            out.clear();
            if (walk(view, new PacketBuffer(Unpooled.wrappedBuffer(in)), Integer.bitCount(sections), full, light, out)) {
                return out;
            }
        }
        return null;
    }

    private static boolean walk(ClientView view, PacketBuffer in, int count, boolean full, int light, PacketBuffer out) {
        try {
            for (int s = 0; s < count; s++) {
                int bits = in.readUnsignedByte();
                if (bits < 1 || bits > 32) {
                    return false;
                }
                if (bits <= 8) {
                    out.writeByte(bits);
                    int n = in.readVarInt();
                    if (n < 0 || n > 256) {
                        return false;
                    }
                    out.writeVarInt(n);
                    for (int i = 0; i < n; i++) {
                        out.writeVarInt(view.state(in.readVarInt()));
                    }
                    int longs = in.readVarInt();
                    if (longs != (bits * 4096 + 63) / 64) {
                        return false;
                    }
                    out.writeVarInt(longs);
                    out.writeBytes(in, longs * 8);
                } else {
                    if (in.readVarInt() != 0) {
                        return false;
                    }
                    int longs = in.readVarInt();
                    if (longs != (bits * 4096 + 63) / 64) {
                        return false;
                    }
                    numbers(view, in, bits, longs, out);
                }
                out.writeBytes(in, light);
            }
            if (full) {
                if (in.readableBytes() != 256) {
                    return false;
                }
                for (int i = 0; i < 256; i++) {
                    out.writeByte(view.biome(in.readByte()));
                }
            }
            return in.readableBytes() == 0;
        } catch (RuntimeException e) {
            // Read as the other light's layout (the Nether has no sky light), a byte can look like too long a number.
            return false;
        }
    }

    private static void numbers(ClientView view, ByteBuf in, int bits, int longs, PacketBuffer out) {
        long[] from = new long[longs];
        for (int i = 0; i < longs; i++) {
            from[i] = in.readLong();
        }
        int wide = view.kind == ClientView.Kind.VANILLA ? VANILLA_BITS : MathHelper.log2DeBruijn(Block.BLOCK_STATE_IDS.size());
        long[] to = new long[(wide * 4096 + 63) / 64];
        long mask = (1L << bits) - 1L;
        for (int i = 0; i < 4096; i++) {
            int at = i * bits;
            int word = at >> 6;
            int shift = at & 63;
            long value = from[word] >>> shift;
            if (shift + bits > 64) {
                value |= from[word + 1] << 64 - shift;
            }
            long put = view.state((int) (value & mask));
            int bit = i * wide;
            int w = bit >> 6;
            int sh = bit & 63;
            to[w] |= put << sh;
            if (sh + wide > 64) {
                to[w + 1] |= put >>> 64 - sh;
            }
        }
        out.writeByte(wide);
        out.writeVarInt(0);
        out.writeVarInt(to.length);
        for (long l : to) {
            out.writeLong(l);
        }
    }
}
