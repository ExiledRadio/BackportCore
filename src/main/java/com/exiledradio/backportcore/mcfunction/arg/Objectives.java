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
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.util.ArrayList;

import javax.annotation.Nullable;

/**
 * Scoreboard objectives as arguments, and the score reads and writes {@code execute} and {@code scoreboard} share.
 *
 * <p>Today's objective names have no length limit; 1.12.2's scoreboard refuses names over 16 characters (and its save
 * would not load one). A longer name gets a short stand-in ({@code bc.} and a hash), kept per world in
 * {@code data/backportcore_objectives.dat}, with the long name as its display name: every lookup here goes through
 * {@link #find}, so packs only ever see their own names.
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

    /** Long names to their 1.12.2 stand-ins, per world. */
    public static final class Names extends WorldSavedData {
        static final String NAME = "backportcore_objectives";
        NBTTagCompound map = new NBTTagCompound();

        public Names(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            map = nbt.getCompoundTag("names");
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            nbt.setTag("names", map);
            return nbt;
        }
    }

    static Names names(@Nullable MinecraftServer server) {
        if (server == null) {
            server = FMLCommonHandler.instance().getMinecraftServerInstance();
        }
        WorldServer w = server.getWorld(0);
        Names n = (Names) w.getMapStorage().getOrLoadData(Names.class, Names.NAME);
        if (n == null) {
            n = new Names(Names.NAME);
            w.getMapStorage().setData(Names.NAME, n);
        }
        return n;
    }

    /** The 1.12.2 name an objective of today's name has, or null when a long name has none yet. */
    @Nullable
    public static String internal(@Nullable MinecraftServer server, String name) {
        if (name.length() <= 16) {
            return name;
        }
        Names n = names(server);
        if (n.map.hasKey(name)) {
            return n.map.getString(name);
        }
        return null;
    }

    /** An objective by today's name, or null. */
    @Nullable
    public static ScoreObjective find(Scoreboard b, @Nullable MinecraftServer server, String name) {
        String in = internal(server, name);
        return in == null ? null : b.getObjective(in);
    }

    /** Today's name of an objective. */
    public static String name(ScoreObjective o) {
        if (o.getName().startsWith("bc.")) {
            Names n = names(null);
            for (String key : n.map.getKeySet()) {
                if (n.map.getString(key).equals(o.getName())) {
                    return key;
                }
            }
        }
        return o.getName();
    }

    /** Adds an objective under today's name, with a stand-in when 1.12.2 would refuse it. */
    public static ScoreObjective create(Scoreboard b, MinecraftServer server, String name, IScoreCriteria criteria) {
        if (name.length() <= 16) {
            return b.addScoreObjective(name, criteria);
        }
        Names n = names(server);
        String in = n.map.hasKey(name) ? n.map.getString(name) : null;
        if (in == null || b.getObjective(in) != null) {
            String base = "bc." + Long.toString(name.hashCode() & 0xFFFFFFFFL, 36);
            in = base;
            for (int i = 0; b.getObjective(in) != null || taken(n, in); i++) {
                in = base + Integer.toString(i, 36);
            }
            n.map.setString(name, in);
            n.markDirty();
        }
        ScoreObjective o = b.addScoreObjective(in, criteria);
        o.setDisplayName(name);
        return o;
    }

    private static boolean taken(Names n, String in) {
        for (String key : n.map.getKeySet()) {
            if (n.map.getString(key).equals(in)) {
                return true;
            }
        }
        return false;
    }

    /** Forgets a removed objective's stand-in. */
    public static void forget(MinecraftServer server, ScoreObjective o) {
        Names n = names(server);
        for (String key : new ArrayList<String>(n.map.getKeySet())) {
            if (n.map.getString(key).equals(o.getName())) {
                n.map.removeTag(key);
                n.markDirty();
            }
        }
    }

    public static ScoreObjective get(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        String id = ctx.getArgument(name, String.class);
        ScoreObjective o = find(board(ctx.getSource()), ctx.getSource().server, id);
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
