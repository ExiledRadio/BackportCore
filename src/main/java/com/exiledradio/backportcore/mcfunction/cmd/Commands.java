package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.mcfunction.Source;

import net.minecraft.entity.Entity;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;

import java.util.Collection;
import java.util.function.Predicate;

/**
 * Every command of today's engine. Each family registers its tree here.
 *
 * @since 1.9.0
 */
public final class Commands {

    private Commands() {
    }

    public static void registerAll(CommandDispatcher<Source> d) {
        FunctionCommands.register(d);
        ChatCommands.register(d);
        EntityCommands.register(d);
        WorldCommands.register(d);
        DataCommands.register(d);
        ExecuteCommands.register(d);
        ScoreCommands.register(d);
        BossbarCommands.register(d);
        ItemCommands.register(d);
        PlaceCommands.register(d);
        AdvancementCommands.register(d);
        PostEffectCommands.register(d);
    }

    /** Today's permission checks: {@code requires(level(2))}. */
    public static Predicate<Source> level(int l) {
        return s -> s.hasLevel(l);
    }

    /** An English message with {@code %s} filled in (the engine's feedback; 1.12.2's clients lack today's keys). */
    public static ITextComponent msg(String format, Object... args) {
        boolean parts = false;
        for (Object a : args) {
            parts |= a instanceof ITextComponent;
        }
        if (parts) {
            // No key of that name: 1.12.2 formats the text itself, keeping each part's style and hover.
            return new TextComponentTranslation(format, args);
        }
        return new TextComponentString(String.format(format, args));
    }

    /** A name in brackets, what its section-sign codes color ending with it. */
    public static String bracket(String name) {
        String n = name;
        while (n.endsWith("§r")) {
            n = n.substring(0, n.length() - 2);
        }
        return "[" + n + (n.indexOf('§') >= 0 ? "§r" : "") + "]";
    }

    /** Today's way of naming targets in feedback: the one name, or "N entities". */
    public static String targets(Collection<? extends Entity> list, String plural) {
        return list.size() == 1 ? list.iterator().next().getName() : list.size() + " " + plural;
    }
}
