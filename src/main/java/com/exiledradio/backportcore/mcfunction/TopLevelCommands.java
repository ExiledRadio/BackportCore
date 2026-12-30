package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.brigadier.ParseResults;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.suggestion.Suggestion;
import com.exiledradio.backportcore.brigadier.tree.CommandNode;
import com.exiledradio.backportcore.brigadier.tree.LiteralCommandNode;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandHandler;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.EntityNotFoundException;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.InvalidBlockStateException;
import net.minecraft.command.NumberInvalidException;
import net.minecraft.command.PlayerNotFoundException;
import net.minecraft.command.SyntaxErrorException;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Today's engine in chat, command blocks and 1.12.2's functions without {@code /modern}, once the engine starts:
 * <ul>
 * <li>each command of today's engine that 1.12.2 lacks ({@code /fillbiome}, {@code /damage}, {@code /item} ...) becomes
 * a top-level command ({@link Modern}), unless the name is taken (another mod's command keeps it; logged once);</li>
 * <li>each command both have, where the registered one is still vanilla's or Forge's own class, is wrapped
 * or a backport's variant of it ({@link Fallback}): 1.12.2's runs first, exactly as before, and only when it rejects the line is today's tried.</li>
 * </ul>
 *
 * @since 1.9.0
 */
public final class TopLevelCommands {

    /** Names left alone at the last install because another mod's command has them, for the log and the tests. */
    private static final Set<String> SKIPPED = new TreeSet<String>();
    private static final Set<String> ADDED = new TreeSet<String>();
    private static final Set<String> WRAPPED = new TreeSet<String>();

    /** 1.12.2's selector arguments ({@code EntitySelector.VALID_ARGUMENTS}); {@code score_*} is checked apart. */
    private static final Set<String> LEGACY_SELECTOR_KEYS = new HashSet<String>(Arrays.asList(
            "r", "rm", "l", "lm", "x", "y", "z", "dx", "dy", "dz", "rx", "rxm", "ry", "rym", "c", "m", "team", "name", "type", "tag"));

    private TopLevelCommands() {
    }

    public static Set<String> skipped() {
        return Collections.unmodifiableSet(SKIPPED);
    }

    public static Set<String> added() {
        return Collections.unmodifiableSet(ADDED);
    }

    public static Set<String> wrapped() {
        return Collections.unmodifiableSet(WRAPPED);
    }

    /** At server start, after the engine: adds and wraps against the commands every mod has registered by now. */
    public static void install(MinecraftServer server, Engine engine) {
        if (!(server.getCommandManager() instanceof CommandHandler)) {
            return;
        }
        CommandHandler handler = (CommandHandler) server.getCommandManager();
        Map<String, ICommand> map = handler.getCommands();
        Set<ICommand> set = ObfuscationReflectionHelper.getPrivateValue(CommandHandler.class, handler, "field_71561_b");
        SKIPPED.clear();
        ADDED.clear();
        WRAPPED.clear();
        Map<String, String> skippedBy = new TreeMap<String, String>();
        Map<ICommand, Fallback> wrappers = new IdentityHashMap<ICommand, Fallback>();
        for (String name : engine.nativeNames()) {
            ICommand registered = map.get(name);
            if (registered == null || registered instanceof Modern) {
                if (registered != null) {
                    set.remove(registered);
                }
                Modern m = new Modern(name);
                map.put(name, m);
                set.add(m);
                ADDED.add(name);
                continue;
            }
            if (registered instanceof Fallback) {
                WRAPPED.add(name);
                continue;
            }
            if (vanillaOrForge(registered)) {
                Fallback f = wrappers.get(registered);
                if (f == null) {
                    f = new Fallback(registered);
                    wrappers.put(registered, f);
                }
                map.put(name, f);
                if (name.equals(registered.getName()) && set.remove(registered)) {
                    set.add(f);
                }
                WRAPPED.add(name);
            } else if (!coreOwn(registered)) {
                // Another mod's command keeps the name: no top level for today's, and no fallback either.
                SKIPPED.add(name);
                skippedBy.put(name, registered.getClass().getName());
            }
        }
        BackportCore.LOGGER.info("Command engine in chat: {} of today's commands added at top level {}, {} of 1.12.2's with today's syntax as a fallback {}.",
                ADDED.size(), ADDED, WRAPPED.size(), WRAPPED);
        if (!skippedBy.isEmpty()) {
            BackportCore.LOGGER.info("Command engine in chat: left to other mods' commands of the same name (today's stays in /modern and functions): {}",
                    skippedBy);
        }
    }

    /** Core's own chat commands (today's /effect, /tp, /posteffect ...): not another mod's, so no log line. */
    static boolean coreOwn(ICommand c) {
        String n = c.getClass().getName();
        return n.startsWith("com.exiledradio.backportcore.") && !n.startsWith("com.exiledradio.backportcore.selftest.");
    }

    /** A backport's own version of a 1.12.2 command (Update Aquatic Backport's /give and /time): 1.12.2's syntax, so today's is added to it. */
    private static boolean familyOwn(ICommand c) {
        return c.getClass().getName().startsWith("com.exiledradio.") && !c.getClass().getName().startsWith("com.exiledradio.backportcore.")
                && c.getClass().getSuperclass().getName().matches("net\\.minecraft\\.command\\.(server\\.)?Command\\w+")
                && c.getClass().getSuperclass() != CommandBase.class;
    }

    static boolean vanillaOrForge(ICommand c) {
        String n = c.getClass().getName();
        return n.startsWith("net.minecraft.") || n.startsWith("net.minecraftforge.") || familyOwn(c);
    }

    // ---- running and completing a line in today's engine

    /** Thrown for a line today's engine could not read (as against one it read and that then failed). */
    static final class ParseFailure extends Exception {
        final CommandSyntaxException error;

        ParseFailure(CommandSyntaxException error) {
            super(null, null, false, false);
            this.error = error;
        }
    }

    /** Parses then runs the line as the sender; feedback goes to the sender, the result to its query stat. */
    static int run(Engine e, ICommandSender sender, String line) throws ParseFailure, CommandSyntaxException {
        Source source = Source.of(sender);
        ParseResults<Source> p = e.dispatcher().parse(new StringReader(line), source);
        try {
            Engine.validate(p);
        } catch (CommandSyntaxException ex) {
            throw new ParseFailure(ex);
        }
        int r;
        try {
            r = e.dispatcher().execute(p);
        } catch (Exec.ReturnSignal signal) {
            r = signal.value;
        }
        sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, r);
        return r;
    }

    static CommandException asLegacy(CommandSyntaxException e) {
        return new CommandException(e.getMessage());
    }

    /**
     * Today's suggestions for the line's last word, as 1.12.2's client takes them: it replaces the text after the last
     * space with what the server sends, so a suggestion starting later in that word gets the start of the word put in
     * front, and one starting before it (spanning words) is left out.
     */
    static List<String> suggest(Engine e, ICommandSender sender, String line) {
        try {
            ParseResults<Source> p = e.dispatcher().parse(line, Source.of(sender));
            int word = line.lastIndexOf(' ') + 1;
            Set<String> out = new LinkedHashSet<String>();
            for (Suggestion s : e.dispatcher().getCompletionSuggestions(p).get().getList()) {
                int start = s.getRange().getStart();
                if (start < word || start > line.length()) {
                    continue;
                }
                out.add(line.substring(word, start) + s.getText());
            }
            return new ArrayList<String>(out);
        } catch (Exception ex) {
            // Suggestions only: a line that cannot be read yet has none.
            return Collections.emptyList();
        }
    }

    static String line(String name, String[] args) {
        return args.length == 0 ? name : name + " " + String.join(" ", args);
    }

    // ---- today's commands 1.12.2 lacks

    /** One of today's commands at top level: chat, command blocks and 1.12.2's functions go straight to the engine. */
    public static final class Modern extends CommandBase {
        private final String name;

        Modern(String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Nullable
        private CommandNode<Source> node() {
            Engine e = Engine.get();
            return e == null ? null : e.command(name);
        }

        /** The lowest level today's command allows (for /help's sort and mods that ask); the check is {@link #checkPermission}. */
        @Override
        public int getRequiredPermissionLevel() {
            CommandNode<Source> n = node();
            Engine e = Engine.get();
            if (n != null) {
                for (int l = 0; l <= 4; l++) {
                    try {
                        if (n.canUse(Source.server(e.server()).withLevel(l))) {
                            return l;
                        }
                    } catch (RuntimeException ignored) {
                        // a requirement that needs a player: say 2
                    }
                }
            }
            return 2;
        }

        @Override
        public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
            CommandNode<Source> n = node();
            try {
                return n != null && n.canUse(Source.of(sender));
            } catch (RuntimeException ex) {
                return false;
            }
        }

        @Override
        public String getUsage(ICommandSender sender) {
            Engine e = Engine.get();
            CommandNode<Source> n = node();
            if (e != null && n != null) {
                try {
                    String[] usage = e.dispatcher().getAllUsage(n, Source.of(sender), true);
                    if (usage.length == 1) {
                        return "/" + name + " " + usage[0];
                    }
                } catch (RuntimeException ignored) {
                    // the short form below
                }
            }
            return "/" + name;
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            Engine e = Engine.get();
            if (e == null) {
                throw new CommandException("Pack functions are off (dataPacks.functions).");
            }
            try {
                run(e, sender, line(name, args));
            } catch (ParseFailure f) {
                throw asLegacy(f.error);
            } catch (CommandSyntaxException ex) {
                throw asLegacy(ex);
            }
        }

        @Override
        public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
            Engine e = Engine.get();
            return e == null ? Collections.<String>emptyList() : suggest(e, sender, line(name, args));
        }

        /** Never: today's selectors are read by today's engine, not expanded entity by entity as 1.12.2's handler would. */
        @Override
        public boolean isUsernameIndex(String[] args, int index) {
            return false;
        }
    }

    // ---- commands both have

    /**
     * Vanilla's or Forge's own command, with today's syntax behind it. 1.12.2's runs first; when it throws, today's
     * engine reads the same line if the line is clearly today's syntax ({@link #clearlyModern}) or 1.12.2's error says
     * it could not read the line ({@link #unreadable}). An error 1.12.2 gives for a line it understood (nothing to
     * clear, no blocks changed) is kept, so a line that means something else in today's syntax never runs twice.
     */
    public static final class Fallback extends CommandBase {
        private final ICommand vanilla;

        Fallback(ICommand vanilla) {
            this.vanilla = vanilla;
        }

        public ICommand vanilla() {
            return vanilla;
        }

        @Override
        public String getName() {
            return vanilla.getName();
        }

        @Override
        public List<String> getAliases() {
            return vanilla.getAliases();
        }

        @Override
        public String getUsage(ICommandSender sender) {
            return vanilla.getUsage(sender);
        }

        @Override
        public int getRequiredPermissionLevel() {
            return vanilla instanceof CommandBase ? ((CommandBase) vanilla).getRequiredPermissionLevel() : 2;
        }

        @Override
        public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
            return vanilla.checkPermission(server, sender);
        }

        /** 1.12.2's, except for a selector only today's syntax reads, which 1.12.2's handler would reject before either parser saw it. */
        @Override
        public boolean isUsernameIndex(String[] args, int index) {
            return vanilla.isUsernameIndex(args, index) && !(index < args.length && modernSelector(args[index]));
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            try {
                vanilla.execute(server, sender, args);
            } catch (CommandException legacy) {
                Engine e = Engine.get();
                if (e == null || e.command(getName()) == null) {
                    throw legacy;
                }
                boolean modern = clearlyModern(e, server, sender, args);
                if (!modern && !unreadable(legacy)) {
                    throw legacy;
                }
                try {
                    run(e, sender, line(getName(), args));
                } catch (ParseFailure f) {
                    throw modern ? asLegacy(f.error) : legacy;
                } catch (CommandSyntaxException ex) {
                    // Today's read the line and it failed: its error when 1.12.2 could not read it at all.
                    throw modern || usage(legacy) ? asLegacy(ex) : legacy;
                }
            }
        }

        /**
         * The line is today's syntax beyond doubt: its first word is a subcommand of today's version that 1.12.2's
         * does not offer ({@code execute as}, {@code effect give}), or it has a selector only today's reads
         * ({@code @n}, {@code distance=}, {@code limit=} ...).
         */
        boolean clearlyModern(Engine e, MinecraftServer server, ICommandSender sender, String[] args) {
            for (String a : args) {
                if (modernSelector(a)) {
                    return true;
                }
            }
            if (args.length == 0) {
                return false;
            }
            CommandNode<Source> root = e.command(getName());
            CommandNode<Source> first = root == null ? null : root.getChild(args[0]);
            if (!(first instanceof LiteralCommandNode)) {
                return false;
            }
            try {
                for (String s : vanilla.getTabCompletions(server, sender, new String[] {""}, null)) {
                    if (s.equalsIgnoreCase(args[0])) {
                        return false;
                    }
                }
            } catch (RuntimeException ignored) {
                // no completions: the literal is today's alone
            }
            return true;
        }

        @Override
        public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
            List<String> legacy;
            try {
                legacy = vanilla.getTabCompletions(server, sender, args, pos);
            } catch (RuntimeException ex) {
                legacy = Collections.emptyList();
            }
            Engine e = Engine.get();
            if (e == null || e.command(getName()) == null) {
                return legacy;
            }
            List<String> modern = suggest(e, sender, line(getName(), args));
            boolean todays = args.length > 1 && clearlyModern(e, server, sender, Arrays.copyOf(args, args.length - 1));
            if (todays) {
                return modern;
            }
            if (modern.isEmpty()) {
                return legacy;
            }
            Set<String> out = new LinkedHashSet<String>(legacy == null ? Collections.<String>emptyList() : legacy);
            out.addAll(modern);
            return new ArrayList<String>(out);
        }
    }

    /** 1.12.2's own "could not read that" errors: a wrong shape, a bad number, block state, name or selector. */
    static boolean unreadable(CommandException e) {
        if (usage(e) || e instanceof NumberInvalidException || e instanceof InvalidBlockStateException
                || e instanceof PlayerNotFoundException || e instanceof EntityNotFoundException) {
            return true;
        }
        String key = String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);
        return key.contains("selector_argument") || key.contains("invalid") || key.contains("notfound") || key.contains("usage")
                || key.contains("parameter") || key.contains("tagerror");
    }

    static boolean usage(CommandException e) {
        return e instanceof WrongUsageException || e instanceof SyntaxErrorException;
    }

    /**
     * A selector 1.12.2 cannot read but today's can: {@code @n}, or an argument 1.12.2 lacks ({@code distance}, {@code
     * limit}, {@code sort}, {@code nbt} ...).
     */
    static boolean modernSelector(String token) {
        if (token.length() < 2 || token.charAt(0) != '@') {
            return false;
        }
        char kind = token.charAt(1);
        if (kind == 'n' && (token.length() == 2 || token.charAt(2) == '[')) {
            return true;
        }
        if ("pares".indexOf(kind) < 0 || token.length() < 4 || token.charAt(2) != '[') {
            return false;
        }
        int depth = 0;
        boolean quoted = false;
        int keyStart = 3;
        boolean inKey = true;
        for (int i = 3; i < token.length(); i++) {
            char c = token.charAt(i);
            if (quoted) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    quoted = false;
                }
                continue;
            }
            if (c == '"') {
                quoted = true;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || (c == ']' && depth > 0)) {
                depth--;
            } else if (depth == 0 && c == '=' && inKey) {
                String key = token.substring(keyStart, i).trim();
                if (!key.isEmpty() && !LEGACY_SELECTOR_KEYS.contains(key) && !key.startsWith("score_")) {
                    return true;
                }
                inKey = false;
            } else if (depth == 0 && (c == ',' || c == ']')) {
                keyStart = i + 1;
                inKey = true;
            }
        }
        return false;
    }
}
