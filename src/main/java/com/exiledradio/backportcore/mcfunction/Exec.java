package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.brigadier.ParseResults;
import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;

import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Runs functions: one frame per call, today's {@code /return}, and today's limit on commands per chain
 * ({@code maxCommandChainLength}, 65536). A function that calls functions deeply (ray casts step one function call
 * per block) would overflow the server thread's stack, so every 40 calls deep the rest runs on a helper thread with a
 * large stack while the server thread waits for it: still one thread at a time.
 *
 * @since 1.9.0
 */
public final class Exec {

    private Exec() {
    }

    private static final int HANDOFF_EVERY = 40;
    private static final SimpleCommandExceptionType MISSING_ARGS = Errors.simple("Missing argument(s) for function");
    static final SimpleCommandExceptionType NOT_MACRO = Errors.simple("Arguments were given to a function that is not a macro");
    private static boolean limitLogged;

    /** The commands one chain may still run. */
    static final class Budget {
        int left;

        Budget(int left) {
            this.left = left;
        }
    }

    /** One function call. */
    public static final class Frame {
        @Nullable
        final Frame parent;
        final int depth;
        final Budget budget;
        boolean returned;
        boolean failed;
        int value;
        int commands;

        Frame(@Nullable Frame parent, Budget budget) {
            this.parent = parent;
            this.depth = parent == null ? 0 : parent.depth + 1;
            this.budget = budget;
        }
    }

    /** Thrown by {@code /return} to the function frame it returns from. */
    static final class ReturnSignal extends RuntimeException {
        @Nullable
        final Frame frame;
        final int value;
        final boolean fail;

        ReturnSignal(@Nullable Frame frame, int value, boolean fail) {
            super(null, null, false, false);
            this.frame = frame;
            this.value = value;
            this.fail = fail;
        }
    }

    /** What a call gave. */
    public static final class Result {
        /** True when the function ran {@code /return} (or {@code return run}). */
        public final boolean returned;
        public final boolean failed;
        public final int value;
        /** Commands the function and the functions it called ran. */
        public final int commands;

        Result(boolean returned, boolean failed, int value, int commands) {
            this.returned = returned;
            this.failed = failed;
            this.value = value;
            this.commands = commands;
        }
    }

    static int chainLimit(Source s) {
        String v = s.world.getGameRules().getString("maxCommandChainLength");
        try {
            return v.isEmpty() ? 65536 : Math.max(0, Integer.parseInt(v));
        } catch (NumberFormatException e) {
            return 65536;
        }
    }

    /**
     * Runs a function as {@code source}.
     *
     * @param args a macro function's arguments, null for none
     */
    public static Result call(Engine engine, McFunction f, Source source, @Nullable NBTTagCompound args) throws CommandSyntaxException {
        List<ParseResults<Source>> lines = lines(engine, f, args);
        Frame parent = source.frame;
        Frame frame = new Frame(parent, parent == null ? new Budget(chainLimit(source)) : parent.budget);
        // Today's game runs every function's lines with output suppressed (FunctionCommand.modifySenderForExecution,
        // AdvancementRewards, ServerFunctionManager): no feedback to the runner and no admin broadcast. say, tellraw,
        // msg and title don't go through feedback, so they still reach chat. /function's own reply uses its caller.
        Source inside = source.withFrame(frame).withSink(Source.ResultSink.NONE).withSilent();
        if (frame.depth > 0 && frame.depth % HANDOFF_EVERY == 0) {
            runOnBigStack(engine, lines, inside, frame);
        } else {
            run(engine, lines, inside, frame);
        }
        if (parent != null) {
            parent.commands += frame.commands;
        }
        return new Result(frame.returned, frame.failed, frame.value, frame.commands);
    }

    private static List<ParseResults<Source>> lines(Engine engine, McFunction f, @Nullable NBTTagCompound args) throws CommandSyntaxException {
        List<ParseResults<Source>> out = new ArrayList<ParseResults<Source>>(f.lines.size());
        if (!f.isMacro()) {
            if (args != null && !args.isEmpty()) {
                // Today's game runs a plain function given arguments and ignores them.
            }
            for (McFunction.Line l : f.lines) {
                out.add(l.parsed);
            }
            return out;
        }
        if (args == null) {
            throw MISSING_ARGS.create();
        }
        StringBuilder key = new StringBuilder();
        for (String k : f.macroKeys) {
            if (!args.hasKey(k)) {
                throw Errors.dynamic("Missing argument(s) %s for function " + f.id).create(k);
            }
            key.append(k).append('\u0000').append(McFunction.macroText(args.getTag(k))).append('\u0001');
        }
        synchronized (f.macroCache) {
            List<ParseResults<Source>> cached = f.macroCache.get(key.toString());
            if (cached != null) {
                return cached;
            }
        }
        Source compile = engine.compileSource();
        for (McFunction.Line l : f.lines) {
            if (l.parsed != null) {
                out.add(l.parsed);
                continue;
            }
            String text = l.fill(args);
            ParseResults<Source> parsed = engine.dispatcher().parse(new StringReader(text), compile);
            try {
                Engine.validate(parsed);
            } catch (CommandSyntaxException e) {
                throw Errors.dynamic("Whilst parsing command on line " + l.number + " of " + f.id + ": %s").create(e.getMessage());
            }
            out.add(parsed);
        }
        synchronized (f.macroCache) {
            f.macroCache.put(key.toString(), out);
        }
        return out;
    }

    private static void run(Engine engine, List<ParseResults<Source>> lines, Source inside, Frame frame) {
        for (ParseResults<Source> p : lines) {
            if (frame.budget.left <= 0) {
                if (!limitLogged) {
                    limitLogged = true;
                    BackportCore.LOGGER.warn("A function chain reached the command limit (maxCommandChainLength); the rest is skipped.");
                }
                return;
            }
            frame.budget.left--;
            frame.commands++;
            try {
                engine.dispatcher().execute(new ParseResults<Source>(p.getContext().withSource(inside), p.getReader(), p.getExceptions()));
            } catch (ReturnSignal r) {
                if (r.frame == frame) {
                    frame.returned = true;
                    frame.failed = r.fail;
                    frame.value = r.value;
                    return;
                }
                throw r;
            } catch (CommandSyntaxException e) {
                // A command that fails inside a function is skipped, as today's game does.
                if (engine.debug) {
                    BackportCore.LOGGER.info("Function command failed: {}: {}", p.getReader().getString(), e.getMessage());
                }
            } catch (StackOverflowError e) {
                throw e;
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("Function command '{}' threw an error.", p.getReader().getString(), e);
            }
        }
    }

    private static void runOnBigStack(Engine engine, List<ParseResults<Source>> lines, Source inside, Frame frame) {
        AtomicReference<Throwable> thrown = new AtomicReference<Throwable>();
        // Named as the server thread is, so Forge's side checks see the server.
        Thread t = new Thread(null, () -> {
            try {
                run(engine, lines, inside, frame);
            } catch (Throwable e) {
                thrown.set(e);
            }
        }, "Server thread", 64L * 1024 * 1024);
        t.setDaemon(true);
        t.start();
        boolean interrupted = false;
        while (true) {
            try {
                t.join();
                break;
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        Throwable e = thrown.get();
        if (e instanceof RuntimeException) {
            throw (RuntimeException) e;
        }
        if (e instanceof Error) {
            throw (Error) e;
        }
    }

    /** {@code /return}: ends the function the source runs in. */
    public static void doReturn(Source s, int value, boolean fail) {
        throw new ReturnSignal(s.frame, value, fail);
    }
}
