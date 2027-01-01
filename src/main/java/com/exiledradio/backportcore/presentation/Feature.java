package com.exiledradio.backportcore.presentation;

import com.exiledradio.backportcore.CoreConfig;

/**
 * The single newer features a modpack can turn on (or off) whatever the look version: Core's {@code features} settings
 * ({@link CoreConfig#features}, also on the Look &amp; Feel page). Each is client only. Ask with {@link Features#on}.
 * {@code docs/FEATURES.md} lists them. Since Core 1.5.0.
 */
public enum Feature {

    SNEAK_SPRINT_TOGGLES("sneakSprintToggles", "1.15"),
    GAME_MODE_SWITCHER("gameModeSwitcher", "1.16"),
    AUTOSAVE_INDICATOR("autosaveIndicator", "1.18"),
    DEFAULT_SKINS("defaultSkins", "1.19.3"),
    NOTIFICATION_TIME("notificationTime", "1.19.4"),
    FRAME_CHARTS("frameCharts", "1.20.2"),
    REDUCE_FPS_WHEN_INACTIVE("reduceFpsWhenInactive", "1.21.2"),
    HIGH_CONTRAST_OUTLINE("highContrastOutline", "1.21.2"),
    AIR_BUBBLE_POP("airBubblePop", "1.21.2"),
    ITEM_RARITY_TOOLTIPS("itemRarityTooltips", "1.21.2"),
    LOCATOR_BAR("locatorBar", "1.21.6"),
    MODERN_FOG("modernFog", "1.21.6"),
    INVERT_MOUSE_X("invertMouseX", "1.21.9"),
    SPRINT_WINDOW("sprintWindow", "1.21.9"),
    CHAT_DRAFTS("chatDrafts", "1.21.9"),
    REPEAT_RECIPE("repeatRecipe", "26.4"),
    OTHER_PLAYERS("otherPlayers", "26.4"),
    IMPROVED_FOG("improvedFog", "26.4");

    private final String field;
    private final GameVersion since;

    Feature(String field, String since) {
        this.field = field;
        this.since = GameVersion.parse(since);
    }

    /** @return its setting's name in Core's config ({@code features.<field>}) */
    public String field() {
        return this.field;
    }

    /** @return the version that added it */
    public GameVersion since() {
        return this.since;
    }

    /** @return its setting in Core's config */
    public CoreConfig.FeatureSetting setting() {
        CoreConfig.FeatureSettings s = CoreConfig.features;
        CoreConfig.FeatureSetting v;
        switch (this) {
            case SNEAK_SPRINT_TOGGLES:
                v = s.sneakSprintToggles;
                break;
            case GAME_MODE_SWITCHER:
                v = s.gameModeSwitcher;
                break;
            case AUTOSAVE_INDICATOR:
                v = s.autosaveIndicator;
                break;
            case DEFAULT_SKINS:
                v = s.defaultSkins;
                break;
            case NOTIFICATION_TIME:
                v = s.notificationTime;
                break;
            case FRAME_CHARTS:
                v = s.frameCharts;
                break;
            case REDUCE_FPS_WHEN_INACTIVE:
                v = s.reduceFpsWhenInactive;
                break;
            case HIGH_CONTRAST_OUTLINE:
                v = s.highContrastOutline;
                break;
            case AIR_BUBBLE_POP:
                v = s.airBubblePop;
                break;
            case ITEM_RARITY_TOOLTIPS:
                v = s.itemRarityTooltips;
                break;
            case LOCATOR_BAR:
                v = s.locatorBar;
                break;
            case MODERN_FOG:
                v = s.modernFog;
                break;
            case INVERT_MOUSE_X:
                v = s.invertMouseX;
                break;
            case SPRINT_WINDOW:
                v = s.sprintWindow;
                break;
            case CHAT_DRAFTS:
                v = s.chatDrafts;
                break;
            case REPEAT_RECIPE:
                v = s.repeatRecipe;
                break;
            case OTHER_PLAYERS:
                v = s.otherPlayers;
                break;
            case IMPROVED_FOG:
                v = s.improvedFog;
                break;
            default:
                v = null;
        }
        return v == null ? CoreConfig.FeatureSetting.DEFAULT : v;
    }
}
