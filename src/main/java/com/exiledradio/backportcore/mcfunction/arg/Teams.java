package com.exiledradio.backportcore.mcfunction.arg;

import com.google.gson.JsonPrimitive;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.FMLCommonHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;

/**
 * Team names as today's packs write them. 1.12.2's scoreboard refuses team names over 16 characters, and its clients
 * read no more: a longer name gets a short stand-in ({@code bc.} and a hash), kept per world in
 * {@code data/backportcore_teams.dat}, as {@link Objectives} does for objectives.
 *
 * @since 1.9.0
 */
public final class Teams {

    private Teams() {
    }

    /** Long names to their 1.12.2 stand-ins, per world. */
    public static final class Names extends WorldSavedData {
        static final String NAME = "backportcore_teams";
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

    /** The 1.12.2 name of a team of today's name: itself when short, its stand-in, or the name itself when it has none. */
    public static String internal(@Nullable MinecraftServer server, String name) {
        if (name.length() <= 16) {
            return name;
        }
        Names n = names(server);
        return n.map.hasKey(name) ? n.map.getString(name) : name;
    }

    /** A stand-in for a new team's long name, saved. */
    public static String claim(Scoreboard b, @Nullable MinecraftServer server, String name) {
        if (name.length() <= 16) {
            return name;
        }
        Names n = names(server);
        if (n.map.hasKey(name)) {
            return n.map.getString(name);
        }
        String base = "bc." + Long.toString(name.hashCode() & 0xFFFFFFFFL, 36);
        String in = base;
        for (int i = 0; b.getTeam(in) != null || taken(n, in); i++) {
            in = base + Integer.toString(i, 36);
        }
        n.map.setString(name, in);
        n.markDirty();
        return in;
    }

    private static boolean taken(Names n, String in) {
        for (String key : n.map.getKeySet()) {
            if (n.map.getString(key).equals(in)) {
                return true;
            }
        }
        return false;
    }

    /** Forgets the stand-ins of teams that no longer exist. */
    public static void prune(Scoreboard b, @Nullable MinecraftServer server) {
        Names n = names(server);
        for (String key : new ArrayList<String>(n.map.getKeySet())) {
            if (b.getTeam(n.map.getString(key)) == null) {
                n.map.removeTag(key);
                n.markDirty();
            }
        }
    }

    @Nullable
    public static ScorePlayerTeam find(Scoreboard b, @Nullable MinecraftServer server, String name) {
        return b.getTeam(internal(server, name));
    }

    /** Today's name of a team. */
    public static String name(Team t) {
        String in = t.getName();
        if (in.startsWith("bc.")) {
            Names n = names(null);
            for (String key : n.map.getKeySet()) {
                if (n.map.getString(key).equals(in)) {
                    return key;
                }
            }
        }
        return in;
    }

    /** Whether a team is the one of today's name. */
    public static boolean is(@Nullable Team t, String name) {
        return t != null && (t.getName().equals(name) || name.length() > 16 && t.getName().equals(internal(null, name)));
    }

    /**
     * Rewrites {@code /team} arguments for Core's {@code /team}: the team name to its stand-in, and a new long-named
     * team's display name to its full name (cut to the 32 characters 1.12.2 keeps) when the pack gives none.
     */
    public static String args(Scoreboard b, MinecraftServer server, String args) {
        String[] words = args.split(" ", 3);
        if (words.length < 2 || words[1].length() <= 16) {
            return args;
        }
        String verb = words[0];
        String name = words[1];
        String in = verb.equals("add") ? claim(b, server, name) : internal(server, name);
        String tail = words.length > 2 ? " " + words[2] : "";
        if (verb.equals("add") && tail.isEmpty()) {
            tail = " " + new JsonPrimitive(name.length() > 32 ? name.substring(0, 32) : name);
        }
        return verb + " " + in + tail;
    }
}
