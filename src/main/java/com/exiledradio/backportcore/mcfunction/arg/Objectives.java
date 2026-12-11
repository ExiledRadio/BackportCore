package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;

import net.minecraft.scoreboard.IScoreCriteria;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;

import javax.annotation.Nullable;

/**
 * Scoreboard objectives as arguments, and the score reads and writes {@code execute} and {@code scoreboard} share.
 *
 * @since 1.9.0
 */
public final class Objectives {

    public static final DynamicCommandExceptionType UNKNOWN = Errors.dynamic("Unknown scoreboard objective '%s'");
    public static final SimpleCommandExceptionType READ_ONLY = Errors.simple("That objective is read-only");
    public static final DynamicCommandExceptionType NO_VALUE = Errors.dynamic("Can't get value of %s; none is set");

    private Objectives() {
    }

    public static ArgumentType<String> objective() {
        return r -> {
            String s = Ids.readWord(r);
            if (s.isEmpty()) {
                throw Errors.simple("Expected an objective").createWithContext(r);
            }
            return s;
        };
    }

    public static Scoreboard board(Source s) {
        return s.server.getWorld(0).getScoreboard();
    }

    public static ScoreObjective get(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        String id = ctx.getArgument(name, String.class);
        ScoreObjective o = board(ctx.getSource()).getObjective(id);
        if (o == null) {
            throw UNKNOWN.create(id);
        }
        return o;
    }

    /** An objective {@code /scoreboard players set} and {@code execute store} may write: not a read-only criterion. */
    public static ScoreObjective writable(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        ScoreObjective o = get(ctx, name);
        if (o.getCriteria().isReadOnly()) {
            throw READ_ONLY.create();
        }
        return o;
    }

    /** @return the score, or null when the holder has none in the objective */
    @Nullable
    public static Integer value(Scoreboard b, String holder, ScoreObjective o) {
        if (!b.entityHasObjective(holder, o)) {
            return null;
        }
        Score s = b.getOrCreateScore(holder, o);
        return s.getScorePoints();
    }

    public static void set(Scoreboard b, String holder, ScoreObjective o, int value) {
        b.getOrCreateScore(holder, o).setScorePoints(value);
    }

    static boolean readOnly(IScoreCriteria c) {
        return c.isReadOnly();
    }
}
