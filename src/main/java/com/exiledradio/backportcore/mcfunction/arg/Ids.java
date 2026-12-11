package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;

import net.minecraft.util.ResourceLocation;

import java.util.Locale;

/**
 * Today's ids ({@code resource_location}, {@code #tag} forms) and simple word arguments.
 *
 * @since 1.9.0
 */
public final class Ids {

    private Ids() {
    }

    public static boolean idChar(char c) {
        return c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c == '_' || c == ':' || c == '/' || c == '.' || c == '-';
    }

    /** Reads {@code ns:path} or {@code path} (minecraft). */
    public static ResourceLocation read(StringReader r) throws CommandSyntaxException {
        int start = r.getCursor();
        while (r.canRead() && idChar(r.peek())) {
            r.skip();
        }
        String s = r.getString().substring(start, r.getCursor());
        if (s.isEmpty()) {
            throw Errors.EXPECTED_ID.createWithContext(r);
        }
        int colon = s.indexOf(':');
        if (colon != s.lastIndexOf(':') || s.indexOf('/') >= 0 && s.indexOf('/') < colon) {
            r.setCursor(start);
            throw Errors.INVALID_ID.createWithContext(r, s);
        }
        // Built as (namespace, path): 1.12.2 folds a one-letter namespace into minecraft when given "c:x".
        return colon < 0 ? new ResourceLocation("minecraft", s) : new ResourceLocation(s.substring(0, colon).isEmpty() ? "minecraft" : s.substring(0, colon), s.substring(colon + 1));
    }

    public static ArgumentType<ResourceLocation> id() {
        return Ids::read;
    }

    public static ResourceLocation id(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, ResourceLocation.class);
    }

    /** An id or {@code #tag}. */
    public static final class Tagged {
        public final ResourceLocation id;
        public final boolean tag;

        Tagged(ResourceLocation id, boolean tag) {
            this.id = id;
            this.tag = tag;
        }

        @Override
        public String toString() {
            return (tag ? "#" : "") + id;
        }
    }

    public static Tagged readTagged(StringReader r) throws CommandSyntaxException {
        boolean tag = false;
        if (r.canRead() && r.peek() == '#') {
            r.skip();
            tag = true;
        }
        return new Tagged(read(r), tag);
    }

    public static ArgumentType<Tagged> tagged() {
        return Ids::readTagged;
    }

    public static Tagged tagged(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, Tagged.class);
    }

    /** A word of today's unquoted characters plus anything but a space (objective and team names allow +-.). */
    public static String readWord(StringReader r) {
        int start = r.getCursor();
        while (r.canRead() && r.peek() != ' ') {
            r.skip();
        }
        return r.getString().substring(start, r.getCursor());
    }

    /** {@code objective}, {@code team}: an unquoted string. */
    public static ArgumentType<String> name() {
        return r -> {
            String s = r.readUnquotedString();
            if (s.isEmpty()) {
                throw Errors.simple("Expected a name").createWithContext(r);
            }
            return s;
        };
    }

    /** One of these lower-case words. */
    public static ArgumentType<String> oneOf(String what, String... words) {
        return r -> {
            int start = r.getCursor();
            String s = r.readUnquotedString().toLowerCase(Locale.ROOT);
            for (String w : words) {
                if (w.equals(s)) {
                    return w;
                }
            }
            r.setCursor(start);
            throw Errors.dynamic("Invalid " + what + " '%s'").createWithContext(r, s);
        };
    }
}
