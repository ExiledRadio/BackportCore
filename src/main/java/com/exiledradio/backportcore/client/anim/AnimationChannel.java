package com.exiledradio.backportcore.client.anim;

/** Modern Minecraft's {@code AnimationChannel}: what one part's keyframes drive (position, rotation or scale). */
public final class AnimationChannel {

    public final Target target;
    public final Keyframe[] keyframes;

    public AnimationChannel(Target target, Keyframe... keyframes) {
        this.target = target;
        this.keyframes = keyframes;
    }

    /** Fills {@code out} with the value between keyframes {@code prev} and {@code next}, times the target scale. */
    public interface Interpolation {
        Vec3f apply(Vec3f out, float alpha, Keyframe[] keyframes, int prev, int next, float targetScale);
    }

    public interface Target {
        void apply(Posable part, Vec3f value);
    }

    public static final class Interpolations {
        public static final Interpolation LINEAR = (out, alpha, k, prev, next, s) -> {
            Vec3f a = k[prev].postTarget;
            Vec3f b = k[next].preTarget;
            out.set((a.x + (b.x - a.x) * alpha) * s, (a.y + (b.y - a.y) * alpha) * s, (a.z + (b.z - a.z) * alpha) * s);
            return out;
        };
        public static final Interpolation CATMULLROM = (out, alpha, k, prev, next, s) -> {
            Vec3f p0 = k[Math.max(0, prev - 1)].postTarget;
            Vec3f p1 = k[prev].postTarget;
            Vec3f p2 = k[next].postTarget;
            Vec3f p3 = k[Math.min(k.length - 1, next + 1)].postTarget;
            out.set(catmullrom(alpha, p0.x, p1.x, p2.x, p3.x) * s, catmullrom(alpha, p0.y, p1.y, p2.y, p3.y) * s,
                    catmullrom(alpha, p0.z, p1.z, p2.z, p3.z) * s);
            return out;
        };

        private Interpolations() {
        }

        /** {@code Mth.catmullrom}. */
        static float catmullrom(float a, float p0, float p1, float p2, float p3) {
            return 0.5F * (2.0F * p1 + (p2 - p0) * a + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * a * a
                    + (3.0F * p1 - p0 - 3.0F * p2 + p3) * a * a * a);
        }
    }

    public static final class Targets {
        public static final Target POSITION = Posable::offsetPos;
        public static final Target ROTATION = Posable::offsetRotation;
        public static final Target SCALE = Posable::offsetScale;

        private Targets() {
        }
    }
}
