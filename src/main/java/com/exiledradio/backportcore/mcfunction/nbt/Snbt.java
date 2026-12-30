package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;
import com.exiledradio.backportcore.mcfunction.Errors;

import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagLongArray;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Today's SNBT, read from a command line: everything 1.13-1.21.4 wrote, and 1.21.5's additions (true/false, hex and
 * binary numbers, underscores, {@code u}/{@code s} suffixes, hex and unicode escapes, lists of mixed types, the
 * {@code bool()} and {@code uuid()} operations). Read into 1.12.2's tags; a list of mixed types becomes a list of
 * compounds with one empty key, as today's game stores it.
 *
 * @since 1.9.0
 */
public final class Snbt {

    private Snbt() {
    }

    public static final SimpleCommandExceptionType EXPECTED_KEY = Errors.simple("Expected key");
    public static final SimpleCommandExceptionType EXPECTED_VALUE = Errors.simple("Expected value");
    public static final DynamicCommandExceptionType MIXED_ARRAY = Errors.dynamic("Can't insert %s into array");
    public static final DynamicCommandExceptionType INVALID_ARRAY = Errors.dynamic("Invalid array type '%s'");
    public static final SimpleCommandExceptionType TRAILING = Errors.simple("Unexpected trailing data");

    private static final Pattern DOUBLE_NO_SUFFIX = Pattern.compile("[-+]?(?:[0-9]+[.]|[0-9]*[.][0-9]+)(?:e[-+]?[0-9]+)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOUBLE = Pattern.compile("[-+]?(?:[0-9]+[.]?|[0-9]*[.][0-9]+)(?:e[-+]?[0-9]+)?d", Pattern.CASE_INSENSITIVE);
    private static final Pattern FLOAT = Pattern.compile("[-+]?(?:[0-9]+[.]?|[0-9]*[.][0-9]+)(?:e[-+]?[0-9]+)?f", Pattern.CASE_INSENSITIVE);
    private static final Pattern BYTE = Pattern.compile("[-+]?(?:0|[1-9][0-9]*)b", Pattern.CASE_INSENSITIVE);
    private static final Pattern LONG = Pattern.compile("[-+]?(?:0|[1-9][0-9]*)l", Pattern.CASE_INSENSITIVE);
    private static final Pattern SHORT = Pattern.compile("[-+]?(?:0|[1-9][0-9]*)s", Pattern.CASE_INSENSITIVE);
    private static final Pattern INT = Pattern.compile("[-+]?(?:0|[1-9][0-9]*)");

    /** The NBT a pack's file holds as text: as 1.12.2 reads it, else as today's game does (single quotes). Since 1.9.0. */
    public static NBTTagCompound ofPack(String text) throws NBTException {
        try {
            return JsonToNBT.getTagFromJson(text);
        } catch (NBTException old) {
            try {
                return compound(text);
            } catch (CommandSyntaxException e) {
                throw old;
            }
        }
    }

    /** Reads a whole string as one compound. */
    public static NBTTagCompound compound(String text) throws CommandSyntaxException {
        StringReader r = new StringReader(text);
        NBTTagCompound c = readCompound(r);
        r.skipWhitespace();
        if (r.canRead()) {
            throw TRAILING.createWithContext(r);
        }
        return c;
    }

    /** Reads a whole string as one value. */
    public static NBTBase value(String text) throws CommandSyntaxException {
        StringReader r = new StringReader(text);
        NBTBase v = readValue(r);
        r.skipWhitespace();
        if (r.canRead()) {
            throw TRAILING.createWithContext(r);
        }
        return v;
    }

    public static NBTTagCompound readCompound(StringReader r) throws CommandSyntaxException {
        r.skipWhitespace();
        r.expect('{');
        NBTTagCompound c = new NBTTagCompound();
        r.skipWhitespace();
        while (r.canRead() && r.peek() != '}') {
            int start = r.getCursor();
            String key = readKey(r);
            if (key.isEmpty() && start == r.getCursor()) {
                throw EXPECTED_KEY.createWithContext(r);
            }
            r.skipWhitespace();
            r.expect(':');
            c.setTag(key, readValue(r));
            if (!separator(r)) {
                break;
            }
            if (!r.canRead()) {
                throw EXPECTED_KEY.createWithContext(r);
            }
        }
        r.skipWhitespace();
        r.expect('}');
        return c;
    }

    private static boolean separator(StringReader r) {
        r.skipWhitespace();
        if (r.canRead() && r.peek() == ',') {
            r.skip();
            r.skipWhitespace();
            return true;
        }
        return false;
    }

    private static String readKey(StringReader r) throws CommandSyntaxException {
        r.skipWhitespace();
        if (!r.canRead()) {
            throw EXPECTED_KEY.createWithContext(r);
        }
        char c = r.peek();
        if (c == '"' || c == '\'') {
            r.skip();
            return quoted(r, c);
        }
        return r.readUnquotedString();
    }

    public static NBTBase readValue(StringReader r) throws CommandSyntaxException {
        r.skipWhitespace();
        if (!r.canRead()) {
            throw EXPECTED_VALUE.createWithContext(r);
        }
        char c = r.peek();
        if (c == '{') {
            return readCompound(r);
        }
        if (c == '[') {
            return readListOrArray(r);
        }
        return readPrimitive(r);
    }

    private static NBTBase readPrimitive(StringReader r) throws CommandSyntaxException {
        r.skipWhitespace();
        int start = r.getCursor();
        char c = r.peek();
        if (c == '"' || c == '\'') {
            r.skip();
            return new NBTTagString(quoted(r, c));
        }
        String s = r.readUnquotedString();
        if (s.isEmpty()) {
            r.setCursor(start);
            throw EXPECTED_VALUE.createWithContext(r);
        }
        // 1.21.5's operations: bool(x) and uuid(x).
        if (r.canRead() && r.peek() == '(' && (s.equals("bool") || s.equals("uuid"))) {
            r.skip();
            NBTBase arg = readValue(r);
            r.skipWhitespace();
            r.expect(')');
            if (s.equals("bool")) {
                if (arg instanceof NBTTagString) {
                    throw Errors.simple("Expected a number or boolean").createWithContext(r);
                }
                return new NBTTagByte((byte) (((NBTPrimitive) arg).getDouble() != 0 ? 1 : 0));
            }
            if (!(arg instanceof NBTTagString)) {
                throw Errors.simple("Expected a UUID string").createWithContext(r);
            }
            try {
                return uuidTag(UUID.fromString(((NBTTagString) arg).getString()));
            } catch (IllegalArgumentException e) {
                throw Errors.simple("Invalid UUID").createWithContext(r);
            }
        }
        return type(s);
    }

    public static NBTTagIntArray uuidTag(UUID u) {
        long most = u.getMostSignificantBits();
        long least = u.getLeastSignificantBits();
        return new NBTTagIntArray(new int[] {(int) (most >> 32), (int) most, (int) (least >> 32), (int) least});
    }

    /** What an unquoted word is: a number with its suffix, true/false, or else a string. */
    static NBTBase type(String s) {
        try {
            String n = s.replace("_", "");
            if (FLOAT.matcher(n).matches()) {
                return new NBTTagFloat(Float.parseFloat(n.substring(0, n.length() - 1)));
            }
            if (BYTE.matcher(n).matches()) {
                return new NBTTagByte(Byte.parseByte(n.substring(0, n.length() - 1)));
            }
            if (LONG.matcher(n).matches()) {
                return new NBTTagLong(Long.parseLong(n.substring(0, n.length() - 1)));
            }
            if (SHORT.matcher(n).matches()) {
                return new NBTTagShort(Short.parseShort(n.substring(0, n.length() - 1)));
            }
            if (INT.matcher(n).matches()) {
                return new NBTTagInt(Integer.parseInt(n));
            }
            if (DOUBLE.matcher(n).matches()) {
                return new NBTTagDouble(Double.parseDouble(n.substring(0, n.length() - 1)));
            }
            if (DOUBLE_NO_SUFFIX.matcher(n).matches()) {
                return new NBTTagDouble(Double.parseDouble(n));
            }
            NBTBase radix = radix(n);
            if (radix != null) {
                return radix;
            }
            if ("true".equalsIgnoreCase(s)) {
                return new NBTTagByte((byte) 1);
            }
            if ("false".equalsIgnoreCase(s)) {
                return new NBTTagByte((byte) 0);
            }
        } catch (NumberFormatException ignored) {
            // out of range: a string, as today's game reads it
        }
        return new NBTTagString(s);
    }

    /** 1.21.5's {@code 0x1F}, {@code 0b101}, with {@code s}/{@code u} signedness and a type suffix. */
    private static NBTBase radix(String s) {
        String t = s.toLowerCase(Locale.ROOT);
        boolean neg = t.startsWith("-");
        if (neg || t.startsWith("+")) {
            t = t.substring(1);
        }
        int base;
        if (t.startsWith("0x")) {
            base = 16;
        } else if (t.startsWith("0b")) {
            base = 2;
        } else {
            // decimal with a signedness suffix: 10ub, 5sb
            if (!t.matches("[0-9]+[su][bsil]?")) {
                return null;
            }
            base = 10;
        }
        String body = base == 10 ? t : t.substring(2);
        char type = 'i';
        boolean unsigned = false;
        if (body.matches(".*[bsil]$") && !(base == 16 && body.matches(".*b$") && !body.matches(".*[su]b$"))) {
            char last = body.charAt(body.length() - 1);
            if (base != 16 || last == 'l' || last == 'i' || body.length() > 1
                    && (body.charAt(body.length() - 2) == 's' || body.charAt(body.length() - 2) == 'u')) {
                type = last;
                body = body.substring(0, body.length() - 1);
            }
        }
        if (body.endsWith("u")) {
            unsigned = true;
            body = body.substring(0, body.length() - 1);
        } else if (body.endsWith("s") && base != 16) {
            body = body.substring(0, body.length() - 1);
        }
        if (body.isEmpty()) {
            return null;
        }
        long v = Long.parseUnsignedLong(body, base);
        if (neg) {
            v = -v;
        }
        switch (type) {
            case 'b':
                return new NBTTagByte((byte) v);
            case 's':
                return new NBTTagShort((short) v);
            case 'l':
                return new NBTTagLong(v);
            default:
                if (!unsigned && base == 10 && (v > Integer.MAX_VALUE || v < Integer.MIN_VALUE)) {
                    return null;
                }
                return new NBTTagInt((int) v);
        }
    }

    private static String quoted(StringReader r, char quote) throws CommandSyntaxException {
        StringBuilder b = new StringBuilder();
        boolean escaped = false;
        while (r.canRead()) {
            char c = r.read();
            if (escaped) {
                switch (c) {
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 's': b.append(' '); break;
                    case 'x': b.append((char) hex(r, 2)); break;
                    case 'u': b.append((char) hex(r, 4)); break;
                    case 'U': b.appendCodePoint(hex(r, 8)); break;
                    default: b.append(c); break;
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == quote) {
                return b.toString();
            } else {
                b.append(c);
            }
        }
        throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.readerExpectedEndOfQuote().createWithContext(r);
    }

    private static int hex(StringReader r, int digits) throws CommandSyntaxException {
        int v = 0;
        for (int i = 0; i < digits; i++) {
            if (!r.canRead()) {
                throw Errors.simple("Invalid escape").createWithContext(r);
            }
            int d = Character.digit(r.read(), 16);
            if (d < 0) {
                throw Errors.simple("Invalid escape").createWithContext(r);
            }
            v = v * 16 + d;
        }
        return v;
    }

    private static NBTBase readListOrArray(StringReader r) throws CommandSyntaxException {
        if (r.canRead(3) && !isQuote(r.peek(1)) && r.peek(2) == ';') {
            return readArray(r);
        }
        return readList(r);
    }

    private static boolean isQuote(char c) {
        return c == '"' || c == '\'';
    }

    private static NBTBase readArray(StringReader r) throws CommandSyntaxException {
        r.expect('[');
        int start = r.getCursor();
        char type = r.read();
        r.read();
        r.skipWhitespace();
        if (!r.canRead()) {
            throw EXPECTED_VALUE.createWithContext(r);
        }
        List<Long> values = new ArrayList<Long>();
        while (r.peek() != ']') {
            NBTBase v = readValue(r);
            if (!(v instanceof NBTPrimitive) || v instanceof NBTTagFloat || v instanceof NBTTagDouble) {
                throw MIXED_ARRAY.createWithContext(r, write(v));
            }
            values.add(((NBTPrimitive) v).getLong());
            if (!separator(r)) {
                break;
            }
            if (!r.canRead()) {
                throw EXPECTED_VALUE.createWithContext(r);
            }
        }
        r.skipWhitespace();
        r.expect(']');
        switch (type) {
            case 'B': {
                byte[] a = new byte[values.size()];
                for (int i = 0; i < a.length; i++) {
                    a[i] = values.get(i).byteValue();
                }
                return new NBTTagByteArray(a);
            }
            case 'I': {
                int[] a = new int[values.size()];
                for (int i = 0; i < a.length; i++) {
                    a[i] = values.get(i).intValue();
                }
                return new NBTTagIntArray(a);
            }
            case 'L': {
                long[] a = new long[values.size()];
                for (int i = 0; i < a.length; i++) {
                    a[i] = values.get(i);
                }
                return new NBTTagLongArray(a);
            }
            default:
                r.setCursor(start);
                throw INVALID_ARRAY.createWithContext(r, String.valueOf(type));
        }
    }

    private static NBTBase readList(StringReader r) throws CommandSyntaxException {
        r.expect('[');
        r.skipWhitespace();
        if (!r.canRead()) {
            throw EXPECTED_VALUE.createWithContext(r);
        }
        List<NBTBase> values = new ArrayList<NBTBase>();
        while (r.peek() != ']') {
            values.add(readValue(r));
            if (!separator(r)) {
                break;
            }
            if (!r.canRead()) {
                throw EXPECTED_VALUE.createWithContext(r);
            }
        }
        r.skipWhitespace();
        r.expect(']');
        return list(values);
    }

    /** A list of these values; mixed types are wrapped as today's game does ({@code {"": value}}). */
    public static NBTTagList list(List<NBTBase> values) {
        NBTTagList list = new NBTTagList();
        boolean mixed = false;
        for (int i = 1; i < values.size(); i++) {
            if (values.get(i).getId() != values.get(0).getId()) {
                mixed = true;
                break;
            }
        }
        for (NBTBase v : values) {
            if (mixed && !(v instanceof NBTTagCompound)) {
                NBTTagCompound wrap = new NBTTagCompound();
                wrap.setTag("", v);
                list.appendTag(wrap);
            } else {
                list.appendTag(v);
            }
        }
        return list;
    }

    /** @return a list's entry without the {@code {"": value}} a list of mixed types keeps it in */
    public static NBTBase unwrap(NBTBase entry) {
        if (entry instanceof NBTTagCompound && ((NBTTagCompound) entry).getSize() == 1 && ((NBTTagCompound) entry).hasKey("")) {
            return ((NBTTagCompound) entry).getTag("");
        }
        return entry;
    }

    // ---- writing

    private static final Pattern SIMPLE = Pattern.compile("[A-Za-z0-9._+-]+");

    /** Today's SNBT text of a tag: keys quoted only when needed, strings in double quotes unless they hold one. */
    public static String write(NBTBase tag) {
        StringBuilder b = new StringBuilder();
        write(tag, b);
        return b.toString();
    }

    private static void write(NBTBase tag, StringBuilder b) {
        if (tag instanceof NBTTagCompound) {
            NBTTagCompound c = (NBTTagCompound) tag;
            b.append('{');
            boolean first = true;
            for (String k : new TreeSet<String>(c.getKeySet())) {
                if (!first) {
                    b.append(',');
                }
                first = false;
                b.append(SIMPLE.matcher(k).matches() ? k : quote(k)).append(':');
                write(c.getTag(k), b);
            }
            b.append('}');
        } else if (tag instanceof NBTTagList) {
            NBTTagList l = (NBTTagList) tag;
            b.append('[');
            for (int i = 0; i < l.tagCount(); i++) {
                if (i > 0) {
                    b.append(',');
                }
                write(l.get(i), b);
            }
            b.append(']');
        } else if (tag instanceof NBTTagString) {
            b.append(quote(((NBTTagString) tag).getString()));
        } else if (tag instanceof NBTTagByteArray) {
            b.append("[B;");
            byte[] a = ((NBTTagByteArray) tag).getByteArray();
            for (int i = 0; i < a.length; i++) {
                b.append(i > 0 ? "," : "").append(a[i]).append('B');
            }
            b.append(']');
        } else if (tag instanceof NBTTagIntArray) {
            b.append("[I;");
            int[] a = ((NBTTagIntArray) tag).getIntArray();
            for (int i = 0; i < a.length; i++) {
                b.append(i > 0 ? "," : "").append(a[i]);
            }
            b.append(']');
        } else {
            // 1.12.2's own text of numbers is today's (1b, 2s, 3L, 1.0f, 2.0d), and of long arrays ([L;1L]).
            b.append(tag.toString());
        }
    }

    public static String quote(String s) {
        char q = s.indexOf('"') >= 0 && s.indexOf('\'') < 0 ? '\'' : '"';
        StringBuilder b = new StringBuilder().append(q);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == q) {
                b.append('\\');
            }
            b.append(c);
        }
        return b.append(q).toString();
    }
}
