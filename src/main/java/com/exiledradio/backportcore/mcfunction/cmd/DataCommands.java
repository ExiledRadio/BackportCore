package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.DoubleArgumentType;
import com.exiledradio.backportcore.brigadier.arguments.IntegerArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.builder.LiteralArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.Coords;
import com.exiledradio.backportcore.mcfunction.arg.EntityArg;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.mcfunction.nbt.DataTarget;
import com.exiledradio.backportcore.mcfunction.nbt.NbtArgs;
import com.exiledradio.backportcore.mcfunction.nbt.NbtPath;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLongArray;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * {@code /data get|merge|modify|remove} on a block entity, an entity or command storage, in today's NBT view.
 * {@link Kind} is also what {@code execute store}/{@code execute if data} and {@code function ... with} name.
 *
 * @since 1.9.0
 */
public final class DataCommands {

    public static final SimpleCommandExceptionType UNCHANGED = Errors.simple("Nothing changed. The specified properties already have these values");
    public static final SimpleCommandExceptionType MULTIPLE = Errors.simple("This argument accepts a single NBT value");
    static final SimpleCommandExceptionType NOT_NUMBER = Errors.simple("The target tag is not a number");
    static final SimpleCommandExceptionType UNKNOWN_TYPE = Errors.simple("Unable to read the target tag's value");
    static final SimpleCommandExceptionType NOT_COMPOUND = Errors.simple("Expected a compound tag");
    static final SimpleCommandExceptionType NOT_PRIMITIVE = Errors.simple("Expected a string, number or boolean");
    static final SimpleCommandExceptionType BAD_INDEX = Errors.simple("Index out of bounds");

    private DataCommands() {
    }

    /** One of {@code block <pos>}, {@code entity <target>}, {@code storage <id>}, under an argument name of the caller's. */
    public enum Kind {
        BLOCK("block"), ENTITY("entity"), STORAGE("storage");

        public final String word;

        Kind(String word) {
            this.word = word;
        }

        public ArgumentType<?> type() {
            switch (this) {
                case BLOCK:
                    return Coords.blockPos();
                case ENTITY:
                    return EntityArg.entity();
                default:
                    return Ids.id();
            }
        }

        public DataTarget resolve(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
            switch (this) {
                case BLOCK:
                    return DataTarget.block(ctx.getSource().world, Coords.loadedBlockPos(ctx, name));
                case ENTITY:
                    return DataTarget.entity(EntityArg.getEntity(ctx, name));
                default:
                    return DataTarget.storage(ctx.getSource(), Ids.id(ctx, name));
            }
        }
    }

    interface Then {
        ArgumentBuilder<Source, ?> build(Kind kind, String argName);
    }

    /** {@code <word> <arg>} for each kind, with {@code then} hung under the argument. */
    static void each(ArgumentBuilder<Source, ?> parent, String argName, Then then) {
        for (Kind k : Kind.values()) {
            parent.then(literal(k.word).then(then.build(k, argName)));
        }
    }

    public static void register(CommandDispatcher<Source> d) {
        LiteralArgumentBuilder<Source> data = literal("data").requires(level(2));

        ArgumentBuilder<Source, ?> get = literal("get");
        each(get, "target", (k, n) -> argument(n, k.type())
                .executes(ctx -> getAll(ctx, k.resolve(ctx, n)))
                .then(argument("path", NbtArgs.path())
                        .executes(ctx -> get(ctx, k.resolve(ctx, n), path(ctx, "path")))
                        .then(argument("scale", DoubleArgumentType.doubleArg())
                                .executes(ctx -> getScaled(ctx, k.resolve(ctx, n), path(ctx, "path"), DoubleArgumentType.getDouble(ctx, "scale"))))));
        data.then(get);

        ArgumentBuilder<Source, ?> merge = literal("merge");
        each(merge, "target", (k, n) -> argument(n, k.type())
                .then(argument("nbt", NbtArgs.compound())
                        .executes(ctx -> merge(ctx, k.resolve(ctx, n), ctx.getArgument("nbt", NBTTagCompound.class)))));
        data.then(merge);

        ArgumentBuilder<Source, ?> remove = literal("remove");
        each(remove, "target", (k, n) -> argument(n, k.type())
                .then(argument("path", NbtArgs.path())
                        .executes(ctx -> remove(ctx, k.resolve(ctx, n), path(ctx, "path")))));
        data.then(remove);

        ArgumentBuilder<Source, ?> modify = literal("modify");
        each(modify, "target", (k, n) -> {
            ArgumentBuilder<Source, ?> at = argument("targetPath", NbtArgs.path());
            at.then(sources(literal("set"), Op.SET, k, n));
            at.then(sources(literal("append"), Op.APPEND, k, n));
            at.then(sources(literal("prepend"), Op.PREPEND, k, n));
            at.then(sources(literal("merge"), Op.MERGE, k, n));
            at.then(literal("insert").then(sources(argument("index", IntegerArgumentType.integer()), Op.INSERT, k, n)));
            return argument(n, k.type()).then(at);
        });
        data.then(modify);
        d.register(data);
    }

    enum Op {
        SET, APPEND, PREPEND, INSERT, MERGE
    }

    /** {@code from <kind> <source> [path]}, {@code value <nbt>} and {@code string <kind> <source> [path] [start] [end]}. */
    private static ArgumentBuilder<Source, ?> sources(ArgumentBuilder<Source, ?> op, Op what, Kind targetKind, String targetName) {
        op.then(literal("value").then(argument("value", NbtArgs.tag())
                .executes(ctx -> modify(ctx, what, targetKind.resolve(ctx, targetName),
                        Collections.singletonList(ctx.getArgument("value", NBTBase.class))))));
        ArgumentBuilder<Source, ?> from = literal("from");
        each(from, "source", (k, n) -> argument(n, k.type())
                .executes(ctx -> modify(ctx, what, targetKind.resolve(ctx, targetName), Collections.singletonList(k.resolve(ctx, n).get())))
                .then(argument("sourcePath", NbtArgs.path())
                        .executes(ctx -> modify(ctx, what, targetKind.resolve(ctx, targetName), path(ctx, "sourcePath").get(k.resolve(ctx, n).get())))));
        op.then(from);
        ArgumentBuilder<Source, ?> string = literal("string");
        each(string, "source", (k, n) -> argument(n, k.type())
                .executes(ctx -> modify(ctx, what, targetKind.resolve(ctx, targetName),
                        strings(Collections.singletonList(k.resolve(ctx, n).get()), null, null)))
                .then(argument("sourcePath", NbtArgs.path())
                        .executes(ctx -> modify(ctx, what, targetKind.resolve(ctx, targetName),
                                strings(path(ctx, "sourcePath").get(k.resolve(ctx, n).get()), null, null)))
                        .then(argument("start", IntegerArgumentType.integer())
                                .executes(ctx -> modify(ctx, what, targetKind.resolve(ctx, targetName),
                                        strings(path(ctx, "sourcePath").get(k.resolve(ctx, n).get()), IntegerArgumentType.getInteger(ctx, "start"), null)))
                                .then(argument("end", IntegerArgumentType.integer())
                                        .executes(ctx -> modify(ctx, what, targetKind.resolve(ctx, targetName),
                                                strings(path(ctx, "sourcePath").get(k.resolve(ctx, n).get()),
                                                        IntegerArgumentType.getInteger(ctx, "start"), IntegerArgumentType.getInteger(ctx, "end"))))))));
        op.then(string);
        return op;
    }

    static NbtPath path(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, NbtPath.class);
    }

    /** Today's {@code string} source: a tag's text, cut as Java's substring with negative ends counted from the end. */
    static List<NBTBase> strings(List<NBTBase> tags, Integer start, Integer end) throws CommandSyntaxException {
        List<NBTBase> out = new ArrayList<NBTBase>();
        for (NBTBase t : tags) {
            String s;
            if (t instanceof NBTTagString) {
                s = ((NBTTagString) t).getString();
            } else if (t instanceof NBTPrimitive) {
                s = Snbt.write(t);
                // 1.12's numbers write with suffixes; today's string source gives the plain number
                char last = s.charAt(s.length() - 1);
                if (Character.isLetter(last)) {
                    s = s.substring(0, s.length() - 1);
                }
            } else {
                throw NOT_PRIMITIVE.create();
            }
            int len = s.length();
            int a = start == null ? 0 : (start < 0 ? len + start : start);
            int b = end == null ? len : (end < 0 ? len + end : end);
            if (a < 0 || b > len || a > b) {
                throw BAD_INDEX.create();
            }
            out.add(new NBTTagString(s.substring(a, b)));
        }
        return out;
    }

    // ---- get

    private static int getAll(CommandContext<Source> ctx, DataTarget t) throws CommandSyntaxException {
        NBTTagCompound root = t.get();
        ctx.getSource().success(msg(t.said(0), t.describe(), Snbt.write(root)), false);
        return 1;
    }

    /** The one tag a path finds; fails on none or several. */
    public static NBTBase single(NbtPath path, NBTBase root) throws CommandSyntaxException {
        List<NBTBase> found = path.get(root);
        if (found.size() > 1) {
            throw MULTIPLE.create();
        }
        return found.get(0);
    }

    /** Today's {@code data get} result: a number floored, a list's or compound's size, a string's length. */
    public static int value(NBTBase t) throws CommandSyntaxException {
        if (t instanceof NBTPrimitive) {
            return MathHelper.floor(((NBTPrimitive) t).getDouble());
        }
        if (t instanceof NBTTagList) {
            return ((NBTTagList) t).tagCount();
        }
        if (t instanceof NBTTagIntArray) {
            return ((NBTTagIntArray) t).getIntArray().length;
        }
        if (t instanceof NBTTagByteArray) {
            return ((NBTTagByteArray) t).getByteArray().length;
        }
        if (t instanceof NBTTagLongArray) {
            // 1.12.2 keeps the longs private; its text form is [L;1L,2L]
            String s = t.toString();
            return s.length() <= 4 ? 0 : s.split(",").length;
        }
        if (t instanceof NBTTagCompound) {
            return ((NBTTagCompound) t).getSize();
        }
        if (t instanceof NBTTagString) {
            return ((NBTTagString) t).getString().length();
        }
        throw UNKNOWN_TYPE.create();
    }

    private static int get(CommandContext<Source> ctx, DataTarget t, NbtPath path) throws CommandSyntaxException {
        NBTBase tag = single(path, t.get());
        int v = value(tag);
        ctx.getSource().success(msg(t.said(0), t.describe(), Snbt.write(tag)), false);
        return v;
    }

    private static int getScaled(CommandContext<Source> ctx, DataTarget t, NbtPath path, double scale) throws CommandSyntaxException {
        NBTBase tag = single(path, t.get());
        if (!(tag instanceof NBTPrimitive)) {
            throw NOT_NUMBER.create();
        }
        int v = MathHelper.floor(((NBTPrimitive) tag).getDouble() * scale);
        ctx.getSource().success(msg(t.said(2), path, t.describe(), String.format(Locale.ROOT, "%.2f", scale), v), false);
        return v;
    }

    // ---- merge, remove, modify

    private static int merge(CommandContext<Source> ctx, DataTarget t, NBTTagCompound nbt) throws CommandSyntaxException {
        NBTTagCompound before = t.get();
        NBTTagCompound after = before.copy();
        after.merge(nbt);
        if (after.equals(before)) {
            throw UNCHANGED.create();
        }
        t.set(after);
        ctx.getSource().success(msg(t.said(1), t.describe()), true);
        return 1;
    }

    private static int remove(CommandContext<Source> ctx, DataTarget t, NbtPath path) throws CommandSyntaxException {
        NBTTagCompound root = t.get();
        int n = path.remove(root);
        if (n == 0) {
            throw UNCHANGED.create();
        }
        t.set(root);
        ctx.getSource().success(msg(t.said(1), t.describe()), true);
        return n;
    }

    private static int modify(CommandContext<Source> ctx, Op op, DataTarget t, List<NBTBase> values) throws CommandSyntaxException {
        NbtPath path = path(ctx, "targetPath");
        NBTTagCompound root = t.get();
        int n = apply(op, path, root, values, op == Op.INSERT ? IntegerArgumentType.getInteger(ctx, "index") : 0);
        if (n == 0) {
            throw UNCHANGED.create();
        }
        t.set(root);
        ctx.getSource().success(msg(t.said(1), t.describe()), true);
        return n;
    }

    /** Does one {@code data modify} operation on {@code root} in place. @return how many tags changed */
    public static int apply(Op op, NbtPath path, NBTTagCompound root, List<NBTBase> values, int index) throws CommandSyntaxException {
        if (values.isEmpty()) {
            return 0;
        }
        switch (op) {
            case SET: {
                NBTBase v = values.get(values.size() - 1);
                if (path.isRoot()) {
                    if (!(v instanceof NBTTagCompound)) {
                        throw NOT_COMPOUND.create();
                    }
                    for (String key : new ArrayList<String>(root.getKeySet())) {
                        root.removeTag(key);
                    }
                    root.merge((NBTTagCompound) v);
                    return 1;
                }
                List<NBTBase> before = copies(path, root);
                path.set(root, v);
                return changed(before, copies(path, root));
            }
            case APPEND:
                return path.insert(-1, root, values);
            case PREPEND:
                return path.insert(0, root, values);
            case INSERT:
                return path.insert(index, root, values);
            default: {
                List<NBTBase> targets = path.getOrCreate(root, NBTTagCompound::new);
                int changed = 0;
                for (NBTBase target : targets) {
                    if (!(target instanceof NBTTagCompound)) {
                        throw NOT_COMPOUND.create();
                    }
                    NBTTagCompound c = (NBTTagCompound) target;
                    NBTTagCompound before = c.copy();
                    for (NBTBase v : values) {
                        if (!(v instanceof NBTTagCompound)) {
                            throw NOT_COMPOUND.create();
                        }
                        c.merge((NBTTagCompound) v);
                    }
                    if (!before.equals(c)) {
                        changed++;
                    }
                }
                return changed;
            }
        }
    }

    private static List<NBTBase> copies(NbtPath path, NBTTagCompound root) {
        try {
            List<NBTBase> out = new ArrayList<NBTBase>();
            for (NBTBase t : path.get(root)) {
                out.add(t.copy());
            }
            return out;
        } catch (CommandSyntaxException e) {
            return Collections.emptyList();
        }
    }

    private static int changed(List<NBTBase> before, List<NBTBase> after) {
        if (before.size() != after.size()) {
            return Math.max(1, after.size());
        }
        int n = 0;
        for (int i = 0; i < after.size(); i++) {
            if (!after.get(i).equals(before.get(i))) {
                n++;
            }
        }
        return n;
    }

    static TextComponentString text(String s) {
        return new TextComponentString(s);
    }
}
