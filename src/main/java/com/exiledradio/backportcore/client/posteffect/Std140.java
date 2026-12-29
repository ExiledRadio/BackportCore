package com.exiledradio.backportcore.client.posteffect;

import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** A uniform block's bytes in GLSL's {@code std140} layout. */
final class Std140 {

    private final ByteBuffer out;
    private int at;

    private Std140(int size) {
        this.out = size < 0 ? null : BufferUtils.createByteBuffer(size);
    }

    private void align(int n) {
        this.at = (this.at + n - 1) / n * n;
    }

    private void put(boolean integer, double v) {
        if (this.out != null && this.at + 4 <= this.out.capacity()) {
            if (integer) {
                this.out.putInt(this.at, (int) v);
            } else {
                this.out.putFloat(this.at, (float) v);
            }
        }
        this.at += 4;
    }

    private void one(String type, double[] v, int from) {
        boolean integer = ShaderValue.integer(type);
        int n = ShaderValue.count(type);
        if (type.startsWith("mat")) {
            int side = n == 16 ? 4 : n == 9 ? 3 : 2;
            for (int c = 0; c < side; c++) {
                align(16);
                for (int r = 0; r < side; r++) {
                    put(false, number(v, from + c * side + r));
                }
            }
            align(16);
            return;
        }
        align(n == 1 ? 4 : n == 2 ? 8 : 16);
        for (int i = 0; i < n; i++) {
            put(integer, number(v, from + i));
        }
    }

    private static double number(double[] v, int i) {
        return v != null && i < v.length ? v[i] : 0.0;
    }

    private void member(GlslSource.Uniform u, double[] v) {
        if (u.array == 0) {
            one(u.type, v, 0);
            return;
        }
        for (int i = 0; i < u.array; i++) {
            align(16);
            one(u.type, v, i * ShaderValue.count(u.type));
            align(16);
        }
    }

    private void members(List<GlslSource.Uniform> block, Map<String, double[]> values) {
        for (GlslSource.Uniform u : block) {
            member(u, values.get(u.name));
        }
        align(16);
    }

    private void ordered(List<ShaderValue> values) {
        for (ShaderValue v : values) {
            one(v.type, v.v, 0);
        }
        align(16);
    }

    static int size(List<GlslSource.Uniform> block) {
        Std140 s = new Std140(-1);
        s.members(block, Collections.<String, double[]>emptyMap());
        return Math.max(16, s.at);
    }

    /** The block's members, each with the value of its name. */
    static ByteBuffer named(List<GlslSource.Uniform> block, Map<String, double[]> values) {
        Std140 s = new Std140(size(block));
        s.members(block, values);
        return s.out;
    }

    /** The values one after another, as 26.4 writes a pack's: the shader's names do not matter. */
    static ByteBuffer inOrder(List<GlslSource.Uniform> block, List<ShaderValue> values) {
        Std140 count = new Std140(-1);
        count.ordered(values);
        Std140 s = new Std140(Math.max(count.at, size(block)));
        s.ordered(values);
        return s.out;
    }
}
