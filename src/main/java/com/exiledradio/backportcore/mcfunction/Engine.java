package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.attribute.AttributeCommand;
import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.ParseResults;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.StringArgumentType;
import com.exiledradio.backportcore.brigadier.builder.LiteralArgumentBuilder;
import com.exiledradio.backportcore.brigadier.builder.RequiredArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.context.CommandContextBuilder;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.tree.CommandNode;
import com.exiledradio.backportcore.command.RotateCommand;
import com.exiledradio.backportcore.command.SpawnCommands;
import com.exiledradio.backportcore.command.SpectateCommand;
import com.exiledradio.backportcore.command.TeamCommand;
import com.exiledradio.backportcore.command.WorldSettingCommands;
import com.exiledradio.backportcore.command.random.RandomCommand;
import com.exiledradio.backportcore.mcfunction.arg.Teams;
import com.exiledradio.backportcore.mcfunction.cmd.Commands;
import com.exiledradio.backportcore.mcfunction.cmd.FunctionCommands;
import com.exiledradio.backportcore.mcfunction.cmd.ScoreCommands;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandListener;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Today's command engine: Brigadier's dispatcher over {@link Source}, with 26.3's commands ({@link Commands}). Pack
 * functions always run here. 1.12.2's own commands (chat, command blocks, 1.12.2's {@code data/functions}) keep their
 * syntax; the engine offers every 1.12.2 command it has no version of its own (the family's, other mods') as it is,
 * with the rest of the line given to that command.
 *
 * @since 1.9.0
 */
public final class Engine {

    private static Engine current;

    private final MinecraftServer server;
    private final CommandDispatcher<Source> dispatcher = new CommandDispatcher<Source>();
    /** Log each failed command in a function ({@code /datapack functions debug}). */
    public boolean debug;
    private int passthrough;
    /** The commands of today's engine itself, before 1.12.2's are offered: what chat gets at top level or as a fallback. */
    private final Set<String> natives = new TreeSet<String>();

    private Engine(MinecraftServer server) {
        this.server = server;
        dispatcher.setConsumer((CommandContext<Source> ctx, boolean success, int result) -> {
            // A function that returned nothing gives store no result, as today's.
            if (!FunctionCommands.takeNoResult()) {
                ctx.getSource().sink.onResult(success, result);
            }
        });
    }

    /** @return the running server's engine, or null when no server runs (or functions are off) */
    @Nullable
    public static Engine get() {
        return current;
    }

    public static Engine start(MinecraftServer server) {
        Engine e = new Engine(server);
        Commands.registerAll(e.dispatcher);
        for (CommandNode<Source> n : e.dispatcher.getRoot().getChildren()) {
            e.natives.add(n.getName());
        }
        e.offerLegacyCommands();
        current = e;
        BackportCore.LOGGER.info("Command engine: {} commands, {} of them 1.12.2's offered as they are.", e.dispatcher.getRoot().getChildren().size(),
                e.passthrough);
        return e;
    }

    public static void stop() {
        current = null;
    }

    public MinecraftServer server() {
        return server;
    }

    public CommandDispatcher<Source> dispatcher() {
        return dispatcher;
    }

    /** What functions are parsed as: the server at today's function permission level, 2. */
    Source compileSource() {
        return Source.server(server).withLevel(Functions.LEVEL).withSilent();
    }

    // ---- builders

    public static LiteralArgumentBuilder<Source> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    public static <T> RequiredArgumentBuilder<Source, T> argument(String name, ArgumentType<T> type) {
        return RequiredArgumentBuilder.argument(name, type);
    }

    // ---- running

    /** Fails as Brigadier's {@code execute} would for a line that parsed only in part or names no command. */
    static void validate(ParseResults<Source> p) throws CommandSyntaxException {
        if (p.getReader().canRead()) {
            if (p.getExceptions().size() == 1) {
                throw p.getExceptions().values().iterator().next();
            } else if (p.getContext().getRange().isEmpty()) {
                throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().createWithContext(p.getReader());
            } else {
                throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument().createWithContext(p.getReader());
            }
        }
        CommandContextBuilder<Source> c = p.getContext();
        while (c.getChild() != null) {
            c = c.getChild();
        }
        if (c.getCommand() == null) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().createWithContext(p.getReader());
        }
    }

    /**
     * Runs one command line as the source: what {@code /modern} and the tests use. Failures go to the source in red.
     *
     * @return the command's result, 0 when it failed
     */
    public int run(Source source, String line) {
        String text = line.startsWith("/") ? line.substring(1) : line;
        try {
            ParseResults<Source> p = dispatcher.parse(new StringReader(text), source);
            validate(p);
            return dispatcher.execute(p);
        } catch (Exec.ReturnSignal r) {
            return r.value;
        } catch (CommandSyntaxException e) {
            source.failure(new TextComponentString(e.getMessage()));
            return 0;
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Command '{}' threw an error.", text, e);
            source.failure(new TextComponentString("An unexpected error occurred trying to execute that command"));
            return 0;
        }
    }

    /** Like {@link #run} but throws the syntax error instead of telling the source. */
    public int runOrThrow(Source source, String line) throws CommandSyntaxException {
        ParseResults<Source> p = dispatcher.parse(new StringReader(line), source);
        validate(p);
        try {
            return dispatcher.execute(p);
        } catch (Exec.ReturnSignal r) {
            if (r.frame != null && r.frame != source.frame) {
                throw r;
            }
            return r.value;
        }
    }

    // ---- 1.12.2's commands

    /**
     * Core's commands in today's syntax, offered to functions whether or not {@code commands.modernSyntax} (or their own
     * setting) registers them for chat: a pack function is written for today's syntax.
     */
    private static Map<String, ICommand> coreModern() {
        Map<String, ICommand> m = new TreeMap<String, ICommand>();
        m.put("setworldspawn", new SpawnCommands.WorldSpawn());
        m.put("defaultgamemode", new WorldSettingCommands.DefaultGameMode());
        m.put("difficulty", new WorldSettingCommands.Difficulty());
        m.put("team", new TeamCommand());
        m.put("random", new RandomCommand());
        m.put("attribute", new AttributeCommand());
        m.put("rotate", new RotateCommand());
        m.put("spectate", new SpectateCommand());
        return m;
    }

    /** 1.12.2 writes what an operator's command did to the log; today's functions say nothing, whoever they run as. */
    private void hushFunctions() {
        if (!(server.getCommandManager() instanceof ICommandListener)) {
            return;
        }
        ICommandListener game = (ICommandListener) server.getCommandManager();
        CommandBase.setCommandListener((sender, command, flags, key, args) -> {
            if (!(sender instanceof LegacySender) || !((LegacySender) sender).s.silent) {
                game.notifyListener(sender, command, flags, key, args);
            }
        });
    }

    private void offerLegacyCommands() {
        hushFunctions();
        Map<String, ICommand> commands = new TreeMap<String, ICommand>(server.getCommandManager().getCommands());
        Map<String, ICommand> core = coreModern();
        for (Map.Entry<String, ICommand> e : core.entrySet()) {
            ICommand registered = commands.get(e.getKey());
            if (registered == null || registered.getClass() != e.getValue().getClass() || e.getKey().equals("team")) {
                ICommand c = e.getValue();
                String name = e.getKey();
                if (dispatcher.getRoot().getChild(name) != null) {
                    continue;
                }
                if (name.equals("team")) {
                    ScoreCommands.registerTeam(dispatcher, argument("arguments", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                Source src = ctx.getSource();
                                Scoreboard board = src.server.getWorld(0).getScoreboard();
                                int r = direct(src, c, Teams.args(board, src.server,
                                        StringArgumentType.getString(ctx, "arguments")));
                                Teams.prune(board, src.server);
                                return r;
                            }));
                    passthrough++;
                    continue;
                }
                dispatcher.register(literal(name)
                        .requires(s -> c.checkPermission(server, new LegacySender(s)))
                        .executes(ctx -> direct(ctx.getSource(), c, ""))
                        .then(argument("arguments", StringArgumentType.greedyString())
                                .executes(ctx -> direct(ctx.getSource(), c, StringArgumentType.getString(ctx, "arguments")))));
                passthrough++;
            }
        }
        for (Map.Entry<String, ICommand> e : commands.entrySet()) {
            String name = e.getKey();
            // Core's own chat wrappers for the engine are not offered back to it.
            if (dispatcher.getRoot().getChild(name) != null || !name.matches("[a-z0-9_.\\-]+") || name.equals("modern") || name.equals("trigger")) {
                continue;
            }
            ICommand command = e.getValue();
            dispatcher.register(literal(name)
                    .requires(s -> command.checkPermission(server, new LegacySender(s)))
                    .executes(ctx -> legacy(ctx.getSource(), name))
                    .then(argument("arguments", StringArgumentType.greedyString())
                            .executes(ctx -> legacy(ctx.getSource(), name + " " + StringArgumentType.getString(ctx, "arguments")))));
            passthrough++;
        }
    }

    private int legacy(Source s, String line) throws CommandSyntaxException {
        LegacySender sender = new LegacySender(s);
        int n = server.getCommandManager().executeCommand(sender, line);
        int result = Math.max(n, sender.result);
        if (n <= 0) {
            throw Errors.FAILED.create();
        }
        return result;
    }

    /** Runs one of {@link #coreModern()}'s commands itself, as 1.12.2's command manager would. */
    private int direct(Source s, ICommand c, String args) throws CommandSyntaxException {
        LegacySender sender = new LegacySender(s);
        String[] a = args.trim().isEmpty() ? new String[0] : args.trim().split(" +");
        try {
            c.execute(server, sender, a);
            return Math.max(1, sender.result);
        } catch (CommandException e) {
            TextComponentTranslation t = new TextComponentTranslation(e.getMessage(), e.getErrorObjects());
            t.getStyle().setColor(TextFormatting.RED);
            sender.sendMessage(t);
            throw Errors.FAILED.create();
        }
    }

    /** A source as 1.12.2's command sender, for 1.12.2's commands run from a function. */
    public static final class LegacySender implements ICommandSender {
        private final Source s;
        int result;

        public LegacySender(Source s) {
            this.s = s;
        }

        @Override
        public String getName() {
            return s.name;
        }

        @Override
        public ITextComponent getDisplayName() {
            return s.display;
        }

        @Override
        public void sendMessage(ITextComponent component) {
            if (!s.silent && s.output != null) {
                s.output.sendMessage(component);
            }
        }

        @Override
        public boolean canUseCommand(int permLevel, String commandName) {
            return s.level >= permLevel;
        }

        @Override
        public BlockPos getPosition() {
            return new BlockPos(s.pos);
        }

        @Override
        public Vec3d getPositionVector() {
            return s.pos;
        }

        @Override
        public World getEntityWorld() {
            return s.world;
        }

        @Nullable
        @Override
        public Entity getCommandSenderEntity() {
            return s.entity;
        }

        @Override
        public boolean sendCommandFeedback() {
            return !s.silent && s.output != null && s.output.sendCommandFeedback();
        }

        @Override
        public void setCommandStat(CommandResultStats.Type type, int amount) {
            if (type == CommandResultStats.Type.QUERY_RESULT) {
                result = amount;
            }
        }

        @Override
        public MinecraftServer getServer() {
            return s.server;
        }
    }

    /** @return the names of today's own commands (not 1.12.2's offered as they are) */
    public Set<String> nativeNames() {
        return Collections.unmodifiableSet(natives);
    }

    /** @return the node of a top-level command, for tests */
    @Nullable
    public CommandNode<Source> command(String name) {
        return dispatcher.getRoot().getChild(name);
    }
}
