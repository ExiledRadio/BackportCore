package com.exiledradio.backportcore.presentation;

import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Which panorama the title screen shows, from Core's {@code presentation.panorama} setting:
 * <ul>
 * <li>{@code LATEST} (the default): the custom panorama when there is one ({@link Presentation#customPanorama(String)},
 * {@code config/backportcore/panorama/} or a resource pack), otherwise the newest installed version that has one;</li>
 * <li>{@code CUSTOM}: the custom panorama, otherwise {@code LATEST};</li>
 * <li>a version ({@code "1.14"}, or {@code "1.12.2"} for 1.12.2's own): that version's, when it is installed and
 * has one, otherwise {@code LATEST};</li>
 * <li>{@code ROTATE}: a different one each launch, from every installed version's, 1.12.2's and the custom one.</li>
 * </ul>
 */
public final class PanoramaChoice {

    public static final String LATEST = "LATEST";
    public static final String ROTATE = "ROTATE";
    /** Since Core 1.5.0. */
    public static final String CUSTOM = "CUSTOM";

    /** Where {@code ROTATE} remembers the last launch's pick, in Core's options file. */
    public static final String LAST_ROTATED_KEY = "backportcore:last_rotated_panorama";

    /** The version whose faces show. */
    public final GameVersion version;
    /** Its six faces, or null for 1.12.2's own (vanilla's {@code minecraft:textures/gui/title/background/}). */
    @Nullable
    public final ResourceLocation[] faces;
    /** True for the custom panorama; {@link #version} is then the newest installed version with one, or 1.12.2. */
    public final boolean custom;

    private PanoramaChoice(GameVersion version, @Nullable ResourceLocation[] faces) {
        this(version, faces, false);
    }

    private PanoramaChoice(GameVersion version, @Nullable ResourceLocation[] faces, boolean custom) {
        this.version = version;
        this.faces = faces;
        this.custom = custom;
    }

    /** @return what {@code ROTATE} remembers for this choice: {@code CUSTOM} or the version */
    public String key() {
        return this.custom ? CUSTOM : this.version.toString();
    }

    /** {@link #choose(String, List, ResourceLocation[], String, Random)} with no custom panorama. */
    public static PanoramaChoice choose(String setting, List<Presentation.Panorama> available, @Nullable String lastRotated, Random random) {
        return choose(setting, available, null, lastRotated, random);
    }

    /**
     * @param setting     the config value
     * @param available   installed versions with a panorama, oldest first ({@link Presentation#panoramas()})
     * @param custom      the custom panorama's six faces, or null when there is none
     * @param lastRotated what {@code ROTATE} showed last launch ({@link #key()}), or null
     */
    public static PanoramaChoice choose(String setting, List<Presentation.Panorama> available, @Nullable ResourceLocation[] custom,
            @Nullable String lastRotated, Random random) {
        String s = setting == null ? LATEST : setting.trim().toUpperCase(Locale.ROOT);
        if (ROTATE.equals(s)) {
            List<PanoramaChoice> all = new ArrayList<PanoramaChoice>();
            all.add(new PanoramaChoice(GameVersion.BASE, null));
            for (Presentation.Panorama p : available) {
                all.add(new PanoramaChoice(p.version, p.faces));
            }
            if (custom != null) {
                all.add(new PanoramaChoice(latest(available).version, custom, true));
            }
            if (all.size() > 1 && lastRotated != null) {
                all.removeIf(c -> c.key().equalsIgnoreCase(lastRotated));
            }
            return all.get(random.nextInt(all.size()));
        }
        if (CUSTOM.equals(s) && custom == null) {
            Presentation.LOG.warn("presentation.panorama: CUSTOM, but no custom panorama was found; showing the latest");
        }
        if (LATEST.equals(s) || s.isEmpty() || CUSTOM.equals(s)) {
            return latest(available, custom);
        }
        GameVersion wanted;
        try {
            wanted = GameVersion.parse(s);
        } catch (IllegalArgumentException e) {
            Presentation.LOG.warn("presentation.panorama: \"{}\" is not LATEST, CUSTOM, ROTATE or a version; showing the latest", setting);
            return latest(available, custom);
        }
        if (wanted.equals(GameVersion.BASE)) {
            return new PanoramaChoice(GameVersion.BASE, null);
        }
        for (Presentation.Panorama p : available) {
            if (p.version.equals(wanted)) {
                return new PanoramaChoice(p.version, p.faces);
            }
        }
        Presentation.LOG.warn("presentation.panorama: no installed backport brings {}'s panorama; showing the latest", wanted);
        return latest(available, custom);
    }

    /** {@code LATEST}: the custom panorama when there is one, otherwise the newest installed version's. */
    private static PanoramaChoice latest(List<Presentation.Panorama> available, @Nullable ResourceLocation[] custom) {
        return custom != null ? new PanoramaChoice(latest(available).version, custom, true) : latest(available);
    }

    private static PanoramaChoice latest(List<Presentation.Panorama> available) {
        if (available.isEmpty()) {
            return new PanoramaChoice(GameVersion.BASE, null);
        }
        Presentation.Panorama p = available.get(available.size() - 1);
        return new PanoramaChoice(p.version, p.faces);
    }

    /** @return {@code config/backportcore/panorama/}, where a modpack can put the custom panorama's faces */
    public static java.io.File folder() {
        return new java.io.File(new java.io.File(net.minecraftforge.fml.common.Loader.instance().getConfigDir(), "backportcore"), "panorama");
    }

    /** @return true when {@link #folder()} has all six faces ({@code panorama_0.png} to {@code panorama_5.png}) */
    public static boolean folderHasFaces() {
        java.io.File dir = folder();
        for (int i = 0; i < 6; i++) {
            if (!new java.io.File(dir, "panorama_" + i + ".png").isFile()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString() {
        if (this.custom) {
            return "custom panorama (" + this.faces[0] + "...)";
        }
        return "panorama " + this.version + (this.faces == null ? " (1.12.2's own)" : " (" + this.faces[0] + "...)");
    }
}
