package com.exiledradio.backportcore.presentation.versions.look121;

/**
 * The numbers and decisions of 1.21.x's look and feel, as plain functions, so the headless self-test checks the
 * same code the client runs. Each method names the 1.21.11 code it follows.
 */
public final class Rules {

    private Rules() {
    }

    // ---- 1.21.2: Reduce FPS when (FramerateLimitTracker) ----

    /** After a minute without input, the AFK limit applies. */
    public static final long AFK_THRESHOLD_MS = 60000L;
    /** After ten minutes without input, the long AFK limit applies. */
    public static final long LONG_AFK_THRESHOLD_MS = 600000L;

    /**
     * {@code FramerateLimitTracker.getFramerateLimit}, without its out-of-level menu limit (1.12.2 holds menus
     * without a world at 30 itself).
     *
     * @param afk       true when "Reduce FPS when" is AFK, false when it is Minimized
     * @param idleMs    milliseconds since the last key, click or mouse movement
     * @param iconified true while the window is minimized
     * @param limit     Max Framerate (260 or more is unlimited)
     * @return the frame rate to hold the game to, or 0 for no throttle of ours
     */
    public static int framerateLimit(boolean afk, long idleMs, boolean iconified, int limit) {
        if (iconified) {
            return 10;
        }
        if (afk) {
            if (idleMs > LONG_AFK_THRESHOLD_MS) {
                return 10;
            }
            if (idleMs > AFK_THRESHOLD_MS) {
                return Math.min(limit, 30);
            }
        }
        return 0;
    }

    // ---- 1.21.2: air bubbles (Gui.renderAirBubbles) ----

    /** {@code Gui.getCurrentAirSupplyBubble}: ceil((air + offset) * 10 / max). */
    public static int airBubble(int air, int max, int offset) {
        return (int) Math.ceil((air + offset) * 10 / (float) max);
    }

    /** {@code Gui.getEmptyBubbleDelayDuration}. */
    public static int emptyBubbleDelay(int air, boolean underWater) {
        return air != 0 && underWater ? 1 : 0;
    }

    /** {@code Gui.playAirBubblePoppedSound}'s volume, with {@code empty} bubbles already empty. */
    public static float bubblePopVolume(int empty) {
        return 0.5F + 0.1F * Math.max(0, empty - 3 + 1);
    }

    /** {@code Gui.playAirBubblePoppedSound}'s pitch. */
    public static float bubblePopPitch(int empty) {
        return 1.0F + 0.1F * Math.max(0, empty - 5 + 1);
    }

    /** What one of the ten bubble slots shows. */
    public enum Bubble { NONE, FULL, BURSTING, EMPTY }

    /**
     * {@code Gui.renderAirBubbles}' choice for slot {@code i} (1 to 10, right to left).
     *
     * @return what the slot shows
     */
    public static Bubble bubble(int i, int air, int max, boolean underWater) {
        int full = airBubble(air, max, -2);
        int current = airBubble(air, max, 0);
        int empty = 10 - airBubble(air, max, emptyBubbleDelay(air, underWater));
        if (i <= full) {
            return Bubble.FULL;
        }
        if (full != current && i == current && underWater) {
            return Bubble.BURSTING;
        }
        if (i > 10 - empty) {
            return Bubble.EMPTY;
        }
        return Bubble.NONE;
    }

    // ---- 1.21.6: rain fog (AtmosphericFogEnvironment) ----

    /** @return the rain fog's target strength: rain level, scaled by sky light above 8 and halved without rain */
    public static float rainFogTarget(float rainLevel, int skyLight, boolean precipitation) {
        float light = Math.max(0.0F, Math.min(1.0F, (skyLight - 8.0F) / 7.0F));
        return rainLevel * light * (precipitation ? 1.0F : 0.5F);
    }

    /**
     * 1.21.6's rain fog is its own fog, not the render distance's: the environmental fog ({@code fog_start_distance} 0,
     * {@code fog_end_distance} 1024 in the overworld) starts 160 blocks nearer and ends 256 nearer (never nearer than
     * 96) by {@code m}, and the shader takes the larger of it and the render-distance fog ({@code fog.glsl}).
     *
     * @return the environmental fog's value at the camera (0 to 1) with rain fog {@code m}
     */
    public static float rainFogAtCamera(float m) {
        float start = hazeStart(m);
        float end = hazeEnd(m);
        return start >= 0.0F ? 0.0F : -start / (end - start);
    }

    /**
     * 1.12.2 has one linear fog, so the rain fog's haze goes into the render-distance fog: from vanilla's value at the
     * camera ({@link #rainFogAtCamera}) to full at the render-distance fog's {@code end}, unchanged. It is never less
     * fog than 1.21.6's larger-of-the-two (both lines meet or pass theirs at the camera and at the end).
     *
     * @return the fog start with rain fog {@code m} (0 to 1); {@code start} itself when that is already nearer
     */
    public static float rainFogStart(float start, float end, float m) {
        float atCamera = rainFogAtCamera(m);
        if (atCamera <= 0.0F) {
            return start;
        }
        return Math.min(start, -atCamera * end / (1.0F - atCamera));
    }

    /** @return where 1.21.6's environmental fog starts, in blocks from the camera, with rain fog {@code m} (0 to 1) */
    public static float hazeStart(float m) {
        return HAZE_START - 160.0F * m;
    }

    /** @return where 1.21.6's environmental fog is full, in blocks from the camera, with rain fog {@code m} (0 to 1) */
    public static float hazeEnd(float m) {
        return Math.max(96.0F, HAZE_END - 256.0F * m);
    }

    private static final float HAZE_START = 0.0F;
    private static final float HAZE_END = 1024.0F;

    // ---- 1.21.11: nether fog (the_nether's fog_start_distance and fog_end_distance) ----

    public static final float NETHER_FOG_START = 10.0F;
    public static final float NETHER_FOG_END = 96.0F;

    // ---- 1.21.11: the sunrise in rain and thunder (WeatherAttributes) ----

    /** Scales a sunrise glow's red, green and blue in place: rain toward (0.5, 0.5, 0.6), then thunder toward (0.25, 0.25, 0.3). */
    public static void weatherSunrise(float[] rgba, float rain, float thunder) {
        if (rain > 0.0F) {
            scale(rgba, rain, 0.5F, 0.5F, 0.6F);
        }
        if (thunder > 0.0F) {
            scale(rgba, thunder, 0.25F, 0.25F, 0.3F);
        }
    }

    private static void scale(float[] rgba, float amount, float r, float g, float b) {
        rgba[0] += (rgba[0] * r - rgba[0]) * amount;
        rgba[1] += (rgba[1] * g - rgba[1]) * amount;
        rgba[2] += (rgba[2] * b - rgba[2]) * amount;
    }

    // ---- 1.21.9: chat drafts (ChatScreen.removed, ChatComponent.createScreen) ----

    /** Why the chat screen closed. */
    public enum ChatExit { INTERRUPTED, INTENTIONAL, DONE }

    /**
     * {@code ChatScreen.removed}: a closed chat's text is kept as a draft when the screen was interrupted (another
     * screen took its place), or closed with Escape while Save Unsent Chats is on; never when sent or blank.
     */
    public static boolean keepsDraft(ChatExit exit, boolean saveDrafts, String text) {
        if (text == null || text.trim().isEmpty()) {
            return false;
        }
        boolean discard = exit != ChatExit.INTERRUPTED && (exit != ChatExit.INTENTIONAL || !saveDrafts);
        return !discard;
    }

    /**
     * {@code ChatComponent.ChatMethod.isDraftRestorable}: chat opened plainly restores any draft; chat opened with
     * "/" restores only a command. Chat opened with other text (a mod's) is left as it is.
     */
    public static boolean restoresDraft(String opening, String draft) {
        if (draft == null) {
            return false;
        }
        if ("".equals(opening)) {
            return true;
        }
        return "/".equals(opening) && draft.startsWith("/");
    }

    // ---- 1.21.9: the loading screen (LevelLoadingScreen) ----

    /**
     * {@code Minecraft.doWorldLoad}'s {@code createChunkLoadStatusView} radius: max(5, 3) + {@code RADIUS_AROUND_FULL_CHUNK}
     * + 1, a 35 by 35 grid. {@code RADIUS_AROUND_FULL_CHUNK} is the generation pyramid's reach for a full chunk, 11
     * (light 1, then features' terrain 1, terrain's biomes 1, biomes' structure starts 8).
     */
    public static final int LOADING_VIEW_RADIUS = 17;

    /** @return the y of "Loading terrain..." for a screen of this height, with the grid shown or not */
    public static int loadingTextY(int height, boolean grid) {
        int middle = height / 2;
        return grid ? middle - LOADING_VIEW_RADIUS * 2 - 9 * 3 : middle - 50;
    }
}
