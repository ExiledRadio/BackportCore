package com.exiledradio.backportcore.client.modernpacks;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;

/**
 * The generated tables a modern pack is read through, from {@code tools/textures/pack_names.py}:
 * {@code structure/texture_names.txt} (every 1.12.2 texture by the names later release lines gave it, and whether that
 * line's file fits 1.12.2's models), {@code structure/texture_layouts.txt} (textures a later line re-laid-out, rebuilt
 * from its files) and {@code structure/sound_names.txt} (renamed sound events, today's -> 1.12.2's).
 */
public final class PackNames {

    /** A name a release line gave a 1.12.2 texture, with one mark per line: + fits, - does not, . absent. */
    static final class Name {
        final String name;
        final String marks;

        Name(String name, String marks) {
            this.name = name;
            this.marks = marks;
        }

        /** @return whether a pack made for line {@code line} (an index into the table's lines) may serve this file */
        boolean fits(int line) {
            int at = Math.min(Math.max(line, 0), marks.length() - 1);
            char c = marks.charAt(at);
            // A line that does not use the name: the nearest line that does, older first, decides.
            for (int d = 1; c == '.' && d < marks.length(); d++) {
                if (at - d >= 0 && marks.charAt(at - d) != '.') {
                    c = marks.charAt(at - d);
                } else if (at + d < marks.length() && marks.charAt(at + d) != '.') {
                    c = marks.charAt(at + d);
                }
            }
            return c == '+';
        }
    }

    /** A texture a later line re-laid-out, rebuilt in 1.12.2's layout from the pack's files (texture_layouts.txt). */
    static final class Layout {
        final int width;
        final int height;
        /** the first pack format laid out the new way */
        final int format;
        /** the width of the sources at 16x: a pack's own size over it is the scale */
        final int sourceWidth;
        /** drawn over the packs below, with the copies the pack has (a sheet split into sprites), not from scratch */
        final boolean below;
        /** the 1.12.2 texture it rebuilds */
        final String name;
        final List<Copy> copies = new ArrayList<>();

        Layout(String name, int width, int height, int format, int sourceWidth, boolean below) {
            this.name = name;
            this.below = below;
            this.width = width;
            this.height = height;
            this.format = format;
            this.sourceWidth = sourceWidth;
        }
    }

    /** One rectangle of a source texture, flipped, copied into the rebuilt texture; at 16x. */
    static final class Copy {
        /** the source's names, newest last: the first the pack has is read */
        final String[] sources;
        /** the source's own width at 16x, or 0: the layout's */
        final int sourceWidth;
        final int x, y, w, h, dx, dy;
        final boolean flipH, flipV;

        Copy(String spec) {
            // source:x,y,w,h:flip>dx,dy
            int c1 = spec.indexOf(':'), c2 = spec.indexOf(':', c1 + 1), gt = spec.indexOf('>');
            String src = spec.substring(0, c1);
            int at = src.indexOf('@');
            sourceWidth = at < 0 ? 0 : Integer.parseInt(src.substring(at + 1));
            sources = (at < 0 ? src : src.substring(0, at)).split("\\|");
            String[] r = spec.substring(c1 + 1, c2).split(",");
            x = Integer.parseInt(r[0]);
            y = Integer.parseInt(r[1]);
            w = Integer.parseInt(r[2]);
            h = Integer.parseInt(r[3]);
            String flip = spec.substring(c2 + 1, gt);
            flipH = flip.contains("h");
            flipV = flip.contains("v");
            String[] d = spec.substring(gt + 1).split(",");
            dx = Integer.parseInt(d[0]);
            dy = Integer.parseInt(d[1]);
        }
    }

    private static final Map<String, Layout> LAYOUTS = new HashMap<>();
    /** pattern mask folders (as {@code entity/banner/}) and the first line whose masks keep the opacity in alpha */
    private static final Map<String, Integer> MASKS = new HashMap<>();
    private static final Map<String, List<Name>> TEXTURES = new HashMap<>();
    /** A later name -> the 1.12.2 textures it serves, each with the later name's marks. */
    private static final Map<String, List<Name>> LEGACY = new HashMap<>();
    private static final Map<String, String> SOUNDS = new HashMap<>();
    /** The newest pack format of each release line in the texture table, in its order. */
    private static int[] lineFormats = new int[0];
    private static String[] lineNames = new String[0];
    private static boolean loaded;

    private PackNames() {
    }

    private static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        read("texture_names.txt", line -> {
            String[] parts = line.split(" ");
            if (parts[0].equals("lines")) {
                lineFormats = new int[parts.length - 1];
                lineNames = new String[parts.length - 1];
                for (int i = 1; i < parts.length; i++) {
                    int colon = parts[i].indexOf(':');
                    lineNames[i - 1] = parts[i].substring(0, colon);
                    lineFormats[i - 1] = Integer.parseInt(parts[i].substring(colon + 1));
                }
                return;
            }
            List<Name> names = new ArrayList<>(parts.length - 1);
            for (int i = 1; i < parts.length; i++) {
                int bar = parts[i].indexOf('|');
                names.add(new Name(parts[i].substring(0, bar), parts[i].substring(bar + 1)));
            }
            TEXTURES.put(parts[0], names);
            for (Name n : names) {
                LEGACY.computeIfAbsent(n.name, k -> new ArrayList<>()).add(new Name(parts[0], n.marks));
            }
        });
        read("texture_layouts.txt", line -> {
            String[] parts = line.split(" ");
            if (parts[0].equals("mask")) {
                MASKS.put(parts[1], lineIndex(parts[2]));
                return;
            }
            Layout l = new Layout(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]), Integer.parseInt(parts[4]),
                    parts[5].equals("b"));
            for (int i = 6; i < parts.length; i++) {
                l.copies.add(new Copy(parts[i]));
            }
            LAYOUTS.put(parts[0], l);
        });
        read("sound_names.txt", line -> {
            int space = line.indexOf(' ');
            SOUNDS.put(line.substring(0, space), line.substring(space + 1));
        });
    }

    private interface LineReader {
        void accept(String line);
    }

    private static void read(String file, LineReader reader) {
        String path = "/assets/" + BackportCore.MOD_ID + "/structure/" + file;
        try (InputStream in = PackNames.class.getResourceAsStream(path)) {
            if (in == null) {
                BackportCore.LOGGER.error("Modern resource packs: {} is missing from the jar.", path);
                return;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) {
                    reader.accept(line);
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Modern resource packs: could not read {}.", path, e);
        }
    }

    /** @return the later names of 1.12.2 texture {@code name} (as {@code blocks/stone}), newest first; null if none */
    @Nullable
    static List<Name> texture(String name) {
        load();
        List<Name> names = TEXTURES.get(name);
        return names == null ? null : Collections.unmodifiableList(names);
    }

    /**
     * @return 1.12.2's name for a later version's texture {@code name} (as {@code block/oak_leaves}) when a pack made
     *         for line {@code line} may serve it under that name, else null
     */
    @Nullable
    static String legacyTexture(String name, int line) {
        load();
        List<Name> names = LEGACY.get(name);
        if (names != null) {
            for (Name n : names) {
                if (n.fits(line)) {
                    return n.name;
                }
            }
        }
        return null;
    }

    private static int lineIndex(String name) {
        for (int i = 0; i < lineNames.length; i++) {
            if (lineNames[i].equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("unknown release line " + name);
    }

    /** @return how 1.12.2 texture {@code name} is rebuilt from a later line's files, or null */
    @Nullable
    static Layout layout(String name) {
        load();
        return LAYOUTS.get(name);
    }

    /** @return the first line whose pattern mask {@code name} keeps its opacity in alpha, or -1 if it is no mask */
    static int maskLine(String name) {
        load();
        for (Map.Entry<String, Integer> e : MASKS.entrySet()) {
            if (name.startsWith(e.getKey())) {
                return e.getValue();
            }
        }
        return -1;
    }

    /**
     * @param known whether this game has a sound event
     * @return {@code id} when the game has it or no older name of it, else 1.12.2's event ({@code block.note_block.pling}
     *         is {@code block.note.pling}, {@code music_disc.cat} is {@code record.cat}). Since 1.9.5.
     */
    public static net.minecraft.util.ResourceLocation oldSound(net.minecraft.util.ResourceLocation id,
            java.util.function.Predicate<net.minecraft.util.ResourceLocation> known) {
        if (!"minecraft".equals(id.getNamespace()) || known.test(id)) {
            return id;
        }
        net.minecraft.util.ResourceLocation old = new net.minecraft.util.ResourceLocation("minecraft", sound(id.getPath()));
        return known.test(old) ? old : id;
    }

    /** @return 1.12.2's name of a sound event a later version renamed, or the name itself */
    static String sound(String name) {
        load();
        String old = SOUNDS.get(name);
        return old == null ? name : old;
    }

    /** @return the release line (an index into the texture table's lines) a pack of this format was made for */
    static int line(int format) {
        load();
        for (int i = 0; i < lineFormats.length; i++) {
            if (format <= lineFormats[i]) {
                return i;
            }
        }
        return lineFormats.length - 1;
    }

    static String lineName(int line) {
        load();
        return line >= 0 && line < lineNames.length ? lineNames[line] : "?";
    }
}
