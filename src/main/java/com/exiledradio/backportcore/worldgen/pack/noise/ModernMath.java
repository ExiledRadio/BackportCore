package com.exiledradio.backportcore.worldgen.pack.noise;

/** The small arithmetic today's generation shares, in the order it does it: every rounding shows in the terrain. */
public final class ModernMath {

    /** How many steps of the sine table make a full turn. */
    private static final int SIN_STEPS = 65536;
    private static final int SIN_MASK = SIN_STEPS - 1;
    private static final int QUARTER_TURN = SIN_STEPS / 4;
    /** The steps for an angle of 1 radian, 65536 / 2 pi with the game's own rounding. */
    private static final double STEPS_PER_RADIAN = 10430.378350470453D;
    private static final float[] SIN = new float[SIN_STEPS];

    static {
        for (int i = 0; i < SIN.length; i++) {
            SIN[i] = (float) Math.sin((double) i / STEPS_PER_RADIAN);
        }
        SIN[0] = 0.0F;
        SIN[QUARTER_TURN] = 1.0F;
        SIN[2 * QUARTER_TURN] = 0.0F;
        SIN[3 * QUARTER_TURN] = -1.0F;
    }

    private ModernMath() {
    }

    public static float sin(double i) {
        return i >= 0.0D ? SIN[(int) ((long) (i * STEPS_PER_RADIAN + 0.5D) & (long) SIN_MASK)]
                : -SIN[(int) ((long) (-i * STEPS_PER_RADIAN + 0.5D) & (long) SIN_MASK)];
    }

    public static float cos(double i) {
        return SIN[(int) ((long) ((i >= 0.0D ? i : -i) * STEPS_PER_RADIAN + (double) QUARTER_TURN + 0.5D) & (long) SIN_MASK)];
    }

    public static int floor(double v) {
        int i = (int) v;
        return v < (double) i ? i - 1 : i;
    }

    public static int floor(float v) {
        return (int) Math.floor((double) v);
    }

    public static float sqrt(float v) {
        return (float) Math.sqrt((double) v);
    }

    public static float lerp(float a, float p0, float p1) {
        return p0 + a * (p1 - p0);
    }

    public static double lerp(double a, double p0, double p1) {
        return p0 + a * (p1 - p0);
    }

    public static float lerp2(float a, float b, float x00, float x10, float x01, float x11) {
        return lerp(b, lerp(a, x00, x10), lerp(a, x01, x11));
    }

    public static float lerp3(float a, float b, float c, float x000, float x100, float x010, float x110,
                              float x001, float x101, float x011, float x111) {
        return lerp(c, lerp2(a, b, x000, x100, x010, x110), lerp2(a, b, x001, x101, x011, x111));
    }

    /** Perlin's fade curve, 6x^5 - 15x^4 + 10x^3: level at 0 and at 1. */
    public static float smooth(float x) {
        return x * x * x * (x * (x * 6.0F - 15.0F) + 10.0F);
    }

    public static float clamp(float v, float min, float max) {
        return Math.min(max, Math.max(v, min));
    }

    public static double clamp(double v, double min, double max) {
        return Math.min(max, Math.max(v, min));
    }

    public static int clamp(int v, int min, int max) {
        return Math.min(max, Math.max(v, min));
    }

    public static double map(double v, double from, double to, double toFrom, double toTo) {
        return lerp((v - from) / (to - from), toFrom, toTo);
    }

    public static float map(float v, float from, float to, float toFrom, float toTo) {
        return lerp((v - from) / (to - from), toFrom, toTo);
    }

    public static double clampedLerp(double a, double min, double max) {
        return a < 0.0D ? min : a > 1.0D ? max : lerp(a, min, max);
    }

    public static float clampedLerp(float a, float min, float max) {
        return a < 0.0F ? min : a > 1.0F ? max : lerp(a, min, max);
    }

    public static double clampedMap(double v, double from, double to, double toFrom, double toTo) {
        return clampedLerp((v - from) / (to - from), toFrom, toTo);
    }

    public static float clampedMap(float v, float from, float to, float toFrom, float toTo) {
        return clampedLerp((v - from) / (to - from), toFrom, toTo);
    }

    /** The largest multiple of {@code step} that is not above {@code v}. */
    public static int quantize(double v, int step) {
        return floor(v / (double) step) * step;
    }
}
