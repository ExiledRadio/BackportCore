package com.exiledradio.backportcore.catalog;

import com.exiledradio.backportcore.presentation.GameVersion;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * One block or item of the {@link Catalog}. Physical columns are 26.x's (the newest version the catalog was built
 * from); {@code "-"} where the catalog has no value (an item's shape, a block 26.x no longer has).
 *
 * @since 1.8.0
 */
public final class Entry {

    public enum Kind {
        BLOCK, ITEM
    }

    public final Kind kind;
    public final String id;
    private final String[] f;

    Entry(Kind kind, String[] fields) {
        this.kind = kind;
        this.id = fields[0];
        this.f = fields;
    }

    private String col(int block, int item) {
        int i = this.kind == Kind.BLOCK ? block : item;
        return i >= 0 && i < this.f.length ? this.f[i] : "-";
    }

    /** @return the first release the catalog has it in ({@code "1.13"} for anything from 1.13 or before) */
    public GameVersion first() {
        return GameVersion.parse(col(1, 1));
    }

    /** @return the last release that has it, or null when today's still does */
    @Nullable
    public GameVersion last() {
        String l = col(2, 2);
        return l.equals("-") ? null : GameVersion.parse(l);
    }

    /** @return true when the release has it */
    public boolean in(GameVersion version) {
        GameVersion last = last();
        return version.isAtLeast(first()) && (last == null || last.isAtLeast(version));
    }

    /** @return the block's class in 26.x ({@code "StairBlock"}), or "-" */
    public String blockClass() {
        return col(3, -1);
    }

    /** @return the shape family Core knows ({@code "stairs"}, {@code "cube"}, ...), or "-" */
    public String shape() {
        return col(4, -1);
    }

    public String hardness() {
        return col(5, -1);
    }

    public String resistance() {
        return col(6, -1);
    }

    /** @return today's sound type ({@code "CHERRY_WOOD"}), or "-" */
    public String sound() {
        return col(7, -1);
    }

    public String light() {
        return col(8, -1);
    }

    /** @return today's map color name, or "-" */
    public String mapColor() {
        return col(9, -1);
    }

    /** @return the tool that mines it fastest ({@code "pickaxe"}), or "-" */
    public String tool() {
        return col(10, -1);
    }

    /** @return the harvest level (0 any, 1 stone, 2 iron, 3 diamond), or "-" */
    public String level() {
        return col(11, -1);
    }

    public boolean needsTool() {
        return col(12, -1).equals("yes");
    }

    /** @return the family mod that owns it, {@code "minecraft"} for 1.12.2's own, or "-" for nobody */
    public String owner() {
        return col(13, 4);
    }

    /** @return true when Core supplies the block itself ({@code supplied/blocks.txt}) */
    public boolean supplied() {
        return col(14, -1).equals("yes");
    }

    /**
     * @return the 1.12.2 equivalent: a block's 1.12.2 state ({@code "minecraft:stone[variant=granite]"}) for its 1.13
     *         default state, an item's {@code "minecraft:planks@4"}; "-" for none
     */
    public String legacy() {
        return col(15, 5);
    }

    /** @return true for an item that places a block of the same id */
    public boolean isBlockItem() {
        return this.kind == Kind.ITEM && col(-1, 3).equals("yes");
    }

    /** @return the block's default state at the newest release that has it ({@code facing=north,half=bottom}), or "-" */
    public String defaultState() {
        return col(16, -1);
    }

    /** @return each state property and its values, at the newest release that has the block */
    public Map<String, List<String>> properties() {
        String p = col(17, -1);
        if (p.equals("-")) {
            return Collections.emptyMap();
        }
        Map<String, List<String>> out = new LinkedHashMap<String, List<String>>();
        for (String part : p.split(";")) {
            int eq = part.indexOf('=');
            out.put(part.substring(0, eq), Arrays.asList(part.substring(eq + 1).split("\\|")));
        }
        return out;
    }

    /** @return the vanilla tags it is in at the newest release ({@code minecraft:logs}), nested tags followed */
    public Set<String> tags() {
        return tagsAt(Catalog.versions().get(Catalog.versions().size() - 1));
    }

    /** @return the vanilla tags it is in at one release */
    public Set<String> tagsAt(Catalog.Version at) {
        String reg = this.kind == Kind.BLOCK ? "block" : "item";
        Set<String> out = new TreeSet<String>();
        for (String tag : Catalog.tagIds(reg, at)) {
            if (Catalog.tagMembers(reg, tag, at).contains(this.id)) {
                out.add(tag);
            }
        }
        return out;
    }

    /** @return the row as the catalog file has it, tab-separated */
    public String row() {
        return String.join("\t", this.f);
    }

    @Override
    public String toString() {
        return this.kind.name().toLowerCase(Locale.ROOT) + " " + this.id;
    }
}
