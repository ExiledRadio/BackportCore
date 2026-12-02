package com.exiledradio.backportcore.client.anim;

import java.util.List;
import java.util.Map;

/**
 * Modern Minecraft's {@code KeyframeAnimations}: the value helpers keyframes are written with, the keyframe sampler,
 * and {@link #animate}, which applies a definition to parts looked up by name (parts the model lacks are skipped).
 * No client types: a self-test can pose {@link PlainPose}s on a dedicated server.
 */
public final class KeyframeAnimations {

    private static final float RAD = (float) (Math.PI / 180.0D);

    private KeyframeAnimations() {
    }

    /**
     * Applies {@code def} at {@code millis} into it, scaled by {@code targetScale}, to the parts named in it.
     *
     * @param cache a scratch vector, reused between calls
     */
    public static void animate(Map<String, ? extends Posable> parts, AnimationDefinition def, long millis, float targetScale,
            Vec3f cache) {
        float seconds = elapsedSeconds(def, millis);
        for (Map.Entry<String, List<AnimationChannel>> e : def.boneAnimations.entrySet()) {
            Posable part = parts.get(e.getKey());
            if (part == null) {
                continue;
            }
            for (AnimationChannel channel : e.getValue()) {
                sample(channel, seconds, targetScale, cache);
                channel.target.apply(part, cache);
            }
        }
    }

    /** The time into the animation: wrapped by its length when it loops. */
    public static float elapsedSeconds(AnimationDefinition def, long millis) {
        float seconds = millis / 1000.0F;
        if (def.looping) {
            seconds %= def.lengthInSeconds;
        }
        return seconds;
    }

    /**
     * The channel's value at {@code seconds}, into {@code out}: between the keyframes either side of the time, with
     * the later keyframe's interpolation. Before the first keyframe or after the last one it holds that keyframe
     * (26.x: the blend is 0 when both sides are the same keyframe).
     */
    public static Vec3f sample(AnimationChannel channel, float seconds, float targetScale, Vec3f out) {
        Keyframe[] frames = channel.keyframes;
        int prev = Math.max(0, firstAtOrAfter(frames, seconds) - 1);
        int next = Math.min(frames.length - 1, prev + 1);
        Keyframe a = frames[prev];
        Keyframe b = frames[next];
        float alpha = 0.0F;
        if (next != prev) {
            alpha = Math.max(0.0F, Math.min(1.0F, (seconds - a.timestamp) / (b.timestamp - a.timestamp)));
        }
        return b.interpolation.apply(out, alpha, frames, prev, next, targetScale);
    }

    /** {@code Mth.binarySearch}: the first keyframe whose timestamp is at or after the time, or the length. */
    private static int firstAtOrAfter(Keyframe[] frames, float seconds) {
        int from = 0;
        int len = frames.length;
        while (len > 0) {
            int half = len / 2;
            int middle = from + half;
            if (seconds <= frames[middle].timestamp) {
                len = half;
            } else {
                from = middle + 1;
                len -= half + 1;
            }
        }
        return from;
    }

    public static Vec3f posVec(float x, float y, float z) {
        return new Vec3f(x, -y, z);
    }

    public static Vec3f degreeVec(float x, float y, float z) {
        return new Vec3f(x * RAD, y * RAD, z * RAD);
    }

    public static Vec3f scaleVec(double x, double y, double z) {
        return new Vec3f((float) (x - 1.0D), (float) (y - 1.0D), (float) (z - 1.0D));
    }
}
