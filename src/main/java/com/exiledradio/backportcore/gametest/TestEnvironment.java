package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.BackportCore;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.command.FunctionObject;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.GameRules;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 1.21.5's {@code TestEnvironmentDefinition} ({@code data/<ns>/test_environment/}): what a batch of tests sets up before
 * it runs and puts back after. Types: {@code all_of}, {@code game_rules} (1.12.2's rule names), {@code time_of_day},
 * {@code weather} and {@code function} (1.12.2's functions). Since Core 1.8.0.
 */
public abstract class TestEnvironment {

    /** The id it was registered under, or null for one written inside a test instance. */
    @Nullable
    ResourceLocation id;

    abstract void setup(WorldServer world);

    void teardown(WorldServer world) {
    }

    /** Today's {@code Holder.getRegisteredName}: the id, or {@code [unregistered]}. */
    public String registeredName() {
        return this.id == null ? "[unregistered]" : this.id.toString();
    }

    /** @return the definition the JSON describes: an id of a registered one, or one written out */
    @Nullable
    static TestEnvironment read(JsonElement json, Function<ResourceLocation, TestEnvironment> registered) {
        if (json.isJsonPrimitive()) {
            return registered.apply(new ResourceLocation(json.getAsString()));
        }
        JsonObject o = json.getAsJsonObject();
        String type = new ResourceLocation(o.get("type").getAsString()).toString();
        switch (type) {
            case "minecraft:all_of": {
                List<TestEnvironment> all = new ArrayList<TestEnvironment>();
                for (JsonElement e : o.getAsJsonArray("definitions")) {
                    TestEnvironment d = read(e, registered);
                    if (d == null) {
                        throw new IllegalArgumentException("Unknown test environment " + e);
                    }
                    all.add(d);
                }
                return new AllOf(all);
            }
            case "minecraft:game_rules":
                return new GameRuleSet(entries(o.getAsJsonArray("bool_rules")), entries(o.getAsJsonArray("int_rules")));
            case "minecraft:time_of_day":
                return new TimeOfDay(o.get("time").getAsInt());
            case "minecraft:weather":
                return new Weather(o.get("weather").getAsString());
            case "minecraft:function":
                return new Functions(o.has("setup") ? new ResourceLocation(o.get("setup").getAsString()) : null,
                        o.has("teardown") ? new ResourceLocation(o.get("teardown").getAsString()) : null);
            default:
                throw new IllegalArgumentException("Unknown test environment type " + type);
        }
    }

    private static List<String[]> entries(@Nullable JsonArray array) {
        List<String[]> out = new ArrayList<String[]>();
        if (array != null) {
            for (JsonElement e : array) {
                JsonObject o = e.getAsJsonObject();
                out.add(new String[] {o.get("rule").getAsString(), o.get("value").getAsString()});
            }
        }
        return out;
    }

    static final class AllOf extends TestEnvironment {
        final List<TestEnvironment> definitions;

        AllOf(List<TestEnvironment> definitions) {
            this.definitions = definitions;
        }

        @Override
        void setup(WorldServer world) {
            for (TestEnvironment d : this.definitions) {
                d.setup(world);
            }
        }

        @Override
        void teardown(WorldServer world) {
            for (TestEnvironment d : this.definitions) {
                d.teardown(world);
            }
        }
    }

    /** Booleans and integers alike: 1.12.2 keeps every rule as text. Teardown puts each back to its default. */
    static final class GameRuleSet extends TestEnvironment {
        final List<String[]> rules = new ArrayList<String[]>();

        GameRuleSet(List<String[]> bools, List<String[]> ints) {
            this.rules.addAll(bools);
            this.rules.addAll(ints);
        }

        @Override
        void setup(WorldServer world) {
            GameRules rules = world.getGameRules();
            for (String[] r : this.rules) {
                if (rules.hasRule(r[0])) {
                    rules.setOrCreateGameRule(r[0], r[1]);
                }
            }
        }

        @Override
        void teardown(WorldServer world) {
            GameRules rules = world.getGameRules();
            GameRules defaults = new GameRules();
            for (String[] r : this.rules) {
                if (rules.hasRule(r[0]) && defaults.hasRule(r[0])) {
                    rules.setOrCreateGameRule(r[0], defaults.getString(r[0]));
                }
            }
        }
    }

    static final class TimeOfDay extends TestEnvironment {
        final int time;

        TimeOfDay(int time) {
            this.time = time;
        }

        @Override
        void setup(WorldServer world) {
            world.setWorldTime(this.time);
        }
    }

    static final class Weather extends TestEnvironment {
        final String weather;

        Weather(String weather) {
            this.weather = weather;
        }

        @Override
        void setup(WorldServer world) {
            WorldInfo info = world.getWorldInfo();
            boolean clear = "clear".equals(this.weather);
            info.setCleanWeatherTime(clear ? 100000 : 0);
            info.setRainTime(clear ? 0 : 100000);
            info.setThunderTime(clear ? 0 : 100000);
            info.setRaining(!clear);
            info.setThundering("thunder".equals(this.weather));
        }

        /** Today's {@code resetWeatherCycle}. */
        @Override
        void teardown(WorldServer world) {
            WorldInfo info = world.getWorldInfo();
            info.setCleanWeatherTime(0);
            info.setRainTime(0);
            info.setRaining(false);
            info.setThunderTime(0);
            info.setThundering(false);
        }
    }

    static final class Functions extends TestEnvironment {
        @Nullable
        final ResourceLocation setup;
        @Nullable
        final ResourceLocation teardown;

        Functions(@Nullable ResourceLocation setup, @Nullable ResourceLocation teardown) {
            this.setup = setup;
            this.teardown = teardown;
        }

        @Override
        void setup(WorldServer world) {
            run(world, this.setup);
        }

        @Override
        void teardown(WorldServer world) {
            run(world, this.teardown);
        }

        private static void run(WorldServer world, @Nullable ResourceLocation id) {
            if (id == null) {
                return;
            }
            MinecraftServer server = world.getMinecraftServer();
            FunctionObject f = server == null ? null : server.getFunctionManager().getFunction(id);
            if (f == null) {
                BackportCore.LOGGER.error("Test Batch failed for non-existent function {}", id);
                return;
            }
            server.getFunctionManager().execute(f, server);
        }
    }
}
