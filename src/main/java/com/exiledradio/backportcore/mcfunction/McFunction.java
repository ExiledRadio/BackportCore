package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.brigadier.ParseResults;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One {@code .mcfunction} file, parsed once when packs load, as today's game does: a line that does not parse makes the
 * whole function fail to load. Macro lines ({@code $say $(name)}, 1.20.2) are parsed when the function runs, with
 * the arguments it is given.
 *
 * @since 1.9.0
 */
public final class McFunction {

    /** A line: parsed now, or a macro line parsed when called. */
    static final class Line {
        @Nullable
        final ParseResults<Source> parsed;
        /** For a macro line: the text pieces between {@code $(name)}s and the names. */
        @Nullable
        final List<String> pieces;
        @Nullable
        final List<String> keys;
        final int number;

        Line(ParseResults<Source> parsed, int number) {
            this.parsed = parsed;
            this.pieces = null;
            this.keys = null;
            this.number = number;
        }

        Line(List<String> pieces, List<String> keys, int number) {
            this.parsed = null;
            this.pieces = pieces;
            this.keys = keys;
            this.number = number;
        }

        String fill(NBTTagCompound args) {
            StringBuilder b = new StringBuilder(pieces.get(0));
            for (int i = 0; i < keys.size(); i++) {
                b.append(macroText(args.getTag(keys.get(i)))).append(pieces.get(i + 1));
            }
            return b.toString();
        }
    }

    public final ResourceLocation id;
    final List<Line> lines;
    /** Every {@code $(name)} the function's macro lines use; empty for a plain function. */
    final Set<String> macroKeys;
    /** Macro functions keep their last few argument sets parsed. */
    final Map<String, List<ParseResults<Source>>> macroCache = new LinkedHashMap<String, List<ParseResults<Source>>>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<ParseResults<Source>>> e) {
            return size() > 8;
        }
    };

    McFunction(ResourceLocation id, List<Line> lines, Set<String> macroKeys) {
        this.id = id;
        this.lines = lines;
        this.macroKeys = macroKeys;
    }

    public boolean isMacro() {
        return !macroKeys.isEmpty();
    }

    public int size() {
        return lines.size();
    }

    /** A function that does nothing: what a tag names that is not there. */
    static McFunction empty(ResourceLocation id) {
        return new McFunction(id, Collections.<Line>emptyList(), Collections.<String>emptySet());
    }

    /**
     * Parses a function's text as today's game does: {@code #} comments and blank lines skipped, a line ending in
     * {@code \} joined to the next (1.20.2), {@code $} lines kept as macros.
     *
     * @throws IllegalArgumentException with a message naming the line, when a line does not parse
     */
    static McFunction parse(ResourceLocation id, List<String> raw, Engine engine) {
        List<Line> lines = new ArrayList<Line>();
        Set<String> keys = new LinkedHashSet<String>();
        Source compile = engine.compileSource();
        for (int i = 0; i < raw.size(); i++) {
            int number = i + 1;
            String line = raw.get(i).trim();
            // 1.20.2: a backslash at the end continues the command on the next line.
            while (line.endsWith("\\") && i + 1 < raw.size()) {
                i++;
                line = line.substring(0, line.length() - 1) + raw.get(i).trim();
            }
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("/")) {
                if (line.length() > 1 && line.charAt(1) == '/') {
                    throw new IllegalArgumentException("Unknown or invalid command '" + line + "' on line " + number
                            + " (if you intended to make a comment, use '#' not '//')");
                }
                throw new IllegalArgumentException("Unknown or invalid command '" + line + "' on line " + number
                        + " (did you mean '" + line.substring(1) + "'? Do not use a preceding forwards slash.)");
            }
            if (line.startsWith("$")) {
                List<String> pieces = new ArrayList<String>();
                List<String> names = new ArrayList<String>();
                String body = line.substring(1);
                int at = 0;
                while (true) {
                    int open = body.indexOf("$(", at);
                    if (open < 0) {
                        pieces.add(body.substring(at));
                        break;
                    }
                    int close = body.indexOf(')', open + 2);
                    if (close < 0) {
                        throw new IllegalArgumentException("Unterminated macro variable on line " + number);
                    }
                    String name = body.substring(open + 2, close);
                    if (name.isEmpty() || !name.matches("[A-Za-z0-9_]+")) {
                        throw new IllegalArgumentException("Invalid macro variable name '" + name + "' on line " + number);
                    }
                    pieces.add(body.substring(at, open));
                    names.add(name);
                    at = close + 1;
                }
                if (names.isEmpty()) {
                    throw new IllegalArgumentException("Line " + number + " is a macro line but has no macro variables");
                }
                keys.addAll(names);
                lines.add(new Line(pieces, names, number));
                continue;
            }
            StringReader reader = new StringReader(line);
            ParseResults<Source> parsed = engine.dispatcher().parse(reader, compile);
            try {
                Engine.validate(parsed);
            } catch (CommandSyntaxException e) {
                throw new IllegalArgumentException("Whilst parsing command on line " + number + ": " + e.getMessage());
            }
            lines.add(new Line(parsed, number));
        }
        return new McFunction(id, lines, keys);
    }

    /** Today's macro text for an argument: strings bare, whole numbers bare, decimals without a suffix. */
    static String macroText(NBTBase tag) {
        if (tag instanceof NBTTagString) {
            return ((NBTTagString) tag).getString();
        }
        if (tag instanceof NBTTagFloat || tag instanceof NBTTagDouble) {
            double d = ((NBTPrimitive) tag).getDouble();
            BigDecimal big = new BigDecimal(tag instanceof NBTTagFloat ? Float.toString(((NBTPrimitive) tag).getFloat()) : Double.toString(d));
            return big.stripTrailingZeros().toPlainString();
        }
        if (tag instanceof NBTPrimitive) {
            return Long.toString(((NBTPrimitive) tag).getLong());
        }
        return Snbt.write(tag);
    }
}
