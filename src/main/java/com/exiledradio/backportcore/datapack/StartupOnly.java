package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.datapack.registry.BannerPatterns;

import net.minecraftforge.fml.common.Loader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/**
 * What of a world's own pack does not work in that world alone: only from the drop-in folder
 * ({@code config/backportcore/datapacks/}) and after a restart. Since a world's packs register their enchantments and
 * blocks as it opens ({@link WorldEntries}), one thing is left: Village &amp; Pillage Backport's loom lists the banner
 * patterns once per game, so a new pattern that comes with a world is not among them (banners that have it, from
 * commands, loot or structures, do show it).
 *
 * @since 1.9.0
 */
public final class StartupOnly {

    private StartupOnly() {
    }

    /**
     * Reads the pack's files (a big pack takes a while: not on the client thread).
     *
     * @return the files concerned ({@code ns:banner_pattern/x}), sorted; none for a drop-in pack
     */
    public static List<String> of(PackRepository.Pack pack) {
        if (pack.source != PackRepository.Source.WORLD) {
            return Collections.emptyList();
        }
        List<String> dirs = new ArrayList<String>();
        dirs.add("");
        for (PackMeta.Overlay o : pack.overlays()) {
            dirs.add(o.directory + "/");
        }
        TreeSet<String> out = new TreeSet<String>();
        for (String file : pack.files()) {
            for (String dir : dirs) {
                if (!file.startsWith(dir + "data/")) {
                    continue;
                }
                String path = file.substring(dir.length() + 5);
                int slash = path.indexOf('/');
                if (slash > 0 && of(path.substring(0, slash), path.substring(slash + 1))) {
                    int dot = path.lastIndexOf('.');
                    out.add(path.substring(0, slash) + ":" + path.substring(slash + 1, dot > slash ? dot : path.length()));
                }
            }
        }
        return Collections.unmodifiableList(new ArrayList<String>(out));
    }

    private static boolean of(String ns, String rest) {
        if (rest.startsWith("banner_pattern/") && rest.endsWith(".json")) {
            String id = ns + ":" + rest.substring("banner_pattern/".length(), rest.length() - ".json".length());
            return Loader.isModLoaded("villagerbackport") && !BannerPatterns.sinceStartup(id);
        }
        return PackReport.startupOnly(rest);
    }
}
