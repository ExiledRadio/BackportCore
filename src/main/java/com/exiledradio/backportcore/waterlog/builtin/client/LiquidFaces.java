package com.exiledradio.backportcore.waterlog.builtin.client;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.nio.IntBuffer;

/**
 * The faces of another mod's fluid kept in a block. Forge draws them exactly on the block's edges, where they flicker
 * against the block's own sides; vanilla draws its water and lava a thousandth of a block further in. This moves the
 * fluid's there too, in the buffer, so whatever model the mod's fluid has is drawn as before.
 */
final class LiquidFaces {

    private static final float IN = 0.001F;

    private static Field raw;
    private static Field offsetX;
    private static Field offsetY;
    private static Field offsetZ;
    private static boolean failed;

    private LiquidFaces() {
    }

    /**
     * @param first the first vertex the fluid drew; all after it are the fluid's
     * @param x     the block's position, as y and z
     */
    static void moveIn(BufferBuilder buffer, int first, int x, int y, int z) {
        int end = buffer.getVertexCount();
        if (failed || first >= end) {
            return;
        }
        try {
            if (raw == null) {
                offsetX = ObfuscationReflectionHelper.findField(BufferBuilder.class, "field_179004_l");
                offsetY = ObfuscationReflectionHelper.findField(BufferBuilder.class, "field_179005_m");
                offsetZ = ObfuscationReflectionHelper.findField(BufferBuilder.class, "field_179002_n");
                raw = ObfuscationReflectionHelper.findField(BufferBuilder.class, "field_178999_b");
            }
            IntBuffer data = (IntBuffer) raw.get(buffer);
            float left = (float) (x + offsetX.getDouble(buffer));
            float bottom = (float) (y + offsetY.getDouble(buffer));
            float back = (float) (z + offsetZ.getDouble(buffer));
            int size = buffer.getVertexFormat().getIntegerSize();
            for (int at = first * size; at < end * size; at += size) {
                moveIn(data, at, left);
                moveIn(data, at + 1, bottom);
                moveIn(data, at + 2, back);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // The faces stay on the block's edges.
            failed = true;
        }
    }

    private static void moveIn(IntBuffer data, int at, float edge) {
        float value = Float.intBitsToFloat(data.get(at));
        float inside = Math.max(edge + IN, Math.min(edge + 1.0F - IN, value));
        if (inside != value) {
            data.put(at, Float.floatToRawIntBits(inside));
        }
    }
}
