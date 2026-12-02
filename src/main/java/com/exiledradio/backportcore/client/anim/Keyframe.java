package com.exiledradio.backportcore.client.anim;

/**
 * Modern Minecraft's {@code Keyframe}: a time in seconds, a target and how to get there from the previous keyframe.
 * 26.x splits the target into the value arriving at the keyframe and the value leaving it; every keyframe the family
 * ports has them equal, so this constructor sets both.
 */
public final class Keyframe {

    public final float timestamp;
    public final Vec3f preTarget;
    public final Vec3f postTarget;
    public final AnimationChannel.Interpolation interpolation;

    public Keyframe(float timestamp, Vec3f target, AnimationChannel.Interpolation interpolation) {
        this.timestamp = timestamp;
        this.preTarget = target;
        this.postTarget = target;
        this.interpolation = interpolation;
    }
}
