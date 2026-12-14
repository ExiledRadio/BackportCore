package com.exiledradio.backportcore.datapack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/**
 * What of a world's own pack does not work in that world alone: only from the drop-in folder
 * ({@code config/backportcore/datapacks/}) and after a restart. Since a world's packs register their enchantments and
 * blocks as it opens ({@link WorldEntries}), nothing is left here; a kind of file only the drop-in folder is read for
 * would be.
 *
 * @since 1.9.0
 */
public final class StartupOnly {

    private StartupOnly() {
    }

    /**
     * Reads the pack's files (a big pack takes a while: not on the client thread).
     *
     * @return the files concerned, sorted; none for a drop-in pack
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
                if (slash > 0 && PackReport.startupOnly(path.substring(slash + 1))) {
                    int dot = path.lastIndexOf('.');
                    out.add(path.substring(0, slash) + ":" + path.substring(slash + 1, dot > slash ? dot : path.length()));
                }
            }
        }
        return Collections.unmodifiableList(new ArrayList<String>(out));
    }

}
