package com.exiledradio.backportcore.mcfunction;

/**
 * A facing: {@code x} is the pitch, {@code y} the yaw, as today's {@code Vec2}. 1.12.2's {@code Vec2f} is client-only.
 *
 * @since 1.9.0
 */
public final class Rot {

    public static final Rot ZERO = new Rot(0, 0);

    public final float x;
    public final float y;

    public Rot(float x, float y) {
        this.x = x;
        this.y = y;
    }

    @Override
    public String toString() {
        return x + ", " + y;
    }
}
