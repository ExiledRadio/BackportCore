package com.exiledradio.backportcore.command;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.function.Function;

/**
 * 26.3's {@code CommandResponseTracker}: counts what a command did to each target, then answers with the single-target
 * message (naming the one target that changed) or the multiple-target one (with the number of targets that changed),
 * or fails when none changed. The command's result is the total.
 */
public final class Responses<T> {

    private int total;
    private int count;
    @Nullable private T only;
    private int nonZero;
    @Nullable private T onlyNonZero;

    public void track(T element, int value) {
        total += value;
        only = ++count == 1 ? element : null;
        if (value != 0) {
            onlyNonZero = ++nonZero == 1 ? element : null;
        }
    }

    public void track(T element, boolean value) {
        track(element, value ? 1 : 0);
    }

    public void track(T element) {
        track(element, 1);
    }

    public int total() {
        return total;
    }

    /** The targets counted: every one ({@code any}), or those that changed. */
    public int count(boolean any) {
        return any ? count : nonZero;
    }

    /** The one target counted, or null when there were more or none. */
    @Nullable
    public T single(boolean any) {
        return any ? only : onlyNonZero;
    }

    /**
     * {@code sendFeedback} over the targets that changed.
     *
     * @param onZero the error when none changed, or null to answer anyway
     * @param args   the message's arguments, given the one target's name (single) or the number of targets (multiple)
     * @return the total, also set as the command's result
     */
    public int send(ICommandSender sender, ICommand command, @Nullable CommandException onZero, boolean broadcast,
                    String singleKey, String multipleKey, Function<Object, Object[]> args) throws CommandException {
        return send(sender, command, onZero, broadcast, false, singleKey, multipleKey, args);
    }

    public int send(ICommandSender sender, ICommand command, @Nullable CommandException onZero, boolean broadcast, boolean any,
                    String singleKey, String multipleKey, Function<Object, Object[]> args) throws CommandException {
        if (onZero != null && count(any) == 0) {
            throw onZero;
        }
        T one = single(any);
        if (one != null) {
            say(sender, command, broadcast, singleKey, args.apply(name(one)));
        } else {
            say(sender, command, broadcast, multipleKey, args.apply(count(any)));
        }
        result(sender, total);
        return total;
    }

    /** {@code sendSuccess}: to operators too when {@code broadcast}, as {@code notifyCommandListener} does. */
    public static void say(ICommandSender sender, ICommand command, boolean broadcast, String key, Object... args) {
        if (broadcast) {
            CommandBase.notifyCommandListener(sender, command, key, args);
        } else {
            sender.sendMessage(new TextComponentTranslation(key, args));
        }
    }

    /** 26.3's command result: what {@code /execute store result} would read. */
    public static void result(ICommandSender sender, int value) {
        sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, value);
    }

    /** An element's name in a message: an entity's display name, or the text of anything else. */
    public static ITextComponent name(Object element) {
        if (element instanceof Entity) {
            return ((Entity) element).getDisplayName();
        }
        if (element instanceof ITextComponent) {
            return (ITextComponent) element;
        }
        return new TextComponentString(String.valueOf(element));
    }

    /** 26.3's {@code ComponentUtils.formatList}: the items joined by ", ". */
    public static ITextComponent list(Collection<?> items) {
        ITextComponent out = new TextComponentString("");
        boolean first = true;
        for (Object o : items) {
            if (!first) {
                out.appendText(", ");
            }
            out.appendSibling(name(o));
            first = false;
        }
        return out;
    }
}
