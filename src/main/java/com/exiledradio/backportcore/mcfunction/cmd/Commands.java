package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.mcfunction.Source;

import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;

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
        Object[] text = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            text[i] = args[i] instanceof ITextComponent ? ((ITextComponent) args[i]).getUnformattedText() : args[i];
        }
        return new TextComponentString(String.format(format, text));
    }

    /** Today's way of naming targets in feedback: the one name, or "N entities". */
    public static String targets(java.util.Collection<? extends net.minecraft.entity.Entity> list, String plural) {
        return list.size() == 1 ? list.iterator().next().getName() : list.size() + " " + plural;
    }
}
