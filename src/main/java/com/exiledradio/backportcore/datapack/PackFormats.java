package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.presentation.GameVersion;
import com.exiledradio.backportcore.presentation.Presentation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Which data pack format each Minecraft version reads, and the one Core claims. The rows were measured from each
 * version's {@code version.json} by {@code tools/datapacks/formats.py} where a jar was at hand (1.14.4 on); 3, 8, 12
 * and 80 are from the wiki. Rerun the tool for each new release and add its row.
 *
 * <p>Core claims the format of the newest installed backport ({@link Presentation#installedNewest()}), as trades and
 * the look do: a pack's overlays for later versions stay off until a backport of that version is installed, so a pack
 * never names content the game lacks through an overlay. With no backport installed, Core claims 1.12.2's format 3.
 *
 * @since 1.8.0
 */
public final class PackFormats {

    /** One format and the first release that reads it. */
    public static final class Row {
        public final PackFormat format;
        public final GameVersion since;
        public final String sinceText;

        Row(PackFormat format, String since) {
            this.format = format;
            this.since = GameVersion.parse(since);
            this.sinceText = since;
        }
    }

    private static final List<Row> ROWS;

    static {
        List<Row> rows = new ArrayList<Row>();
        rows.add(new Row(PackFormat.of(3), "1.12"));
        rows.add(new Row(PackFormat.of(4), "1.13"));
        rows.add(new Row(PackFormat.of(5), "1.15"));
        rows.add(new Row(PackFormat.of(6), "1.16.2"));
        rows.add(new Row(PackFormat.of(7), "1.17"));
        rows.add(new Row(PackFormat.of(8), "1.18"));
        rows.add(new Row(PackFormat.of(9), "1.18.2"));
        rows.add(new Row(PackFormat.of(10), "1.19"));
        rows.add(new Row(PackFormat.of(12), "1.19.4"));
        rows.add(new Row(PackFormat.of(15), "1.20"));
        rows.add(new Row(PackFormat.of(18), "1.20.2"));
        rows.add(new Row(PackFormat.of(26), "1.20.3"));
        rows.add(new Row(PackFormat.of(41), "1.20.5"));
        rows.add(new Row(PackFormat.of(48), "1.21"));
        rows.add(new Row(PackFormat.of(57), "1.21.2"));
        rows.add(new Row(PackFormat.of(61), "1.21.4"));
        rows.add(new Row(PackFormat.of(71), "1.21.5"));
        rows.add(new Row(PackFormat.of(80), "1.21.6"));
        rows.add(new Row(PackFormat.of(81), "1.21.7"));
        rows.add(new Row(new PackFormat(88, 0), "1.21.9"));
        rows.add(new Row(new PackFormat(94, 1), "1.21.11"));
        rows.add(new Row(new PackFormat(101, 1), "26.1"));
        rows.add(new Row(new PackFormat(107, 1), "26.2"));
        rows.add(new Row(new PackFormat(121, 0), "26.3"));
        rows.add(new Row(new PackFormat(129, 0), "26.4"));
        ROWS = Collections.unmodifiableList(rows);
    }

    private PackFormats() {
    }

    public static List<Row> rows() {
        return ROWS;
    }

    /** @return the newest format Core knows (26.4's 129) */
    public static PackFormat newest() {
        return ROWS.get(ROWS.size() - 1).format;
    }

    /** @return the format {@code version} reads: the row of the newest release at or before it */
    public static PackFormat of(GameVersion version) {
        Row found = ROWS.get(0);
        for (Row r : ROWS) {
            if (version.isAtLeast(r.since)) {
                found = r;
            }
        }
        return found.format;
    }

    /** @return the first release that reads {@code format} or the nearest one before it ("1.20.5"), for messages */
    public static String version(PackFormat format) {
        Row found = null;
        for (Row r : ROWS) {
            if (format.compareTo(r.format) >= 0) {
                found = r;
            }
        }
        return found == null ? "before 1.13" : found.sinceText;
    }

    /** @return the format Core acts as when it picks a pack's overlays: the newest installed backport's (decision D3) */
    public static PackFormat claimed() {
        return of(Presentation.installedNewest());
    }

    /** @return the version {@link #claimed()} comes from ("1.21.11"), for messages */
    public static String claimedVersion() {
        return Presentation.installedNewest().toString();
    }
}
