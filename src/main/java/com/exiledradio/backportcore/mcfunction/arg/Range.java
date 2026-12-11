package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;

import javax.annotation.Nullable;

/**
 * Today's ranges ({@code 1..5}, {@code ..3}, {@code 2..}, {@code 4}): {@code int_range} and {@code float_range}.
 *
 * @since 1.9.0
 */
public final class Range {

    public static final Range ANY = new Range(null, null);

    @Nullable
    public final Double min;
    @Nullable
    public final Double max;

    public Range(@Nullable Double min, @Nullable Double max) {
        this.min = min;
        this.max = max;
    }

    public boolean any() {
        return min == null && max == null;
    }

    public boolean test(double v) {
        return (min == null || v >= min) && (max == null || v <= max);
    }

    public static Range read(StringReader r, boolean ints) throws CommandSyntaxException {
        return read(r, ints, false);
    }

    /** @param wraps rotation ranges ({@code 316..44}): min may pass max, as vanilla's WrappedMinMaxBounds */
    public static Range read(StringReader r, boolean ints, boolean wraps) throws CommandSyntaxException {
        int start = r.getCursor();
        Double min = number(r, ints);
        Double max;
        if (r.canRead(2) && r.peek() == '.' && r.peek(1) == '.') {
            r.skip();
            r.skip();
            max = number(r, ints);
            if (min == null && max == null) {
                r.setCursor(start);
                throw Errors.simple("Expected value or range of values").createWithContext(r);
            }
        } else {
            max = min;
        }
        if (min == null && max == null) {
            r.setCursor(start);
            throw Errors.simple("Expected value or range of values").createWithContext(r);
        }
        if (!wraps && min != null && max != null && min > max) {
            r.setCursor(start);
            throw Errors.simple("Min cannot be bigger than max").createWithContext(r);
        }
        return new Range(min, max);
    }

    @Nullable
    private static Double number(StringReader r, boolean ints) throws CommandSyntaxException {
        int start = r.getCursor();
        while (r.canRead() && (Character.isDigit(r.peek()) || r.peek() == '-' || (!ints && r.peek() == '.' && !(r.canRead(2) && r.peek(1) == '.')))) {
            r.skip();
        }
        String s = r.getString().substring(start, r.getCursor());
        if (s.isEmpty()) {
            return null;
        }
        try {
            return ints ? (double) Integer.parseInt(s) : Double.parseDouble(s);
        } catch (NumberFormatException e) {
            r.setCursor(start);
            throw (ints ? Errors.dynamic("Invalid integer '%s'") : Errors.dynamic("Invalid double '%s'")).createWithContext(r, s);
        }
    }

    public static ArgumentType<Range> ints() {
        return r -> read(r, true);
    }

    public static ArgumentType<Range> floats() {
        return r -> read(r, false);
    }
}
