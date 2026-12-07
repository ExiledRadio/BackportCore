package com.exiledradio.backportcore.client;

import com.exiledradio.backportcore.presentation.Feature;
import com.exiledradio.backportcore.presentation.Features;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.util.ResourceLocation;

import java.util.UUID;

/**
 * 1.19.3's default skins: Steve, Alex, Ari, Efe, Kai, Makena, Noor, Sunny and Zuri, each slim and wide, for players
 * with no skin of their own (offline or unauthenticated). The pick is 1.19.3's {@code DefaultPlayerSkin}:
 * {@code floorMod(uuid.hashCode(), 18)} over the slim nine then the wide nine, alphabetical, so a player gets the same
 * default here as in modern versions. Hooks of patch P125 ({@code asm.DefaultSkinTransformer}), on the results of
 * 1.12.2's {@code DefaultPlayerSkin.getDefaultSkin(UUID)} and {@code getSkinType(UUID)}. Feature
 * {@code defaultSkins}; by look it follows Textures at 1.19.3. Since Core 1.7.1.
 */
public final class DefaultSkins {

    private static final String[] NAMES = {"alex", "ari", "efe", "kai", "makena", "noor", "steve", "sunny", "zuri"};
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[NAMES.length * 2];

    static {
        for (int i = 0; i < NAMES.length; i++) {
            TEXTURES[i] = new ResourceLocation("backportcore", "textures/entity/player/slim/" + NAMES[i] + ".png");
            TEXTURES[NAMES.length + i] = new ResourceLocation("backportcore", "textures/entity/player/wide/" + NAMES[i] + ".png");
        }
    }

    private DefaultSkins() {
    }

    /** @return the index into 1.19.3's 18 default skins for this player: slim 0-8, wide 9-17 */
    public static int index(UUID uuid) {
        return Math.floorMod(uuid.hashCode(), TEXTURES.length);
    }

    /** @return true when the index is one of the slim (Alex-armed) skins */
    public static boolean slim(int index) {
        return index < NAMES.length;
    }

    /** The UUIDs P125's methods were called with, kept from their first line for their returns (see below). */
    private static final ThreadLocal<UUID> SKIN_UUID = new ThreadLocal<UUID>();
    private static final ThreadLocal<UUID> TYPE_UUID = new ThreadLocal<UUID>();

    /**
     * P125, first line of {@code getDefaultSkin(UUID)}. Mojang's frames drop the parameter once vanilla stops
     * reading it, so a return can't load it (VerifyError); it is kept here instead.
     */
    public static void enterSkin(UUID uuid) {
        SKIN_UUID.set(uuid);
    }

    /** P125, first line of {@code getSkinType(UUID)}: as {@link #enterSkin}. */
    public static void enterType(UUID uuid) {
        TYPE_UUID.set(uuid);
    }

    /** P125, each return of {@code getDefaultSkin(UUID)}, with the UUID {@link #enterSkin} kept. */
    public static ResourceLocation skin(ResourceLocation vanilla) {
        UUID uuid = SKIN_UUID.get();
        SKIN_UUID.remove();
        return skin(vanilla, uuid);
    }

    /** P125, each return of {@code getSkinType(UUID)}, with the UUID {@link #enterType} kept. */
    public static String type(String vanilla) {
        UUID uuid = TYPE_UUID.get();
        TYPE_UUID.remove();
        return type(vanilla, uuid);
    }

    /** P125: the result of {@code getDefaultSkin(UUID)}, or 1.19.3's when the feature is on. */
    public static ResourceLocation skin(ResourceLocation vanilla, UUID uuid) {
        return uuid != null && on() ? TEXTURES[index(uuid)] : vanilla;
    }

    /** P125: the result of {@code getSkinType(UUID)} ("default" or "slim"), or 1.19.3's when the feature is on. */
    public static String type(String vanilla, UUID uuid) {
        return uuid != null && on() ? (slim(index(uuid)) ? "slim" : "default") : vanilla;
    }

    private static boolean on() {
        return Features.on(Feature.DEFAULT_SKINS, () -> Presentation.isAtLeast(LookArea.TEXTURES, "1.19.3"));
    }
}
