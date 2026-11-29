package com.exiledradio.backportcore.presentation.option;

import com.exiledradio.backportcore.presentation.GameVersion;
import com.exiledradio.backportcore.presentation.Presentation;

import javax.annotation.Nullable;

/**
 * One option a backport adds to vanilla's options screens: its id, its label, the screen it goes on, the
 * version that added it and (optionally) the version that removed it.
 *
 * <p>Make one with {@link ToggleOption}, {@link SliderOption} or {@link CycleOption}, then register it with
 * {@link com.exiledradio.backportcore.presentation.Contribution#option(PresentationOption)}, which also makes
 * that contribution's version its {@link #since(String) since} version unless one was set. Read its value with
 * the kind's {@code get()} wherever the option takes effect; Core saves it in
 * {@code config/backportcore/options.txt}, one {@code id:value} line each, as vanilla's options.txt does.
 *
 * <p>It shows only while the newest installed version is at or after {@code since} (and before
 * {@code until}). Where it shows is {@link OptionScreen#resolve}: a screen that does not exist at the newest
 * version sends it to that screen's fallback.
 */
public abstract class PresentationOption {

    private final String id;
    private final String labelKey;
    private final OptionScreen screen;
    @Nullable
    private GameVersion since;
    @Nullable
    private GameVersion until;
    @Nullable
    private String after;
    @Nullable
    private String tooltipKey;
    private final java.util.List<OptionScreen> alsoOn = new java.util.ArrayList<OptionScreen>();
    @Nullable
    private com.exiledradio.backportcore.presentation.LookArea area;
    private boolean loaded;
    @Nullable
    private java.util.function.BooleanSupplier available;
    @Nullable
    private java.util.function.BooleanSupplier active;
    @Nullable
    private String inactiveTooltip;

    /**
     * @param id       unique and permanent: {@code "modid:name"}; it is the key in the options file
     * @param labelKey the lang key of its label, as vanilla's options use ({@code "options.entityDistanceScaling"})
     * @param screen   the screen vanilla has it on at the version that added it
     */
    protected PresentationOption(String id, String labelKey, OptionScreen screen) {
        if (id == null || id.indexOf(':') <= 0 || id.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("option id must be \"modid:name\": " + id);
        }
        this.id = id;
        this.labelKey = labelKey;
        this.screen = screen;
    }

    public final String id() {
        return this.id;
    }

    /** @return the id without its namespace: vanilla's option name for the backports' copies ({@code toggle_crouch}) */
    public final String path() {
        return this.id.substring(this.id.indexOf(':') + 1);
    }

    public final String labelKey() {
        return this.labelKey;
    }

    /** @return the screen it was placed on (before {@link OptionScreen#resolve}) */
    public final OptionScreen screen() {
        return this.screen;
    }

    @Nullable
    public final GameVersion since() {
        return this.since;
    }

    @Nullable
    public final GameVersion until() {
        return this.until;
    }

    /** @return the id it is placed after on its screen, or null to go after the screen's own options */
    @Nullable
    public final String after() {
        return this.after;
    }

    /** The version that added this option. Defaults to the version of the contribution it is registered with. */
    public PresentationOption since(String version) {
        this.since = GameVersion.parse(version);
        return this;
    }

    /** The version that removed it again, if one did: it is hidden from that version on. */
    public PresentationOption until(String version) {
        this.until = GameVersion.parse(version);
        return this;
    }

    /**
     * Places it right after another entry of the same screen, as vanilla's layout at the newest version has it:
     * another option's id, or one of vanilla's own entries by its {@code GameSettings.Options} name
     * ({@code "RENDER_CLOUDS"}, {@code "NARRATOR"}). Honored on the list screens (Video Settings and Core's
     * own screens); on the others it goes after the screen's own buttons.
     */
    public PresentationOption after(String entry) {
        this.after = entry;
        return this;
    }

    /**
     * Its tooltip (1.16-pre1: every option of Video Settings and the screens like it shows one while hovered): a
     * lang key, as vanilla's {@code "options.screenEffectScale.tooltip"}. Lines break at 200 pixels, as vanilla's.
     */
    public PresentationOption tooltip(String key) {
        this.tooltipKey = key;
        return this;
    }

    /** @return its tooltip's lang key now (a cycle option's may follow its value), or null */
    @Nullable
    public String tooltipKey() {
        return this.tooltipKey;
    }

    /**
     * Also shows it on another screen, as vanilla does for some (1.16.2's Distortion Effects and FOV Effects are
     * on Video Settings and on Accessibility Settings). Both buttons change the one value. A screen that does not
     * exist at the newest version resolves to its fallback, as {@link #screen()} does; the option never shows
     * twice on one screen.
     */
    public PresentationOption alsoOn(OptionScreen... screens) {
        for (OptionScreen s : screens) {
            if (s != this.screen && !this.alsoOn.contains(s)) {
                this.alsoOn.add(s);
            }
        }
        return this;
    }

    /** @return the other screens it shows on (before {@link OptionScreen#resolve}) */
    public final java.util.List<OptionScreen> alsoOn() {
        return java.util.Collections.unmodifiableList(this.alsoOn);
    }

    /** @return true when, with {@code newest} the newest installed version, it shows on {@code target} */
    public final boolean isOn(OptionScreen target, GameVersion newest) {
        // A vanilla option a later version moved (Toggle Crouch and Toggle Sprint): its screens at that version.
        java.util.List<OptionScreen> moved = com.exiledradio.backportcore.presentation.VanillaRevisions.vanillaScreens(path(), newest);
        if (moved != null) {
            for (OptionScreen s : moved) {
                if (s.resolve(newest) == target) {
                    return true;
                }
            }
            return false;
        }
        if (this.screen.resolve(newest) == target) {
            return true;
        }
        for (OptionScreen s : this.alsoOn) {
            if (s.resolve(newest) == target) {
                return true;
            }
        }
        return false;
    }

    // ---- Core's own copy (Core 1.4.7) ----

    private boolean coreOwned;
    @Nullable
    private PresentationOption canonical;
    private final java.util.List<PresentationOption> mirrors = new java.util.ArrayList<PresentationOption>();

    /**
     * Marks it as Backport Core's own (an option Core moved out of a backport, under the backport's id so saved values
     * stay): an older backport jar that still registers its own copy under the same id gets that copy made a mirror of
     * this one ({@link #canonical()}), so the screens show one button and both read one value. Since Core 1.4.7.
     */
    public final PresentationOption ownedByCore() {
        this.coreOwned = true;
        return this;
    }

    /** @return true for one of Core's own options ({@link #ownedByCore()}) */
    public final boolean isCoreOwned() {
        return this.coreOwned;
    }

    /**
     * @return the option this one follows (an older backport's copy of an option Core now owns), or null: every value
     *         read or set on a mirror is the canonical one's. Since Core 1.4.7.
     */
    @Nullable
    public final PresentationOption canonical() {
        return this.canonical;
    }

    /** Makes this a mirror of {@code of} (same id and kind): called by Presentation when a copy is registered. */
    public final void mirror(PresentationOption of) {
        if (of == this || of.getClass() != getClass() || !of.id.equals(this.id)) {
            throw new IllegalArgumentException(this.id + " cannot follow " + of.id);
        }
        this.canonical = of;
        synchronized (of.mirrors) {
            of.mirrors.add(this);
        }
    }

    /** Runs each mirror's change listener (a mirror's owner may listen on its own copy). */
    protected final void changedMirrors() {
        java.util.List<PresentationOption> copy;
        synchronized (this.mirrors) {
            copy = new java.util.ArrayList<PresentationOption>(this.mirrors);
        }
        for (PresentationOption m : copy) {
            try {
                m.mirrorChanged();
            } catch (RuntimeException e) {
                OptionStore.LOG.warn("Option {}: a copy's change listener failed", this.id, e);
            }
        }
    }

    /** A mirror's own listener, with the canonical option's new value. */
    protected void mirrorChanged() {
    }

    /** @return true while the version its part of the look resolves at ({@link #area()}) shows it, and it is available */
    public final boolean isShown() {
        if (this.canonical != null) {
            return this.canonical.isShown();
        }
        if (this.available != null && !this.available.getAsBoolean()) {
            return false;
        }
        Boolean forced = this.feature == null ? null : com.exiledradio.backportcore.presentation.Features.override(this.feature);
        return forced != null ? forced : isShownAt(Presentation.newest(area()));
    }

    @Nullable
    private com.exiledradio.backportcore.presentation.Feature feature;

    /**
     * Ties it to one of Core's single features ({@link com.exiledradio.backportcore.presentation.Features}): ON shows it
     * at any look, OFF hides it, DEFAULT keeps its version. Since Core 1.5.0.
     */
    public PresentationOption feature(com.exiledradio.backportcore.presentation.Feature feature) {
        this.feature = feature;
        return this;
    }

    /** @return the single feature it belongs to, or null */
    @Nullable
    public final com.exiledradio.backportcore.presentation.Feature feature() {
        return this.feature;
    }

    /**
     * Shows it only while this answers true: a setting this game cannot honor (Borderless fullscreen where LWJGL 3 draws
     * the window) is left off, as vanilla leaves off a setting a platform lacks. Since Core 1.4.4.
     */
    public PresentationOption availableWhen(java.util.function.BooleanSupplier available) {
        this.available = available;
        return this;
    }

    /**
     * Shows it, but greyed out (it cannot be pressed) while this answers false, with {@code inactiveTooltip} (a lang key,
     * or null to keep its own) as its tooltip: vanilla's High Contrast without its resource pack, Rotate With Minecarts
     * outside a world with Minecart Improvements. Since Core 1.4.5.
     */
    public PresentationOption activeWhen(java.util.function.BooleanSupplier active, @Nullable String inactiveTooltip) {
        this.active = active;
        this.inactiveTooltip = inactiveTooltip;
        return this;
    }

    /** @return false while it shows greyed out ({@link #activeWhen}) */
    public final boolean isActive() {
        if (this.canonical != null) {
            return this.canonical.isActive();
        }
        return this.active == null || this.active.getAsBoolean();
    }

    /** @return the tooltip it shows while greyed out, or null for its own */
    @Nullable
    public final String inactiveTooltipKey() {
        return this.inactiveTooltip;
    }

    /**
     * The part of the look it belongs to (Core's Look &amp; Feel page): while that part is off, the option is hidden and,
     * where its code asks {@link #isShown()}, has no effect. By default its screen's: Video Settings, Chat, Music and
     * Sounds, else the options screens.
     */
    public PresentationOption area(com.exiledradio.backportcore.presentation.LookArea area) {
        this.area = area;
        return this;
    }

    /** @return the part of the look it belongs to */
    public final com.exiledradio.backportcore.presentation.LookArea area() {
        if (this.area != null) {
            return this.area;
        }
        switch (this.screen) {
            case VIDEO:
                return com.exiledradio.backportcore.presentation.LookArea.VIDEO;
            case CHAT:
                return com.exiledradio.backportcore.presentation.LookArea.CHAT;
            case SOUNDS:
                return com.exiledradio.backportcore.presentation.LookArea.MUSIC;
            default:
                return com.exiledradio.backportcore.presentation.LookArea.OPTIONS;
        }
    }

    /** @return true when version {@code v} shows it */
    public final boolean isShownAt(GameVersion v) {
        return (this.since == null || v.isAtLeast(this.since)) && (this.until == null || !v.isAtLeast(this.until));
    }

    /** Reads the saved value once, the first time it is needed. */
    protected final void ensureLoaded() {
        if (!this.loaded) {
            this.loaded = true;
            String saved = OptionStore.get(this.id);
            if (saved != null) {
                try {
                    read(saved);
                } catch (RuntimeException e) {
                    OptionStore.LOG.warn("Option {}: ignoring saved value \"{}\"", this.id, saved);
                }
            }
        }
    }

    /** Saves the current value. */
    protected final void save() {
        OptionStore.put(this.id, write());
    }

    /** Sets the value from its saved form and saves it (no change listener runs). Used for versioned defaults. */
    public final void setSaved(String value) {
        if (this.canonical != null) {
            this.canonical.setSaved(value);
            return;
        }
        ensureLoaded();
        read(value);
        save();
    }

    /** @return the current value as saved in the options file */
    public abstract String write();

    /** Sets the value from its saved form; may throw on a malformed value. */
    public abstract void read(String saved);

    /** Puts the default value back and saves it. */
    public abstract void reset();
}
