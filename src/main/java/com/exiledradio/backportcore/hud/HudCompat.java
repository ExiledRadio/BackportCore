package com.exiledradio.backportcore.hud;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.Feature;
import com.exiledradio.backportcore.presentation.Features;

import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * HUD mods that draw a bar of the game's HUD themselves, so the backports' own version of that bar steps aside instead
 * of drawing a second one on top. Each of these cancels Forge's {@code RenderGameOverlayEvent.Pre} for the bar and
 * draws its own, so Forge never fires the bar's {@code Post}:
 * <ul>
 * <li>Classic Bars ({@code classicbar}): air and health, drawn as bars on {@code ALL}.</li>
 * <li>Better UX ({@code betterux}): air, health, the experience bar and the jump bar (its handler draws even when
 * another mod cancelled first).</li>
 * <li>RPG-Hud ({@code rpghud}): air, health, the experience bar and the jump bar, drawn on {@code ALL}'s post, in any
 * of its HUD styles but "vanilla" (its default), which leaves the game's own bars ({@code hud_type} in
 * {@code config/RPG-HUD/settings.cfg}, read again when the file changes).</li>
 * <li>Mantle ({@code mantle}): health, as one row of colored hearts.</li>
 * </ul>
 * Better HUD ({@code betterhud}) is left out: it fires each bar's own {@code Pre} and {@code Post} from its layout, so the
 * backports' drawing keeps working inside it. Scaling Health and First Aid replace the hearts only in some of their
 * modes; their cancelled {@code Pre} already keeps the frozen hearts away when they do. Ask with {@link #owner}; off by
 * {@code lookAndFeel.hudModsStepAside}.
 * Client only. Since Core 1.5.1.
 */
public final class HudCompat {

    /** The bars a HUD mod can take over. */
    public enum Bar {
        AIR("air bubbles"),
        HEALTH("hearts"),
        EXPERIENCE("experience bar"),
        JUMP_BAR("jump bar");

        private final String name;

        Bar(String name) {
            this.name = name;
        }
    }

    /** Mod id to the bars it draws itself, in the order they are checked. */
    private static final Map<String, Set<Bar>> MODS = new LinkedHashMap<>();

    static {
        MODS.put("classicbar", EnumSet.of(Bar.AIR, Bar.HEALTH));
        MODS.put("betterux", EnumSet.of(Bar.AIR, Bar.HEALTH, Bar.EXPERIENCE, Bar.JUMP_BAR));
        MODS.put("rpghud", EnumSet.of(Bar.AIR, Bar.HEALTH, Bar.EXPERIENCE, Bar.JUMP_BAR));
        MODS.put("mantle", EnumSet.of(Bar.HEALTH));
    }

    private HudCompat() {
    }

    /**
     * @return the name of the installed mod that draws this bar itself, or null when the backports draw it (none
     * installed, or {@code lookAndFeel.hudModsStepAside} is off)
     */
    @Nullable
    public static String owner(Bar bar) {
        if (!CoreConfig.lookAndFeel.hudModsStepAside) {
            return null;
        }
        if (installed == null) {
            Map<String, String> found = new LinkedHashMap<>();
            for (String id : MODS.keySet()) {
                if (Loader.isModLoaded(id)) {
                    found.put(id, name(id));
                }
            }
            installed = found;
        }
        for (Map.Entry<String, String> e : installed.entrySet()) {
            if (MODS.get(e.getKey()).contains(bar) && (!"rpghud".equals(e.getKey()) || rpgHudStyled())) {
                return e.getValue();
            }
        }
        return null;
    }

    /** The installed HUD mods (id to name), found once: the mod list never changes after loading. */
    @Nullable
    private static volatile Map<String, String> installed;

    private static long rpgHudChecked;
    private static long rpgHudModified = -1L;
    private static boolean rpgHudStyled;

    /** @return true while RPG-Hud draws its own bars: its {@code hud_type} is anything but vanilla (checked once a second) */
    private static synchronized boolean rpgHudStyled() {
        long now = System.currentTimeMillis();
        if (now - rpgHudChecked < 1000L) {
            return rpgHudStyled;
        }
        rpgHudChecked = now;
        File settings = new File(Loader.instance().getConfigDir(), "RPG-HUD/settings.cfg");
        long modified = settings.lastModified();
        if (modified != rpgHudModified) {
            rpgHudModified = modified;
            // No file yet: RPG-Hud writes its default, vanilla.
            String type = "vanilla";
            try {
                for (String line : Files.readAllLines(settings.toPath(), StandardCharsets.UTF_8)) {
                    if (line.trim().startsWith("H:hud_type=")) {
                        type = line.trim().substring("H:hud_type=".length()).trim();
                    }
                }
            } catch (IOException | RuntimeException e) {
                type = "vanilla";
            }
            rpgHudStyled = !"vanilla".equalsIgnoreCase(type);
        }
        return rpgHudStyled;
    }

    /** @return true when an installed HUD mod draws this bar, so the backports leave it alone */
    public static boolean stepsAside(Bar bar) {
        return owner(bar) != null;
    }

    /**
     * @return true when Core draws the air bar (1.21.2's bubbles, {@code look121/client/AirBubbles}): the look or
     * {@code features.airBubblePop} has them on and no HUD mod draws air. A backport that draws air bubbles of its own,
     * as Update Aquatic Backport's refill after surfacing, leaves them to Core then.
     */
    public static boolean coreDrawsAir() {
        return Features.on(Feature.AIR_BUBBLE_POP)
                && !stepsAside(Bar.AIR);
    }

    /** One log line per bar a HUD mod took over, at load complete. */
    public static void log() {
        for (Bar bar : Bar.values()) {
            String owner = owner(bar);
            if (owner != null) {
                BackportCore.LOGGER.info("{} draws the {}, so the backports leave them alone (lookAndFeel.hudModsStepAside).",
                        owner, bar.name);
            }
        }
    }

    private static String name(String modId) {
        ModContainer mod = Loader.instance().getIndexedModList().get(modId);
        return mod == null ? modId : mod.getName();
    }
}
