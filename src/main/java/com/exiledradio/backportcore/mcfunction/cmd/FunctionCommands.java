package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.arguments.IntegerArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Exec;
import com.exiledradio.backportcore.mcfunction.Functions;
import com.exiledradio.backportcore.mcfunction.McFunction;
import com.exiledradio.backportcore.mcfunction.Schedule;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.mcfunction.arg.Misc;
import com.exiledradio.backportcore.mcfunction.nbt.DataTarget;
import com.exiledradio.backportcore.mcfunction.nbt.NbtPath;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * {@code /function}, {@code /schedule}, {@code /reload} and {@code /return}.
 *
 * @since 1.9.0
 */
public final class FunctionCommands {

    private FunctionCommands() {
    }

    /** Set by {@code /function} when nothing returned: today's game then gives {@code store} no result. */
    static boolean noResult;

    public static boolean takeNoResult() {
        boolean b = noResult;
        noResult = false;
        return b;
    }

    static void register(CommandDispatcher<Source> d) {
        d.register(literal("function").requires(level(2))
                .then(argument("name", Ids.tagged())
                        .executes(ctx -> run(ctx, null))
                        .then(argument("arguments", com.exiledradio.backportcore.mcfunction.nbt.NbtArgs.compound())
                                .executes(ctx -> run(ctx, ctx.getArgument("arguments", NBTTagCompound.class))))
                        .then(with(literal("with")))));

        d.register(literal("schedule").requires(level(2))
                .then(literal("function")
                        .then(argument("function", Ids.tagged())
                                .then(argument("time", Misc.time(0))
                                        .executes(ctx -> schedule(ctx, true))
                                        .then(literal("append").executes(ctx -> schedule(ctx, false)))
                                        .then(literal("replace").executes(ctx -> schedule(ctx, true))))))
                .then(literal("clear")
                        .then(argument("function", com.exiledradio.backportcore.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String name = com.exiledradio.backportcore.brigadier.arguments.StringArgumentType.getString(ctx, "function");
                                    int n = Schedule.of(ctx.getSource().server).clear(name);
                                    if (n == 0) {
                                        throw Errors.dynamic("No schedule with id %s").create(name);
                                    }
                                    ctx.getSource().success(msg("Removed %s schedule(s) with id %s", n, name), true);
                                    return n;
                                }))));

        d.register(literal("reload").requires(level(2)).executes(ctx -> {
            reload(ctx.getSource());
            ctx.getSource().success(msg("Reloading!"), true);
            return 0;
        }));

        d.register(literal("return").requires(level(2))
                .then(argument("value", IntegerArgumentType.integer()).executes(ctx -> {
                    returnFrom(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "value"), false);
                    return 0;
                }))
                .then(literal("fail").executes(ctx -> {
                    returnFrom(ctx.getSource(), 0, true);
                    return 0;
                }))
                .then(literal("run").fork(d.getRoot(), ctx -> Collections.singletonList(
                        ctx.getSource().withSink((ok, r) -> returnFrom(ctx.getSource(), r, !ok))))));
    }

    private static ArgumentBuilder<Source, ?> with(ArgumentBuilder<Source, ?> with) {
        with.then(literal("block").then(argument("sourcePos", com.exiledradio.backportcore.mcfunction.arg.Coords.blockPos())
                .executes(ctx -> runWith(ctx, DataTarget.block(ctx.getSource().world,
                        com.exiledradio.backportcore.mcfunction.arg.Coords.loadedBlockPos(ctx, "sourcePos")), null))
                .then(argument("path", com.exiledradio.backportcore.mcfunction.nbt.NbtArgs.path())
                        .executes(ctx -> runWith(ctx, DataTarget.block(ctx.getSource().world,
                                com.exiledradio.backportcore.mcfunction.arg.Coords.loadedBlockPos(ctx, "sourcePos")), ctx.getArgument("path", NbtPath.class))))));
        with.then(literal("entity").then(argument("source", com.exiledradio.backportcore.mcfunction.arg.EntityArg.entity())
                .executes(ctx -> runWith(ctx, DataTarget.entity(com.exiledradio.backportcore.mcfunction.arg.EntityArg.getEntity(ctx, "source")), null))
                .then(argument("path", com.exiledradio.backportcore.mcfunction.nbt.NbtArgs.path())
                        .executes(ctx -> runWith(ctx, DataTarget.entity(com.exiledradio.backportcore.mcfunction.arg.EntityArg.getEntity(ctx, "source")),
                                ctx.getArgument("path", NbtPath.class))))));
        with.then(literal("storage").then(argument("source", Ids.id())
                .executes(ctx -> runWith(ctx, DataTarget.storage(ctx.getSource(), Ids.id(ctx, "source")), null))
                .then(argument("path", com.exiledradio.backportcore.mcfunction.nbt.NbtArgs.path())
                        .executes(ctx -> runWith(ctx, DataTarget.storage(ctx.getSource(), Ids.id(ctx, "source")), ctx.getArgument("path", NbtPath.class))))));
        return with;
    }

    private static int runWith(CommandContext<Source> ctx, DataTarget target, NbtPath path) throws CommandSyntaxException {
        NBTTagCompound root = target.get();
        NBTTagCompound args;
        if (path == null) {
            args = root;
        } else {
            List<NBTBase> found = path.get(root);
            if (found.size() != 1 || !(found.get(0) instanceof NBTTagCompound)) {
                throw Errors.dynamic("Expected a compound tag, got %s").create(found.isEmpty() ? "nothing" : Snbt.write(found.get(0)));
            }
            args = (NBTTagCompound) found.get(0);
        }
        return run(ctx, args);
    }

    /** The functions a name gives: one, or a tag's. */
    public static List<McFunction> resolve(Ids.Tagged name) throws CommandSyntaxException {
        Functions f = Functions.get();
        if (f == null) {
            throw Errors.UNKNOWN_FUNCTION.create(name);
        }
        if (name.tag) {
            if (!f.hasTag(name.id)) {
                throw Errors.dynamic("Unknown function tag '%s'").create(name.id);
            }
            return f.tag(name.id);
        }
        McFunction fn = f.function(name.id);
        if (fn == null) {
            throw Errors.UNKNOWN_FUNCTION.create(name.id);
        }
        return Collections.singletonList(fn);
    }

    private static int run(CommandContext<Source> ctx, NBTTagCompound args) throws CommandSyntaxException {
        Ids.Tagged name = Ids.tagged(ctx, "name");
        List<McFunction> list = resolve(name);
        Source s = ctx.getSource();
        Engine engine = Engine.get();
        boolean returned = false;
        int value = 0;
        int commands = 0;
        for (McFunction f : list) {
            Exec.Result r = Exec.call(engine, f, s, args);
            commands += r.commands;
            if (r.returned) {
                returned = true;
                value = r.value;
                if (r.failed) {
                    throw Errors.FAILED.create();
                }
            }
        }
        if (list.size() == 1) {
            s.success(msg("Running function %s", list.get(0).id), true);
        } else {
            s.success(msg("Running %s functions from tag %s", list.size(), name.id), true);
        }
        if (!returned) {
            noResult = true;
            return commands;
        }
        return value;
    }

    private static int schedule(CommandContext<Source> ctx, boolean replace) throws CommandSyntaxException {
        Ids.Tagged name = Ids.tagged(ctx, "function");
        int time = ctx.getArgument("time", Integer.class);
        if (time == 0) {
            throw Errors.simple("Can't schedule for current tick").create();
        }
        resolve(name);
        Source s = ctx.getSource();
        long at = s.server.getWorld(0).getTotalWorldTime() + time;
        Schedule.of(s.server).add(name.id, name.tag, at, replace);
        s.success(msg(name.tag ? "Scheduled tag '%s' in %s ticks at gametime %s" : "Scheduled function '%s' in %s ticks at gametime %s", name.id, time, at), true);
        return (int) Math.floorMod(at, Integer.MAX_VALUE);
    }

    /** {@code /reload}: re-reads the packs, then 1.12.2's own data (loot, advancements), then the functions. */
    public static void reload(Source s) {
        PackRepository.reload();
        com.exiledradio.backportcore.structure.DataPacks.scanDropIns();
        s.server.reload();
        Engine e = Engine.get();
        if (e != null) {
            Functions.reload(e);
        }
    }

    static void returnFrom(Source s, int value, boolean fail) {
        Exec.doReturn(s, value, fail);
    }

    static List<ResourceLocation> ids(List<McFunction> list) {
        List<ResourceLocation> out = new ArrayList<ResourceLocation>();
        for (McFunction f : list) {
            out.add(f.id);
        }
        return out;
    }
}
