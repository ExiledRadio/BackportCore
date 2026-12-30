package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Today's {@code entity} argument (one or many, players only or not), {@code score_holder} and {@code game_profile}.
 *
 * @since 1.9.0
 */
public final class EntityArg implements ArgumentType<Selector> {

    final boolean single;
    final boolean players;

    private EntityArg(boolean single, boolean players) {
        this.single = single;
        this.players = players;
    }

    public static EntityArg entity() {
        return new EntityArg(true, false);
    }

    public static EntityArg entities() {
        return new EntityArg(false, false);
    }

    public static EntityArg player() {
        return new EntityArg(true, true);
    }

    public static EntityArg players() {
        return new EntityArg(false, true);
    }

    @Override
    public Selector parse(StringReader r) throws CommandSyntaxException {
        int start = r.getCursor();
        Selector s = Selector.read(r);
        if (single && s.many() && !s.limitGiven) {
            r.setCursor(start);
            throw (players ? Errors.TOO_MANY_PLAYERS : Errors.TOO_MANY_ENTITIES).createWithContext(r);
        }
        if (single && s.limit > 1) {
            r.setCursor(start);
            throw (players ? Errors.TOO_MANY_PLAYERS : Errors.TOO_MANY_ENTITIES).createWithContext(r);
        }
        if (players && s.includesEntities && s.playerName == null && !s.self) {
            r.setCursor(start);
            throw Errors.ONLY_PLAYERS.createWithContext(r);
        }
        return s;
    }

    public static Entity getEntity(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        List<Entity> found = ctx.getArgument(name, Selector.class).find(ctx.getSource());
        if (found.isEmpty()) {
            throw Errors.NO_ENTITIES.create();
        }
        if (found.size() > 1) {
            throw Errors.TOO_MANY_ENTITIES.create();
        }
        return found.get(0);
    }

    public static Collection<Entity> getEntities(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        List<Entity> found = getOptionalEntities(ctx, name);
        if (found.isEmpty()) {
            throw Errors.NO_ENTITIES.create();
        }
        return found;
    }

    public static List<Entity> getOptionalEntities(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        return ctx.getArgument(name, Selector.class).find(ctx.getSource());
    }

    public static EntityPlayerMP getPlayer(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        List<EntityPlayerMP> found = players(ctx, name);
        if (found.size() != 1) {
            throw found.isEmpty() ? Errors.NO_PLAYERS.create() : Errors.TOO_MANY_PLAYERS.create();
        }
        return found.get(0);
    }

    public static Collection<EntityPlayerMP> getPlayers(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        List<EntityPlayerMP> found = players(ctx, name);
        if (found.isEmpty()) {
            throw Errors.NO_PLAYERS.create();
        }
        return found;
    }

    public static List<EntityPlayerMP> players(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        List<EntityPlayerMP> out = new ArrayList<EntityPlayerMP>();
        for (Entity e : ctx.getArgument(name, Selector.class).find(ctx.getSource())) {
            if (e instanceof EntityPlayerMP) {
                out.add((EntityPlayerMP) e);
            }
        }
        return out;
    }

    // ---- score holders

    /** A score holder: {@code *}, a selector, or any name. */
    public static final class Holder {
        final Selector selector;
        final String name;
        final boolean all;

        Holder(Selector selector, String name, boolean all) {
            this.selector = selector;
            this.name = name;
            this.all = all;
        }

        /**
         * @param tracked every name the scoreboard tracks, for {@code *}
         */
        public Collection<String> names(Source s, Supplier<Collection<String>> tracked) throws CommandSyntaxException {
            if (all) {
                return tracked.get();
            }
            if (selector != null) {
                Set<String> out = new LinkedHashSet<String>();
                for (Entity e : selector.find(s)) {
                    out.add(Selector.holderName(e));
                }
                if (out.isEmpty()) {
                    throw Errors.NO_ENTITIES.create();
                }
                return out;
            }
            return Collections.singleton(name);
        }
    }

    public static ArgumentType<Holder> holder(boolean many) {
        return r -> {
            if (r.canRead() && r.peek() == '@') {
                int start = r.getCursor();
                Selector s = Selector.read(r);
                if (!many && s.limit > 1) {
                    r.setCursor(start);
                    throw Errors.simple("Only one entity is allowed, but the provided selector allows more than one").createWithContext(r);
                }
                return new Holder(s, null, false);
            }
            String name = Ids.readWord(r);
            if (name.equals("*")) {
                return new Holder(null, null, true);
            }
            if (name.isEmpty()) {
                throw Errors.simple("Expected a score holder").createWithContext(r);
            }
            // A UUID names that entity, as a selector would.
            try {
                UUID.fromString(name);
                Selector s = Selector.read(new StringReader(name));
                return new Holder(s, null, false);
            } catch (IllegalArgumentException e) {
                return new Holder(null, name, false);
            }
        };
    }

    public static Collection<String> holders(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        return ctx.getArgument(name, Holder.class).names(ctx.getSource(), () -> trackedNames(ctx.getSource()));
    }

    public static String holder(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        Collection<String> names = holders(ctx, name);
        if (names.size() != 1) {
            throw Errors.TOO_MANY_ENTITIES.create();
        }
        return names.iterator().next();
    }

    static Collection<String> trackedNames(Source s) {
        return new ArrayList<String>(s.server.getWorld(0).getScoreboard().getObjectiveNames());
    }

    /** Names that hold a score in the objective, for {@code *} with an objective. */
    public static Collection<String> namesWithScore(Source s, ScoreObjective o) {
        List<String> out = new ArrayList<String>();
        for (Score score : s.server.getWorld(0).getScoreboard().getSortedScores(o)) {
            out.add(score.getPlayerName());
        }
        return out;
    }

    static <T> List<T> map(Collection<Entity> in, Function<Entity, T> f) {
        List<T> out = new ArrayList<T>();
        for (Entity e : in) {
            out.add(f.apply(e));
        }
        return out;
    }
}
