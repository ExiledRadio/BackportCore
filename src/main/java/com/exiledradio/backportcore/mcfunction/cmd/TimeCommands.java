package com.exiledradio.backportcore.mcfunction.cmd;

import com.exiledradio.backportcore.brigadier.CommandDispatcher;
import com.exiledradio.backportcore.brigadier.LiteralMessage;
import com.exiledradio.backportcore.brigadier.arguments.FloatArgumentType;
import com.exiledradio.backportcore.brigadier.builder.ArgumentBuilder;
import com.exiledradio.backportcore.brigadier.builder.LiteralArgumentBuilder;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.arg.Dimensions;
import com.exiledradio.backportcore.mcfunction.arg.Ids;
import com.exiledradio.backportcore.mcfunction.arg.Misc;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.exiledradio.backportcore.mcfunction.Engine.argument;
import static com.exiledradio.backportcore.mcfunction.Engine.literal;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.level;
import static com.exiledradio.backportcore.mcfunction.cmd.Commands.msg;

/**
 * {@code /time}, every version's form in one tree.
 * <ul>
 *     <li>1.13-1.21.11: {@code set day|noon|night|midnight|<time>}, {@code add}, {@code query daytime|gametime|day}.</li>
 *     <li>26.1's world clocks (read from 26.1's command tree and {@code TimeCommand}): {@code query time|gametime},
 *     {@code query <timeline> [repetition]}, {@code set <time marker>}, {@code pause}, {@code resume},
 *     {@code rate <rate>}, and each under {@code of <clock>}.</li>
 * </ul>
 * A bare word that names both keeps its older meaning ({@code query day} is the day count, {@code set day} is 1000);
 * the namespaced id ({@code minecraft:day}) is 26.1's timeline or time marker. 1.12.2 has one clock: the world time,
 * which 26.1's {@code minecraft:overworld} and {@code minecraft:the_end} clocks both read here. Timelines and their time
 * markers are 26.1's own plus any a pack adds ({@code data/<ns>/timeline/}).
 *
 * @since 1.9.0
 */
public final class TimeCommands {

    static final DynamicCommandExceptionType NO_DEFAULT_CLOCK = Errors.dynamic("There is no default clock in dimension %s");
    static final Dynamic2CommandExceptionType WRONG_TIMELINE = new Dynamic2CommandExceptionType(
            (a, b) -> new LiteralMessage("Timeline " + a + " is not valid for clock " + b));
    static final Dynamic2CommandExceptionType NO_MARKER = new Dynamic2CommandExceptionType(
            (a, b) -> new LiteralMessage("Time marker " + a + " does not exist for clock " + b));
    static final DynamicCommandExceptionType UNKNOWN_TIMELINE = Errors.dynamic("Unknown timeline: %s");
    static final DynamicCommandExceptionType UNKNOWN_CLOCK = Errors.dynamic("Unknown world clock: %s");

    static final String OVERWORLD = "minecraft:overworld";
    static final String THE_END = "minecraft:the_end";

    /** A timeline: its clock, its period (0 for none) and its time markers. */
    static final class Timeline {
        final String clock;
        final int period;
        final Map<String, Integer> markers = new LinkedHashMap<String, Integer>();

        Timeline(String clock, int period) {
            this.clock = clock;
            this.period = period;
        }
    }

    /** 26.1's built-in timelines (data/minecraft/timeline in the 26.1 jar). */
    private static final Map<String, Timeline> BUILT_IN = new LinkedHashMap<String, Timeline>();

    static {
        Timeline day = new Timeline(OVERWORLD, 24000);
        day.markers.put("minecraft:day", 1000);
        day.markers.put("minecraft:midnight", 18000);
        day.markers.put("minecraft:night", 13000);
        day.markers.put("minecraft:noon", 6000);
        day.markers.put("minecraft:roll_village_siege", 18000);
        day.markers.put("minecraft:wake_up_from_sleep", 0);
        BUILT_IN.put("minecraft:day", day);
        BUILT_IN.put("minecraft:moon", new Timeline(OVERWORLD, 192000));
        BUILT_IN.put("minecraft:villager_schedule", new Timeline(OVERWORLD, 24000));
        BUILT_IN.put("minecraft:early_game", new Timeline(OVERWORLD, 0));
    }

    private TimeCommands() {
    }

    // ---- timelines

    @Nullable
    static Timeline timeline(String id) {
        PackFiles.Found f = PackFiles.find(new String[] {"timeline"}, id);
        if (f != null && f.json.isJsonObject()) {
            return read(f.json.getAsJsonObject());
        }
        return BUILT_IN.get(id);
    }

    private static Timeline read(JsonObject o) {
        String clock = o.has("clock") ? ResourceIds.full(o.get("clock").getAsString()) : OVERWORLD;
        Timeline t = new Timeline(clock, o.has("period_ticks") ? o.get("period_ticks").getAsInt() : 0);
        if (o.has("time_markers") && o.get("time_markers").isJsonObject()) {
            for (Map.Entry<String, JsonElement> m : o.getAsJsonObject("time_markers").entrySet()) {
                JsonElement v = m.getValue();
                int ticks = v.isJsonObject() ? v.getAsJsonObject().get("ticks").getAsInt() : v.getAsInt();
                t.markers.put(ResourceIds.full(m.getKey()), ticks);
            }
        }
        return t;
    }

    /** A time marker of this clock: its ticks and period, from any timeline that has it. */
    @Nullable
    static int[] marker(String clock, String id) {
        Map<String, Timeline> all = new LinkedHashMap<String, Timeline>(BUILT_IN);
        for (Map.Entry<ResourceLocation, PackFiles.Found> e : PackFiles.all(new String[] {"timeline"}).entrySet()) {
            if (e.getValue().json.isJsonObject()) {
                all.put(e.getKey().toString(), read(e.getValue().json.getAsJsonObject()));
            }
        }
        for (Timeline t : all.values()) {
            if (t.clock.equals(clock) && t.markers.containsKey(id)) {
                return new int[] {t.markers.get(id), t.period};
            }
        }
        return null;
    }

    // ---- clocks

    /** Each clock's rate, kept with the world (1.12.2's doDaylightCycle is the pause). */
    public static final class Clocks extends WorldSavedData {
        static final String NAME = "backportcore_clocks";
        float rate = 1F;
        double carry;

        public Clocks(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            rate = nbt.hasKey("rate") ? nbt.getFloat("rate") : 1F;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            nbt.setFloat("rate", rate);
            return nbt;
        }

        static Clocks get(MinecraftServer server) {
            WorldServer w = server.getWorld(0);
            Clocks c = (Clocks) w.getMapStorage().getOrLoadData(Clocks.class, NAME);
            if (c == null) {
                c = new Clocks(NAME);
                w.getMapStorage().setData(NAME, c);
            }
            return c;
        }
    }

    /** Each server tick: a clock rate other than 1 moves the time by the difference. */
    public static void tick(MinecraftServer server) {
        WorldServer w = server.getWorld(0);
        if (w == null || !w.getGameRules().getBoolean("doDaylightCycle")) {
            return;
        }
        Clocks c = Clocks.get(server);
        if (c.rate == 1F) {
            return;
        }
        c.carry += c.rate - 1F;
        long whole = (long) c.carry;
        if (whole != 0) {
            c.carry -= whole;
            add(server, whole);
        }
    }

    static long ticks(MinecraftServer server) {
        return server.getWorld(0).getWorldTime();
    }

    static void setTicks(MinecraftServer server, long ticks) {
        for (WorldServer w : server.worlds) {
            w.setWorldTime(ticks);
        }
    }

    static void add(MinecraftServer server, long ticks) {
        setTicks(server, ticks(server) + ticks);
    }

    /** The dimension's default clock, as 26.1 has one in the overworld and the End. */
    static String defaultClock(Source s) throws CommandSyntaxException {
        int dim = s.world.provider.getDimension();
        if (dim == 0) {
            return OVERWORLD;
        }
        if (dim == 1) {
            return THE_END;
        }
        throw NO_DEFAULT_CLOCK.create(Dimensions.name(s.world));
    }

    static String clockArg(CommandContext<Source> ctx) throws CommandSyntaxException {
        String id = ResourceIds.full(Ids.id(ctx, "clock").toString());
        if (!id.equals(OVERWORLD) && !id.equals(THE_END) && PackFiles.find(new String[] {"world_clock"}, id) == null) {
            throw UNKNOWN_CLOCK.create(id);
        }
        return id;
    }

    @FunctionalInterface
    interface ClockGetter {
        String get(CommandContext<Source> ctx) throws CommandSyntaxException;
    }

    // ---- registration

    public static void register(CommandDispatcher<Source> d) {
        ClockGetter def = ctx -> defaultClock(ctx.getSource());
        LiteralArgumentBuilder<Source> time = literal("time");
        time.requires(level(2));
        LiteralArgumentBuilder<Source> set = literal("set");
        set.then(literal("day").executes(ctx -> setDayTime(ctx.getSource(), 1000)))
                .then(literal("noon").executes(ctx -> setDayTime(ctx.getSource(), 6000)))
                .then(literal("night").executes(ctx -> setDayTime(ctx.getSource(), 13000)))
                .then(literal("midnight").executes(ctx -> setDayTime(ctx.getSource(), 18000)));
        LiteralArgumentBuilder<Source> query = literal("query");
        query.then(literal("daytime").executes(ctx -> queryTime(ctx.getSource(), (int) (ticks(ctx.getSource().server) % 24000))))
                .then(literal("day").executes(ctx -> queryTime(ctx.getSource(), (int) (ticks(ctx.getSource().server) / 24000 % Integer.MAX_VALUE))))
                .then(literal("gametime").executes(ctx -> {
                    int t = wrap(ctx.getSource().world.getTotalWorldTime());
                    ctx.getSource().success(msg("The game time is %s tick(s)", t), false);
                    return t;
                }));
        clockNodes(time, set, query, def);
        time.then(literal("of").then(clockNodes(argument("clock", Ids.id()), literal("set"), literal("query"), TimeCommands::clockArg)));
        d.register(time);
    }

    /** 26.1's {@code addClockNodes}: set, add, query, pause, resume and rate of one clock. */
    private static <T extends ArgumentBuilder<Source, T>> T clockNodes(T node, ArgumentBuilder<Source, ?> set, ArgumentBuilder<Source, ?> query,
            ClockGetter clock) {
        set.then(argument("time", Misc.time(0)).executes(ctx -> setTotal(ctx, clock.get(ctx), ctx.getArgument("time", Integer.class))))
                .then(argument("timemarker", Ids.id()).executes(ctx -> setMarker(ctx, clock.get(ctx), ResourceIds.full(Ids.id(ctx, "timemarker").toString()))));
        query.then(literal("time").executes(ctx -> {
            String c = clock.get(ctx);
            int t = wrap(ticks(ctx.getSource().server));
            ctx.getSource().success(msg("Clock %s is at %s tick(s)", c, t), false);
            return t;
        })).then(argument("timeline", Ids.id())
                .executes(ctx -> queryTimeline(ctx, clock.get(ctx), false))
                .then(literal("repetition").executes(ctx -> queryTimeline(ctx, clock.get(ctx), true))));
        node.then(set);
        node.then(literal("add").then(argument("time", Misc.time(Integer.MIN_VALUE)).executes(ctx -> {
            String c = clock.get(ctx);
            add(ctx.getSource().server, ctx.getArgument("time", Integer.class));
            int t = wrap(ticks(ctx.getSource().server));
            ctx.getSource().success(msg("Set %s to %s tick(s)", c, t), true);
            return t;
        })));
        node.then(query);
        node.then(literal("pause").executes(ctx -> pause(ctx, clock.get(ctx), true)));
        node.then(literal("resume").executes(ctx -> pause(ctx, clock.get(ctx), false)));
        node.then(literal("rate").then(argument("rate", FloatArgumentType.floatArg(1.0E-5F, 1000F)).executes(ctx -> {
            String c = clock.get(ctx);
            float rate = FloatArgumentType.getFloat(ctx, "rate");
            Clocks k = Clocks.get(ctx.getSource().server);
            k.rate = rate;
            k.carry = 0;
            k.markDirty();
            ctx.getSource().success(msg("Clock %s will now advance at %sx normal rate", c, rate), true);
            return wrap(ticks(ctx.getSource().server));
        })));
        return node;
    }

    static int wrap(long t) {
        return (int) (t % Integer.MAX_VALUE);
    }

    private static int setDayTime(Source s, int time) {
        // the older forms keep the day count
        long day = ticks(s.server) / 24000L;
        setTicks(s.server, day * 24000L + time);
        s.success(msg("Set the time to %s", time), true);
        return time % 24000;
    }

    /** {@code time set <ticks>}, as Core's engine has done since 1.9.0 for every version's packs. */
    private static int setTotal(CommandContext<Source> ctx, String clock, int time) {
        return setDayTime(ctx.getSource(), time);
    }

    private static int setMarker(CommandContext<Source> ctx, String clock, String marker) throws CommandSyntaxException {
        Source s = ctx.getSource();
        int[] m = marker(clock, marker);
        if (m == null) {
            throw NO_MARKER.create(marker, clock);
        }
        long total = ticks(s.server);
        long to;
        if (m[1] <= 0) {
            to = m[0];
        } else {
            // ClockTimeMarker.resolveTimeToMoveTo: forward to the next time the marker comes round
            long d = m[0] - total % m[1];
            to = total + (d > 0 ? d : m[1] + d);
        }
        setTicks(s.server, to);
        s.success(msg("Set %s to time marker %s", clock, marker), true);
        return wrap(to);
    }

    private static int queryTimeline(CommandContext<Source> ctx, String clock, boolean repetitions) throws CommandSyntaxException {
        String id = ResourceIds.full(Ids.id(ctx, "timeline").toString());
        Timeline t = timeline(id);
        if (t == null) {
            throw UNKNOWN_TIMELINE.create(id);
        }
        if (!t.clock.equals(clock)) {
            throw WRONG_TIMELINE.create(clock, id);
        }
        long total = ticks(ctx.getSource().server);
        long value = repetitions ? (t.period <= 0 ? 0 : total / t.period) : (t.period <= 0 ? total : total % t.period);
        ctx.getSource().success(repetitions ? msg("Timeline %s has passed %s repetition(s)", id, value) : msg("Timeline %s is at %s tick(s)", id, value),
                false);
        return wrap(value);
    }

    private static int pause(CommandContext<Source> ctx, String clock, boolean pause) {
        MinecraftServer server = ctx.getSource().server;
        server.getWorld(0).getGameRules().setOrCreateGameRule("doDaylightCycle", pause ? "false" : "true");
        ctx.getSource().success(msg(pause ? "Paused clock %s" : "Resumed clock %s", clock), true);
        return 1;
    }

    private static int queryTime(Source s, int value) {
        s.success(msg("The time is %s", value), false);
        return value;
    }
}
