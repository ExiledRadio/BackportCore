package com.exiledradio.backportcore.selftest.command;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.gamerules.GameRuleNames;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.GameRules;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fml.common.Loader;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * 1.21.11's game rule names (gamerules/GameRuleNames, P96, command/GameRuleCommand): either name sets the one value,
 * from code and from {@code /gamerule}; what {@code /gamerule} suggests and answers with; {@code level.dat} keeps the
 * old names; the fire radius; and a paired mod rule when one is installed.
 */
public final class GameRuleNamesTests {

    private GameRuleNamesTests() {
    }

    public static void schedule() {
        then(1, "game rule names: one value under both names (P96)", world -> code());
        then(1, "game rule names: fire_spread_radius_around_player", world -> fire());
        then(1, "game rule names: level.dat keeps the old names", GameRuleNamesTests::levelDat);
        then(1, "game rule names: /gamerule", GameRuleNamesTests::command);
        then(1, "game rule names: paired mod rules", GameRuleNamesTests::paired);
    }

    private static void code() {
        check("game rule names: P96 applied", "applied".equals(Asm.state("P96")), Asm.state("P96"));
        GameRules rules = new GameRules();
        rules.setOrCreateGameRule("advance_time", "false");
        check("game rule names: advance_time sets doDaylightCycle", !rules.getBoolean("doDaylightCycle") && "false".equals(rules.getString("doDaylightCycle")));
        rules.setOrCreateGameRule("doDaylightCycle", "true");
        check("game rule names: doDaylightCycle sets advance_time and minecraft:advance_time",
                rules.getBoolean("advance_time") && "true".equals(rules.getString("minecraft:advance_time")));
        rules.setOrCreateGameRule("minecraft:random_tick_speed", "7");
        check("game rule names: a number through its qualified name", rules.getInt("randomTickSpeed") == 7 && rules.getInt("random_tick_speed") == 7);
        check("game rule names: hasRule and areSameType through the current name", rules.hasRule("keep_inventory")
                && rules.areSameType("keep_inventory", GameRules.ValueType.BOOLEAN_VALUE)
                && rules.areSameType("respawn_radius", GameRules.ValueType.NUMERICAL_VALUE) && !rules.hasRule("no_such_rule"));
        rules.setOrCreateGameRule("elytra_movement_check", "false");
        check("game rule names: elytra_movement_check is disableElytraMovementCheck turned around",
                rules.getBoolean("disableElytraMovementCheck") && !rules.getBoolean("elytra_movement_check")
                        && "false".equals(rules.getString("elytra_movement_check")));
        rules.setOrCreateGameRule("disableElytraMovementCheck", "false");
        check("game rule names: and back", rules.getBoolean("elytra_movement_check"));
        List<String> ids = Arrays.asList(rules.getRules());
        check("game rule names: stored once, under the old name", ids.contains("doDaylightCycle") && !ids.contains("advance_time")
                && !ids.contains("minecraft:advance_time"), ids);
        rules.addGameRule("keep_inventory", "true", GameRules.ValueType.BOOLEAN_VALUE);
        check("game rule names: a mod adding keep_inventory gets keepInventory, its value kept", !rules.getBoolean("keepInventory")
                && !Arrays.asList(rules.getRules()).contains("keep_inventory"));
        rules.addGameRule("spawn_phantoms", "false", GameRules.ValueType.BOOLEAN_VALUE);
        check("game rule names: a mod adding spawn_phantoms to a world without it adds doInsomnia", rules.hasRule("doInsomnia")
                && !rules.getBoolean("doInsomnia") && !rules.getBoolean("spawn_phantoms"));
        check("game rule names: the names", "advance_time".equals(GameRuleNames.currentOf("doDaylightCycle"))
                && "spawn_phantoms".equals(GameRuleNames.currentOf("doInsomnia")) && GameRuleNames.currentOf("spawnChunkRadius") == null
                && GameRuleNames.currentOf("gameLoopFunction") == null && GameRuleNames.currentOf("pvp") == null
                && "doMobSpawning".equals(GameRuleNames.storedName("minecraft:spawn_mobs")));
    }

    private static void fire() {
        GameRules rules = new GameRules();
        check("game rule names: 1.12.2's fire ticks anywhere (-1)", GameRuleNames.fireSpreadRadius(rules) == -1 && rules.getInt(GameRuleNames.FIRE) == -1
                && rules.hasRule(GameRuleNames.FIRE) && rules.areSameType(GameRuleNames.FIRE, GameRules.ValueType.NUMERICAL_VALUE));
        rules.setOrCreateGameRule(GameRuleNames.FIRE, "0");
        check("game rule names: radius 0 is doFireTick off", !rules.getBoolean("doFireTick") && "0".equals(rules.getString(GameRuleNames.FIRE)));
        rules.setOrCreateGameRule("doFireTick", "true");
        rules.addGameRule(GameRuleNames.FIRE_AWAY, "false", GameRules.ValueType.BOOLEAN_VALUE);
        check("game rule names: with 1.21.5's rule, 128 by default", GameRuleNames.fireSpreadRadius(rules) == 128);
        rules.setOrCreateGameRule("minecraft:" + GameRuleNames.FIRE, "-1");
        check("game rule names: -1 is allowFireTicksAwayFromPlayer", rules.getBoolean(GameRuleNames.FIRE_AWAY) && rules.getInt(GameRuleNames.FIRE) == -1);
        rules.setOrCreateGameRule(GameRuleNames.FIRE, "48");
        check("game rule names: another radius is kept", !rules.getBoolean(GameRuleNames.FIRE_AWAY) && rules.getBoolean("doFireTick")
                && rules.getInt(GameRuleNames.FIRE) == 48 && rules.getInt(GameRuleNames.FIRE_RADIUS_KEY) == 48);
        rules.setOrCreateGameRule(GameRuleNames.FIRE, "-5");
        check("game rule names: under -1 changes nothing", rules.getInt(GameRuleNames.FIRE) == 48);
    }

    private static void levelDat(WorldServer world) {
        GameRules rules = world.getGameRules();
        String before = rules.getString("doDaylightCycle");
        String mobsBefore = rules.getString("doMobSpawning");
        try {
            rules.setOrCreateGameRule("advance_time", "false");
            rules.setOrCreateGameRule("spawn_mobs", "false");
            NBTTagCompound nbt = world.getWorldInfo().cloneNBTCompound(null);
            NBTTagCompound saved = nbt.getCompoundTag("GameRules");
            check("game rule names: level.dat has doDaylightCycle=false, no advance_time", "false".equals(saved.getString("doDaylightCycle"))
                    && "false".equals(saved.getString("doMobSpawning")) && !saved.hasKey("advance_time") && !saved.hasKey("minecraft:advance_time"),
                    saved);
            WorldInfo reloaded = new WorldInfo(nbt);
            GameRules back = reloaded.getGameRulesInstance();
            check("game rule names: read back, both names have it", !back.getBoolean("doDaylightCycle") && !back.getBoolean("advance_time")
                    && !back.getBoolean("spawn_mobs"));
            // A level.dat edited without the family: the old name decides.
            saved.setString("doDaylightCycle", "true");
            GameRules edited = new WorldInfo(nbt).getGameRulesInstance();
            check("game rule names: a value changed without the family reads through the new name", edited.getBoolean("advance_time"));
        } finally {
            rules.setOrCreateGameRule("doDaylightCycle", before);
            rules.setOrCreateGameRule("doMobSpawning", mobsBefore);
        }
    }

    private static void command(WorldServer world) {
        MinecraftServer server = world.getMinecraftServer();
        GameRules rules = server.getWorld(0).getGameRules();
        String before = rules.getString("doDaylightCycle");
        CommandTests.Recorder op = new CommandTests.Recorder(server, 4, null);
        try {
            GameRuleNames.showCurrentForTests(Boolean.TRUE);
            op.run("gamerule advance_time false");
            check("game rule names: /gamerule advance_time false", !rules.getBoolean("doDaylightCycle"), op.keys);
            op.run("gamerule doDaylightCycle true");
            check("game rule names: the old name typed still works", rules.getBoolean("advance_time"), op.keys);
            op.run("gamerule minecraft:advance_time");
            String answer = op.lines.isEmpty() ? "" : op.lines.get(0).getUnformattedText();
            check("game rule names: /gamerule minecraft:advance_time answers with advance_time",
                    answer.contains("advance_time") && !answer.contains("doDaylightCycle") && answer.contains("true"), answer);
            op.run("gamerule doDaylightCycle");
            answer = op.lines.isEmpty() ? "" : op.lines.get(0).getUnformattedText();
            check("game rule names: the old name's answer is under its current name", answer.contains("advance_time"), answer);
            op.run("gamerule random_tick_speed -1");
            check("game rule names: 1.21.11's bounds (random_tick_speed from 0)", rules.getInt("randomTickSpeed") != -1, op.keys);
            List<String> all = server.getTabCompletions(op, "/gamerule ", null, false);
            check("game rule names: suggestions are the current names, with minecraft:",
                    all.contains("advance_time") && all.contains("minecraft:advance_time") && all.contains("keep_inventory")
                            && all.contains(GameRuleNames.FIRE) && all.contains("gameLoopFunction") && !all.contains("doDaylightCycle")
                            && !all.contains("keepInventory") && !all.contains("doFireTick"), all);
            List<String> adv = server.getTabCompletions(op, "/gamerule adv", null, false);
            check("game rule names: completing adv", adv.contains("advance_time") && adv.contains("advance_weather") && adv.size() == 2, adv);
            List<String> values = server.getTabCompletions(op, "/gamerule advance_time ", null, false);
            check("game rule names: a current boolean's values", values.contains("true") && values.contains("false"), values);
            op.run("gamerule");
            answer = op.lines.isEmpty() ? "" : op.lines.get(0).getUnformattedText();
            check("game rule names: the list has the current names", answer.contains("advance_time") && !answer.contains("doDaylightCycle"), answer);
            GameRuleNames.showCurrentForTests(Boolean.FALSE);
            all = server.getTabCompletions(op, "/gamerule ", null, false);
            check("game rule names: before 1.21.11, the old names", all.contains("doDaylightCycle") && !all.contains("advance_time"), all);
            op.run("gamerule advance_time false");
            check("game rule names: and the new ones still work", !rules.getBoolean("doDaylightCycle"), op.keys);
        } finally {
            GameRuleNames.showCurrentForTests(null);
            rules.setOrCreateGameRule("doDaylightCycle", before);
        }
    }

    /** Every rule another mod added under a current name (Farmer's Future Delight 1.6.1's minecraft:*), or paired. */
    private static void paired(WorldServer world) {
        Map<String, String> pairs = new java.util.TreeMap<String, String>();
        for (Map.Entry<String, String> e : GameRuleNames.paired().entrySet()) {
            pairs.put(e.getKey(), e.getKey());
        }
        for (Map.Entry<String, String> e : GameRuleNames.addedUnderCurrentNames().entrySet()) {
            if (!e.getValue().startsWith("com.exiledradio.backportcore.selftest.")) {
                pairs.put(e.getKey(), e.getValue());
            }
        }
        if (pairs.isEmpty()) {
            check("game rule names: no other mod adds a current rule here (" + Loader.instance().getModList().size() + " mods)", true);
            return;
        }
        GameRules rules = world.getGameRules();
        for (String name : pairs.keySet()) {
            String stored = GameRuleNames.storedName(name);
            if (!rules.hasRule(stored) || GameRuleNames.FIRE.equals(GameRuleNames.shownNameAlways(name))) {
                continue;
            }
            String before = rules.getString(stored);
            try {
                boolean bool = rules.areSameType(stored, GameRules.ValueType.BOOLEAN_VALUE);
                String v = bool ? String.valueOf(!rules.getBoolean(name)) : String.valueOf(rules.getInt(name) + 1);
                rules.setOrCreateGameRule(name, v);
                GameRuleNames.Alias a = GameRuleNames.alias(name);
                String expectOld = a != null && a.inverted ? String.valueOf(!Boolean.parseBoolean(v)) : v;
                check("game rule names: " + name + " (" + pairs.get(name) + ") sets " + stored, v.equals(rules.getString(name))
                        && expectOld.equals(rules.getString(stored)), rules.getString(stored));
            } finally {
                rules.setOrCreateGameRule(stored, before);
            }
        }
    }
}
