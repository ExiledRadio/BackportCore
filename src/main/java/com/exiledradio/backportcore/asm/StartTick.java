package com.exiledradio.backportcore.asm;

/**
 * The places all over the game's start from which Core may draw the start's window (P470, {@code MainThreadStart}). Plain
 * Java without a Minecraft class: the first of them run before the game's own classes are loaded.
 */
public final class StartTick {

    /**
     * True on the Android launchers (PojavLauncher, MojoLauncher and those made from them). They turn Forge's own start
     * screen off, as their graphics have one context only. {@code -Dbackportcore.startWindow=main} acts as one, for tests.
     */
    public static final boolean ANDROID = android();

    /** What draws, once it is ready to be asked from anywhere. Set and used on the game's thread; others only read it. */
    private static Runnable drawing;

    private StartTick() {
    }

    private static boolean android() {
        if ("main".equals(System.getProperty("backportcore.startWindow"))) {
            return true;
        }
        try {
            if (System.getProperty("os.version", "").startsWith("Android") || System.getProperty("java.vendor", "").contains("Android")) {
                return true;
            }
            for (String name : System.getenv().keySet()) {
                if (name.startsWith("POJAV") || name.startsWith("MOJO_") || name.equals("MOD_ANDROID_RUNTIME")) {
                    return true;
                }
            }
        } catch (SecurityException e) {
            // Then it stays as it is.
        }
        return false;
    }

    public static void drawWith(Runnable r) {
        drawing = r;
    }

    private static int asked;

    /** From places passed millions of times: looks at the clock only each 128th time. Another thread's count does no harm. */
    public static void pollOften() {
        if (drawing != null && (++asked & 127) == 0) {
            poll();
        }
    }

    /** From anywhere on the way: draws if it is time to. */
    public static void poll() {
        Runnable r = drawing;
        if (r != null) {
            r.run();
        }
    }
}
