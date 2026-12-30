package com.exiledradio.backportcore.presentation;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Single newer features, à la carte: each {@link Feature} follows the look version unless Core's {@code features}
 * setting for it is ON or OFF, or a mod asked for it ({@link #request}). The feature's own code asks
 * {@link #on(Feature, BooleanSupplier)} with its look gate; an option-gated feature asks through its option
 * ({@link com.exiledradio.backportcore.presentation.option.PresentationOption#feature}), whose {@code isShown()} then
 * follows the override. A dedicated server never overrides: every feature is client only. Since Core 1.5.0.
 */
public final class Features {

    private static final Map<Feature, Boolean> REQUESTED = new EnumMap<Feature, Boolean>(Feature.class);
    @Nullable
    private static Map<Feature, CoreConfig.FeatureSetting> testSettings;

    private Features() {
    }

    /**
     * For mod and modpack authors: turns one feature on (or off) whatever the look, as the player's own setting does. The
     * player's ON or OFF still wins. Call it from pre-init or init; a dedicated server ignores it.
     */
    public static synchronized void request(Feature feature, boolean on) {
        REQUESTED.put(feature, on);
        ModContainer mod = Loader.instance().activeModContainer();
        BackportCore.LOGGER.info("Features: {} {} by {}", feature.field(), on ? "on" : "off",
                mod == null ? "unknown" : mod.getModId());
    }

    /** @return the feature's setting: the player's, else a mod's {@link #request}, else DEFAULT */
    public static synchronized CoreConfig.FeatureSetting setting(Feature feature) {
        CoreConfig.FeatureSetting s = testSettings != null && testSettings.containsKey(feature) ? testSettings.get(feature) : feature.setting();
        if (s == CoreConfig.FeatureSetting.DEFAULT) {
            Boolean asked = REQUESTED.get(feature);
            if (asked != null) {
                return asked ? CoreConfig.FeatureSetting.ON : CoreConfig.FeatureSetting.OFF;
            }
        }
        return s;
    }

    /** @return true or false when the feature is forced on or off, or null when it follows the look */
    @Nullable
    public static Boolean override(Feature feature) {
        if (FMLCommonHandler.instance().getSide().isServer()) {
            return null;
        }
        return resolve(setting(feature));
    }

    /** @return true or false for ON or OFF, null for DEFAULT */
    @Nullable
    public static Boolean resolve(CoreConfig.FeatureSetting s) {
        switch (s) {
            case ON:
                return Boolean.TRUE;
            case OFF:
                return Boolean.FALSE;
            default:
                return null;
        }
    }

    /** @return true while the feature is on: its override, else {@code byLook} (the feature's gate at the look) */
    public static boolean on(Feature feature, BooleanSupplier byLook) {
        return on(override(feature), byLook);
    }

    /** @return {@code override} when set, else {@code byLook} */
    public static boolean on(@Nullable Boolean override, BooleanSupplier byLook) {
        return override != null ? override : byLook.getAsBoolean();
    }

    /** @return true while the feature is on, with the look gate "the look is at its version or later" */
    public static boolean on(Feature feature) {
        return on(feature, () -> Presentation.isAtLeast(feature.since().toString()));
    }

    /** @return true while the feature is on, with the look gate "{@code area} is at its version or later" */
    public static boolean on(Feature feature, LookArea area) {
        return on(feature, () -> Presentation.isAtLeast(area, feature.since().toString()));
    }

    /** For the self-tests: a setting in place of the config's, or null to clear them all. */
    public static synchronized void setForTests(@Nullable Feature feature, @Nullable CoreConfig.FeatureSetting s) {
        if (feature == null) {
            testSettings = null;
            REQUESTED.clear();
            return;
        }
        if (testSettings == null) {
            testSettings = new EnumMap<Feature, CoreConfig.FeatureSetting>(Feature.class);
        }
        testSettings.put(feature, s);
    }
}
