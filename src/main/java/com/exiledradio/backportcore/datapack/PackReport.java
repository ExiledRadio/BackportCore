package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;

import net.minecraftforge.fml.common.Loader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What Core does with every file of every pack: read, not read yet (and in which phase of the data-pack plan it will
 * be), hidden by a higher pack's filter, in an overlay for another version, or not data at all. {@code /datapack
 * report} prints the summary and writes the whole of it to {@code <game>/backportcore/datapack-report.txt}.
 *
 * @since 1.8.0
 */
public final class PackReport {

    public enum Status {
        READ("read"),
        NOT_YET("not read yet"),
        HIDDEN("hidden by a filter"),
        OTHER_VERSION("overlay for another version"),
        OFF("pack is off"),
        NOT_DATA("not data");

        public final String text;

        Status(String text) {
            this.text = text;
        }
    }

    /** One file of a pack. */
    public static final class Line {
        public final String path;
        public final Status status;
        public final String note;

        Line(String path, Status status, String note) {
            this.path = path;
            this.status = status;
            this.note = note;
        }
    }

    /** One pack: its notes (format, overlays, problems) and its files. */
    public static final class Entry {
        public final PackRepository.Pack pack;
        public final List<String> notes = new ArrayList<String>();
        public final List<Line> lines = new ArrayList<Line>();

        Entry(PackRepository.Pack pack) {
            this.pack = pack;
        }

        public Map<Status, Integer> counts() {
            Map<Status, Integer> out = new EnumMap<Status, Integer>(Status.class);
            for (Line l : this.lines) {
                Integer n = out.get(l.status);
                out.put(l.status, n == null ? 1 : n + 1);
            }
            return out;
        }

        /** @return how many files of each status, for one line: {@code 12 read, 30 not read yet} */
        public String countText() {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<Status, Integer> e : counts().entrySet()) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(e.getValue()).append(' ').append(e.getKey().text);
            }
            return sb.length() == 0 ? "no files" : sb.toString();
        }

        /** @return the reasons files are not read yet, most files first: {@code loot tables (phase 2) x40} */
        public List<String> notYetReasons() {
            Map<String, Integer> by = new LinkedHashMap<String, Integer>();
            for (Line l : this.lines) {
                if (l.status == Status.NOT_YET) {
                    Integer n = by.get(l.note);
                    by.put(l.note, n == null ? 1 : n + 1);
                }
            }
            List<Map.Entry<String, Integer>> sorted = new ArrayList<Map.Entry<String, Integer>>(by.entrySet());
            sorted.sort((a, b) -> b.getValue() - a.getValue());
            List<String> out = new ArrayList<String>();
            for (Map.Entry<String, Integer> e : sorted) {
                out.add(e.getKey() + ": " + e.getValue());
            }
            return out;
        }
    }

    public final List<Entry> entries;
    public final PackFormat claimed;

    private PackReport(List<Entry> entries, PackFormat claimed) {
        this.entries = entries;
        this.claimed = claimed;
    }

    /** @return the report on these packs, lowest first (a higher pack's filter hides lower packs' files) */
    public static PackReport of(List<PackRepository.Pack> packs) {
        PackFormat claimed = PackFormats.claimed();
        List<Entry> entries = new ArrayList<Entry>();
        for (int i = 0; i < packs.size(); i++) {
            PackRepository.Pack p = packs.get(i);
            Entry e = new Entry(p);
            notes(e, claimed);
            List<String> on = new ArrayList<String>();
            for (PackMeta.Overlay o : p.overlays()) {
                on.add(o.directory + "/");
            }
            List<String> all = new ArrayList<String>();
            for (PackMeta.Overlay o : p.meta.overlays) {
                all.add(o.directory + "/");
            }
            for (String path : p.files()) {
                if (path.equals("pack.mcmeta") || path.equals("pack.png")) {
                    continue;
                }
                String inner = path;
                String overlay = null;
                for (String dir : all) {
                    if (path.startsWith(dir)) {
                        overlay = dir;
                        inner = path.substring(dir.length());
                    }
                }
                Line line;
                if (!p.enabled()) {
                    line = new Line(path, Status.OFF, "");
                } else if (overlay != null && !on.contains(overlay)) {
                    line = new Line(path, Status.OTHER_VERSION, "Core claims format " + claimed);
                } else if (hidden(packs, i, inner)) {
                    line = new Line(path, Status.HIDDEN, "");
                } else {
                    line = classify(p, inner);
                }
                e.lines.add(line);
            }
            entries.add(e);
        }
        return new PackReport(entries, claimed);
    }

    private static void notes(Entry e, PackFormat claimed) {
        PackRepository.Pack p = e.pack;
        if (p.metaProblem != null) {
            e.notes.add("pack.mcmeta does not read: " + p.metaProblem);
        } else if (!p.hasMeta && p.source != PackRepository.Source.MOD) {
            e.notes.add("no pack.mcmeta");
        }
        if (!p.meta.unknown.isEmpty()) {
            e.notes.add("pack.mcmeta fields Core does not know: " + p.meta.unknown);
        }
        PackFormat base = p.baseFormat();
        e.notes.add("format " + base + " (" + PackFormats.version(base) + ")" + (p.formatGuessed() ? ", guessed from its folders" : ""));
        if (base.isAfter(PackFormats.newest())) {
            e.notes.add("format " + base + " is newer than Core's " + PackFormats.newest() + ": read as " + PackFormats.version(PackFormats.newest()));
        }
        if (!p.meta.overlays.isEmpty()) {
            List<String> on = new ArrayList<String>();
            for (PackMeta.Overlay o : p.overlays()) {
                on.add(o.toString());
            }
            e.notes.add("overlays " + p.meta.overlays + "; applied at format " + claimed + ": " + (on.isEmpty() ? "none" : on));
        }
        if (!p.meta.filters.isEmpty()) {
            e.notes.add("filter hides lower packs' files: " + p.meta.filters);
        }
        if (p.source == PackRepository.Source.WORLD && !p.file.isDirectory()) {
            e.notes.add("a zipped world pack that could not be unpacked (see the log): it is not read");
        }
    }

    private static boolean hidden(List<PackRepository.Pack> packs, int index, String path) {
        for (int j = index + 1; j < packs.size(); j++) {
            PackRepository.Pack above = packs.get(j);
            if (!above.enabled()) {
                continue;
            }
            for (PackMeta.Filter f : above.meta.filters) {
                if (f.matchesDataPath(path)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** What Core does with a file today, by its folder. */
    static Line classify(PackRepository.Pack p, String path) {
        if (!path.startsWith("data/")) {
            return new Line(path, Status.NOT_DATA, path.startsWith("assets/") ? "resource pack files" : "");
        }
        int slash = path.indexOf('/', 5);
        if (slash < 0) {
            return new Line(path, Status.NOT_DATA, "");
        }
        String rest = path.substring(slash + 1);
        boolean world = p.source == PackRepository.Source.WORLD;
        String reader = world ? worldReader(rest, p.file.isDirectory()) : reader(rest);
        if (reader != null) {
            return new Line(path, Status.READ, reader);
        }
        return new Line(path, Status.NOT_YET, phase(rest));
    }

    /** @return what reads a file of a mod jar or drop-in pack today, or null */
    private static String reader(String rest) {
        String registry = com.exiledradio.backportcore.datapack.registry.DataRegistries.reader(rest, false);
        if (registry != null) {
            return registry;
        }
        if (rest.startsWith("worldgen/structure/") || rest.startsWith("worldgen/structure_set/")
                || rest.startsWith("worldgen/template_pool/") || rest.startsWith("worldgen/processor_list/")) {
            return "jigsaw structures";
        }
        if ((rest.startsWith("structure/") || rest.startsWith("structures/")) && rest.endsWith(".nbt")) {
            return "structure templates";
        }
        for (String t : new String[] {"tags/block/", "tags/blocks/", "tags/item/", "tags/items/", "tags/entity_type/",
                "tags/entity_types/", "tags/fluid/", "tags/fluids/", "tags/worldgen/biome/", "tags/worldgen/structure/"}) {
            if (rest.startsWith(t)) {
                return "tags";
            }
        }
        if (rest.startsWith("loot_modifiers/")) {
            return "loot modifiers";
        }
        if (rest.startsWith("loot_table/") || rest.startsWith("loot_tables/")) {
            return "loot tables";
        }
        if (rest.startsWith("recipe/") || rest.startsWith("recipes/")) {
            return "recipes";
        }
        if (rest.startsWith("enchantment/") || rest.startsWith("tags/enchantment/")) {
            return "enchantments";
        }
        String ours = ours(rest);
        if (ours != null) {
            return ours;
        }
        String worlds = worlds(rest);
        return worlds != null ? worlds : phase4(rest);
    }

    /** @return true for a file a drop-in pack's reader takes and a world's has none for (see {@link StartupOnly}) */
    static boolean startupOnly(String rest) {
        return reader(rest) != null && worldReader(rest, true) == null;
    }

    private static final List<String> WORLD_FOLDERS = java.util.Arrays.asList("biome", "noise_settings", "noise", "density_function", "material_rule",
            "material_condition", "carver", "configured_carver", "feature", "configured_feature", "placed_feature", "block_state_provider",
            "multi_noise_biome_source_parameter_list", "world_preset", "flat_level_generator_preset");

    /** @return the reader of dimensions, biomes, terrain and features (1.9.0), or null */
    @javax.annotation.Nullable
    private static String worlds(String rest) {
        if (!com.exiledradio.backportcore.CoreConfig.dataPacks.worldGeneration) {
            return null;
        }
        String at = rest.startsWith("tags/worldgen/") ? rest.substring(14) : rest.startsWith("worldgen/") ? rest.substring(9) : null;
        if (rest.startsWith("dimension/") || rest.startsWith("dimension_type/")
                || at != null && at.indexOf('/') > 0 && WORLD_FOLDERS.contains(at.substring(0, at.indexOf('/')))) {
            return "world generation (dimensions made while the pack is on)";
        }
        return null;
    }

    /** @return the reader of Phase 4's files (advancements, predicates, item modifiers), or null */
    @javax.annotation.Nullable
    private static String phase4(String rest) {
        if (rest.startsWith("advancement/") || rest.startsWith("advancements/")) {
            return "advancements";
        }
        if (rest.startsWith("predicate/") || rest.startsWith("predicates/")) {
            return "predicates";
        }
        if (rest.startsWith("item_modifier/") || rest.startsWith("item_modifiers/")) {
            return "item modifiers";
        }
        if (com.exiledradio.backportcore.CoreConfig.dataPacks.functions && (rest.startsWith("function/") || rest.startsWith("functions/")
                || rest.startsWith("tags/function/") || rest.startsWith("tags/functions/"))) {
            return "functions";
        }
        if (rest.startsWith("dialog/") || rest.startsWith("tags/dialog/")) {
            return "dialogs";
        }
        return null;
    }

    /** @return the reader of Core's own file and of the files a backport reads through Core ({@link PackFiles}), or null */
    @javax.annotation.Nullable
    private static String ours(String rest) {
        if (rest.equals("backportcore/removed_recipes.json")) {
            return "removed recipes";
        }
        if (rest.startsWith("trial_spawner/") && Loader.isModLoaded(TRIALS)) {
            return "trial spawners (Tricky Trials Backport)";
        }
        return null;
    }

    private static final String TRIALS = "trickytrialsbackport";

    /** @return true for a tag file of a registry {@link com.exiledradio.backportcore.tag.WorldTags} reads */
    private static boolean worldTag(String rest) {
        for (com.exiledradio.backportcore.tag.TagRegistry r : com.exiledradio.backportcore.tag.TagRegistry.values()) {
            for (String f : r.folders()) {
                if (rest.startsWith("tags/" + f + "/")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** @return what reads a world pack's file today (the jigsaw block's pools and templates), or null */
    private static String worldReader(String rest, boolean folder) {
        String registry = folder ? com.exiledradio.backportcore.datapack.registry.DataRegistries.reader(rest, true) : null;
        if (registry != null) {
            return registry;
        }
        if (rest.startsWith("loot_table/") || rest.startsWith("loot_tables/")) {
            return "loot tables";
        }
        String worlds = worlds(rest);
        if (worlds != null && !worldTag(rest)) {
            return worlds;
        }
        if (!folder) {
            return null;
        }
        String four = phase4(rest);
        if (four != null) {
            return four;
        }
        String ours = ours(rest);
        if (ours != null) {
            return ours;
        }
        if (rest.startsWith("recipe/") || rest.startsWith("recipes/")) {
            // Phase 9: WorldRecipes, when the world loads and on /reload.
            return "recipes (when the world loads)";
        }
        if (worldTag(rest)) {
            return "tags (when the world loads)";
        }
        if (rest.startsWith("tags/worldgen/structure/")) {
            return "tags (when the world opens)"; // structure.DataTags reads the world's files too
        }
        if (rest.startsWith("enchantment/")) {
            // 1.9.0: values at once; a new enchantment is registered as the world opens.
            return "enchantments (new ones when the world opens)";
        }
        if (rest.startsWith("loot_modifiers/")) {
            return "loot modifiers (when the world loads)";
        }
        if (rest.startsWith("worldgen/structure/") || rest.startsWith("worldgen/structure_set/")
                || rest.startsWith("worldgen/template_pool/") || rest.startsWith("worldgen/processor_list/")) {
            // 1.9.0: DataStructures.loadForWorld.
            return "jigsaw structures (when the world opens)";
        }
        if ((rest.startsWith("structure/") || rest.startsWith("structures/")) && rest.endsWith(".nbt")) {
            return "structure templates (when the world opens)";
        }
        return null;
    }

    /** @return the plan's phase for a file type Core does not read yet */
    private static String phase(String rest) {
        String top = rest.indexOf('/') < 0 ? rest : rest.substring(0, rest.indexOf('/'));
        switch (top) {
            case "recipe":
            case "recipes":
                return "a world pack's recipes (phase 9)";
            case "advancement":
            case "advancements":
                return "advancements (phase 4)";
            case "predicate":
            case "predicates":
            case "item_modifier":
            case "item_modifiers":
                return "predicates and item modifiers (phase 4)";
            case "function":
            case "functions":
                return "functions (phase 7)";
            case "tags":
                return rest.startsWith("tags/function") ? "functions (phase 7)" : "tags of this registry (phase 1)";
            case "worldgen":
                return "world generation (off: dataPacks.worldGeneration)";
            case "structure":
            case "structures":
                return "structure templates (phase W1)";
            case "enchantment":
            case "enchantment_provider":
                return "enchantments (phase 6b)";
            case "trial_spawner":
                return "trial spawners (need Tricky Trials Backport)";
            case "dimension":
            case "dimension_type":
                return "dimensions (off: dataPacks.worldGeneration)";
            default:
                return "data-driven registry " + top + " (phase 6)";
        }
    }

    // ---- writing

    /** @return the whole report as text */
    public String text() {
        StringBuilder sb = new StringBuilder();
        sb.append("Backport Core data pack report\n");
        sb.append("Core claims format ").append(this.claimed).append(" (newest installed backport: ")
                .append(PackFormats.claimedVersion()).append("); newest known format ").append(PackFormats.newest()).append("\n\n");
        for (Entry e : this.entries) {
            sb.append("== ").append(e.pack.id).append(e.pack.enabled() ? "" : " (off)").append(" - ").append(e.pack.file).append('\n');
            for (String n : e.notes) {
                sb.append("   ").append(n).append('\n');
            }
            sb.append("   ").append(e.countText()).append('\n');
            Map<String, Line> sorted = new TreeMap<String, Line>();
            for (Line l : e.lines) {
                sorted.put(l.path, l);
            }
            for (Line l : sorted.values()) {
                sb.append("   ").append(l.status.text).append(": ").append(l.path);
                if (!l.note.isEmpty()) {
                    sb.append(" (").append(l.note).append(')');
                }
                sb.append('\n');
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /** @return {@code <game>/backportcore/datapack-report.txt}, written; null if it could not be */
    public File write() {
        File file = new File(Loader.instance().getConfigDir().getParentFile(), "backportcore/datapack-report.txt");
        File dir = file.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            BackportCore.LOGGER.error("Could not make {}.", dir);
            return null;
        }
        try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            w.write(text());
        } catch (IOException e) {
            BackportCore.LOGGER.error("Could not write {}.", file, e);
            return null;
        }
        return file;
    }

    /** @return the entry of one pack, or null */
    public Entry entry(PackRepository.Pack pack) {
        for (Entry e : this.entries) {
            if (e.pack == pack) {
                return e;
            }
        }
        return null;
    }

    /** @return the entries, unmodifiable */
    public List<Entry> entries() {
        return Collections.unmodifiableList(this.entries);
    }
}
