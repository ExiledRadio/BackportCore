package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;

import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.GameType;

import java.util.Locale;
import java.util.UUID;

/**
 * Today's small argument types: {@code time}, {@code color}, {@code gamemode}, {@code uuid}, {@code operation},
 * {@code heightmap}, template mirror and rotation.
 *
 * @since 1.9.0
 */
public final class Misc {

    private Misc() {
    }

    /** {@code time}: {@code 20}, {@code 1.5s}, {@code 2d} in ticks; at least {@code min}. */
    public static ArgumentType<Integer> time(int min) {
        return r -> {
            int start = r.getCursor();
            float f = r.readFloat();
            String unit = r.readUnquotedString();
            int mul;
            switch (unit) {
                case "":
                case "t":
                    mul = 1;
                    break;
                case "s":
                    mul = 20;
                    break;
                case "d":
                    mul = 24000;
                    break;
                default:
                    r.setCursor(start);
                    throw Errors.simple("Invalid unit").createWithContext(r);
            }
            int ticks = Math.round(f * mul);
            if (ticks < min) {
                r.setCursor(start);
                throw Errors.dynamic("Tick count must not be less than %s").createWithContext(r, min);
            }
            return ticks;
        };
    }

    public static ArgumentType<TextFormatting> color() {
        return r -> {
            int start = r.getCursor();
            String s = r.readUnquotedString();
            TextFormatting f = TextFormatting.getValueByName(s);
            if (f == null || !f.isColor() && f != TextFormatting.RESET) {
                r.setCursor(start);
                throw Errors.dynamic("Unknown color '%s'").createWithContext(r, s);
            }
            return f;
        };
    }

    public static ArgumentType<GameType> gameMode() {
        return r -> {
            int start = r.getCursor();
            String s = r.readUnquotedString();
            GameType g = Selector.gameMode(s);
            if (g == null) {
                r.setCursor(start);
                throw Errors.dynamic("Unknown game mode: %s").createWithContext(r, s);
            }
            return g;
        };
    }

    public static ArgumentType<UUID> uuid() {
        return r -> {
            int start = r.getCursor();
            String s = Ids.readWord(r);
            try {
                return UUID.fromString(s);
            } catch (IllegalArgumentException e) {
                r.setCursor(start);
                throw Errors.simple("Invalid UUID").createWithContext(r);
            }
        };
    }

    /** {@code operation}: {@code = += -= *= /= %= < > ><}. */
    public static ArgumentType<String> operation() {
        return r -> {
            int start = r.getCursor();
            while (r.canRead() && r.peek() != ' ') {
                r.skip();
            }
            String op = r.getString().substring(start, r.getCursor());
            switch (op) {
                case "=":
                case "+=":
                case "-=":
                case "*=":
                case "/=":
                case "%=":
                case "<":
                case ">":
                case "><":
                    return op;
                default:
                    r.setCursor(start);
                    throw Errors.simple("Invalid operation").createWithContext(r);
            }
        };
    }

    /** A word from a fixed set, lower case. */
    public static ArgumentType<String> word(String what, String... options) {
        return Ids.oneOf(what, options);
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    /** Reads a plain number word and fails like Brigadier's integer argument. */
    static int readInt(StringReader r) throws CommandSyntaxException {
        return r.readInt();
    }
}
