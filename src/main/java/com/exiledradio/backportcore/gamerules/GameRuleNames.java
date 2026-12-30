package com.exiledradio.backportcore.gamerules;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.world.GameRules;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1.21.11's game rule names (25w44a's {@code GameRuleRegistryFix}: {@code doDaylightCycle} became
 * {@code minecraft:advance_time}, and so on) as aliases of 1.12.2's: patch P96 (docs/PATCHES.md) starts each of
 * {@code GameRules}' name methods ({@code getString}, {@code getBoolean}, {@code getInt}, {@code hasRule},
 * {@code areSameType}, {@code setOrCreateGameRule}, {@code addGameRule}) with
 * {@code if (GameRuleNames.isAlias(name)) return GameRuleNames.<method>(this, name, ...);}, and the hook asks the same
 * {@code GameRules} for the old name. So the rule is stored once, under its old name, and either name reads and sets
 * that one value: {@code getBoolean("doDaylightCycle")} from any mod or vanilla's own code reads what
 * {@code /gamerule advance_time false} set, and {@code level.dat}, command blocks and functions keep the old names
 * (a world still opens without the family, with its values).
 *
 * <p>The names are 1.21.11's, unqualified ({@code advance_time}) or qualified ({@code minecraft:advance_time}) as
 * 26.3's {@code /gamerule} takes them. Two are turned around ({@code raids} is {@code !disableRaids},
 * {@code elytra_movement_check} is {@code !disableElytraMovementCheck}, and {@code player_movement_check}); one joins
 * two old rules: {@code fire_spread_radius_around_player} is 0 while {@code doFireTick} is off, -1 while fire ticks
 * anywhere ({@code allowFireTicksAwayFromPlayer} on, or no Tricky Trials), else the radius (128 by default), stored as
 * {@link #FIRE_RADIUS_KEY} only once someone sets another radius.
 *
 * <p>Typed names always work. What {@code /gamerule} suggests, lists and answers with follows the look version
 * ({@link #showCurrent()}): from 1.21.11 on, the current name of every rule that has one; an old name stays only when
 * current Java has no rule for it ({@code spawnChunkRadius}, {@code gameLoopFunction}, other mods' rules), so
 * {@code doFireTick} and {@code allowFireTicksAwayFromPlayer} show as {@code fire_spread_radius_around_player}.
 * Since Core 1.6.0.
 */
public final class GameRuleNames {

    /** The 1.21.11 look version, which renamed the rules. */
    public static final String SINCE = "1.21.11";
    /** 26.3's namespace on the qualified names. */
    public static final String NAMESPACE = "minecraft:";

    public static final String FIRE = "fire_spread_radius_around_player";
    public static final String DO_FIRE_TICK = "doFireTick";
    public static final String FIRE_AWAY = "allowFireTicksAwayFromPlayer";
    /** A radius other than 0, -1 and 128, where Core keeps it (in {@code level.dat} too). */
    public static final String FIRE_RADIUS_KEY = "fireSpreadRadiusAroundPlayer";
    public static final int FIRE_DEFAULT = 128;

    /** One current name. */
    public static final class Alias {
        /** 1.21.11's id, unqualified. */
        public final String current;
        /** 1.12.2-era name the value is stored under (null for {@link #FIRE}, which has two). */
        @Nullable
        public final String old;
        /** On means the old rule is false. */
        public final boolean inverted;

        Alias(String current, @Nullable String old, boolean inverted) {
            this.current = current;
            this.old = old;
            this.inverted = inverted;
        }
    }

    /** By current name (unqualified and qualified). */
    private static final Map<String, Alias> BY_NAME = new HashMap<String, Alias>();
    /** Old name to its current one, in GameRuleRegistryFix's order. */
    private static final Map<String, String> CURRENT_OF = new LinkedHashMap<String, String>();
    /** Mods' own rules that are a current rule under another name (pairing, {@link #pair}). */
    private static final Map<String, String> PAIRED = new ConcurrentHashMap<String, String>();
    /** Rules another mod added under a current name: the name to the class that added it (for {@link #logCheck}). */
    private static final Map<String, String> ADDED = new ConcurrentHashMap<String, String>();
    private static volatile boolean checked;

    static {
        // 26.4-pre-1's GameRuleRegistryFix (unchanged since 1.21.11), minus pvp (the same name in both).
        alias("advance_time", "doDaylightCycle");
        alias("advance_weather", "doWeatherCycle");
        alias("allow_entering_nether_using_portals", "allowEnteringNetherUsingPortals");
        alias("block_drops", "doTileDrops");
        alias("block_explosion_drop_decay", "blockExplosionDropDecay");
        alias("command_block_output", "commandBlockOutput");
        alias("command_blocks_work", "commandBlocksEnabled");
        alias("drowning_damage", "drowningDamage");
        inverted("elytra_movement_check", "disableElytraMovementCheck");
        alias("ender_pearls_vanish_on_death", "enderPearlsVanishOnDeath");
        alias("entity_drops", "doEntityDrops");
        alias("fall_damage", "fallDamage");
        alias("fire_damage", "fireDamage");
        add(new Alias(FIRE, null, false));
        alias("forgive_dead_players", "forgiveDeadPlayers");
        alias("freeze_damage", "freezeDamage");
        alias("global_sound_events", "globalSoundEvents");
        alias("immediate_respawn", "doImmediateRespawn");
        alias("keep_inventory", "keepInventory");
        alias("lava_source_conversion", "lavaSourceConversion");
        alias("limited_crafting", "doLimitedCrafting");
        alias("locator_bar", "locatorBar");
        alias("log_admin_commands", "logAdminCommands");
        alias("max_block_modifications", "commandModificationBlockLimit");
        alias("max_command_forks", "maxCommandForkCount");
        alias("max_command_sequence_length", "maxCommandChainLength");
        alias("max_entity_cramming", "maxEntityCramming");
        alias("max_minecart_speed", "minecartMaxSpeed");
        alias("max_snow_accumulation_height", "snowAccumulationHeight");
        alias("mob_drops", "doMobLoot");
        alias("mob_explosion_drop_decay", "mobExplosionDropDecay");
        alias("mob_griefing", "mobGriefing");
        alias("natural_health_regeneration", "naturalRegeneration");
        inverted("player_movement_check", "disablePlayerMovementCheck");
        alias("players_nether_portal_creative_delay", "playersNetherPortalCreativeDelay");
        alias("players_nether_portal_default_delay", "playersNetherPortalDefaultDelay");
        alias("players_sleeping_percentage", "playersSleepingPercentage");
        alias("projectiles_can_break_blocks", "projectilesCanBreakBlocks");
        inverted("raids", "disableRaids");
        alias("random_tick_speed", "randomTickSpeed");
        alias("reduced_debug_info", "reducedDebugInfo");
        alias("respawn_radius", "spawnRadius");
        alias("send_command_feedback", "sendCommandFeedback");
        alias("show_advancement_messages", "announceAdvancements");
        alias("show_death_messages", "showDeathMessages");
        alias("spawn_mobs", "doMobSpawning");
        alias("spawn_monsters", "spawnMonsters");
        alias("spawn_patrols", "doPatrolSpawning");
        alias("spawn_phantoms", "doInsomnia");
        alias("spawn_wandering_traders", "doTraderSpawning");
        alias("spawn_wardens", "doWardenSpawning");
        alias("spawner_blocks_work", "spawnerBlocksEnabled");
        alias("spectators_generate_chunks", "spectatorsGenerateChunks");
        alias("spread_vines", "doVinesSpread");
        alias("tnt_explodes", "tntExplodes");
        alias("tnt_explosion_drop_decay", "tntExplosionDropDecay");
        alias("universal_anger", "universalAnger");
        alias("water_source_conversion", "waterSourceConversion");
        CURRENT_OF.put(DO_FIRE_TICK, FIRE);
        CURRENT_OF.put(FIRE_AWAY, FIRE);
        CURRENT_OF.put(FIRE_RADIUS_KEY, FIRE);
        // 1.20.5 to 1.21.10's other name for command_blocks_work.
        CURRENT_OF.put("enableCommandBlocks", "command_blocks_work");
    }

    private GameRuleNames() {
    }

    private static void alias(String current, String old) {
        add(new Alias(current, old, false));
    }

    private static void inverted(String current, String old) {
        add(new Alias(current, old, true));
    }

    private static void add(Alias alias) {
        BY_NAME.put(alias.current, alias);
        BY_NAME.put(NAMESPACE + alias.current, alias);
        if (alias.old != null) {
            CURRENT_OF.put(alias.old, alias.current);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Names
    // ------------------------------------------------------------------------------------------

    /** @return true while {@code /gamerule} shows 1.21.11's names (the look is 1.21.11 or later, and the setting is on) */
    public static boolean showCurrent() {
        Boolean forced = forcedForTests;
        if (forced != null) {
            return forced;
        }
        return CoreConfig.commands.gameRuleNames && Presentation.isAtLeast(SINCE);
    }

    @Nullable
    private static volatile Boolean forcedForTests;

    /** For the self-test: {@link #showCurrent()} answers this (null: as it would). */
    public static void showCurrentForTests(@Nullable Boolean shown) {
        forcedForTests = shown;
    }

    /** P96's test: is this a current name (unqualified or qualified), or a mod's rule paired with one? */
    public static boolean isAlias(@Nullable String name) {
        return name != null && (BY_NAME.containsKey(name) || (!PAIRED.isEmpty() && PAIRED.containsKey(name)));
    }

    /** @return the alias this current name is, or null */
    @Nullable
    public static Alias alias(String name) {
        Alias a = BY_NAME.get(name);
        if (a == null && !PAIRED.isEmpty()) {
            String to = PAIRED.get(name);
            a = to == null ? null : BY_NAME.get(to);
        }
        return a;
    }

    /** @return the current name (unqualified) of a 1.12.2-era name, or null when current Java has none */
    @Nullable
    public static String currentOf(String old) {
        return CURRENT_OF.get(old);
    }

    /** @return the old name a current one is stored under (itself for any other name; {@link #DO_FIRE_TICK} for fire) */
    public static String storedName(String name) {
        Alias a = alias(name);
        if (a == null) {
            return name;
        }
        return a.old != null ? a.old : DO_FIRE_TICK;
    }

    /**
     * The names {@code /gamerule} suggests and lists for a world's rules: with {@link #showCurrent()}, each old name
     * that has a current one becomes it (once), and the rest keep their own; without, the old names.
     *
     * @param qualified also the {@code minecraft:} forms, as 26.3's command tree has both
     */
    public static List<String> shownNames(GameRules rules, boolean qualified) {
        TreeSet<String> out = new TreeSet<String>();
        boolean current = showCurrent();
        for (String id : rules.getRules()) {
            if (PAIRED.containsKey(id)) {
                continue;
            }
            String now = current ? CURRENT_OF.get(id) : null;
            if (now == null) {
                if (!FIRE_RADIUS_KEY.equals(id)) {
                    out.add(id);
                }
                continue;
            }
            out.add(now);
            if (qualified) {
                out.add(NAMESPACE + now);
            }
        }
        return new ArrayList<String>(out);
    }

    /**
     * @return the name {@code /gamerule} answers with for a typed name: the current one while shown, else the name as
     *         typed (a turned-around rule's value belongs to its current name, so it is never answered as the old one)
     */
    public static String shownName(String typed) {
        return showCurrent() ? shownNameAlways(typed) : typed;
    }

    /** @return the current name of any name (old, current, qualified or paired), whatever is shown; else itself */
    public static String shownNameAlways(String typed) {
        Alias a = alias(typed);
        if (a != null) {
            return a.current;
        }
        String now = CURRENT_OF.get(typed);
        return now != null ? now : typed;
    }

    // ------------------------------------------------------------------------------------------
    // Pairing (another mod's own rule that is a current one)
    // ------------------------------------------------------------------------------------------

    /**
     * Makes another mod's rule {@code modRule} the same rule as the current one {@code current}: from then on
     * {@code modRule} reads and sets the value stored under {@code current}'s old name, as a current name does. Call
     * it before the mod adds its rule (pre-init or init). No installed mod needs it today (docs/COMMANDS.md): the ones
     * that add current rules use their exact 1.21.11 ids, which are aliases already.
     */
    public static void pair(String modRule, String current, String mod) {
        if (!BY_NAME.containsKey(current) || BY_NAME.containsKey(modRule) || CURRENT_OF.containsKey(modRule)) {
            throw new IllegalArgumentException(modRule + " -> " + current);
        }
        PAIRED.put(modRule, current);
        BackportCore.LOGGER.info("Backport check: game rule {} ({}) paired with {} ({})", modRule, mod, current, storedName(current));
    }

    /** @return the mod rules paired with current ones (for the self-test) */
    public static Map<String, String> paired() {
        return Collections.unmodifiableMap(PAIRED);
    }

    // ------------------------------------------------------------------------------------------
    // P96's hooks: this GameRules, under the old name
    // ------------------------------------------------------------------------------------------

    public static String getString(GameRules rules, String name) {
        Alias a = alias(name);
        if (a.old == null) {
            return String.valueOf(fireSpreadRadius(rules));
        }
        String v = rules.getString(a.old);
        return a.inverted ? invert(v) : v;
    }

    public static boolean getBoolean(GameRules rules, String name) {
        Alias a = alias(name);
        if (a.old == null) {
            return false;
        }
        boolean v = rules.getBoolean(a.old);
        return a.inverted != v;
    }

    public static int getInt(GameRules rules, String name) {
        Alias a = alias(name);
        if (a.old == null) {
            return fireSpreadRadius(rules);
        }
        return rules.getInt(a.old);
    }

    public static boolean hasRule(GameRules rules, String name) {
        return rules.hasRule(storedName(name));
    }

    public static boolean areSameType(GameRules rules, String name, GameRules.ValueType type) {
        Alias a = alias(name);
        if (a.old == null) {
            return type == GameRules.ValueType.NUMERICAL_VALUE;
        }
        return rules.areSameType(a.old, type);
    }

    public static void setOrCreateGameRule(GameRules rules, String name, String value) {
        Alias a = alias(name);
        if (a.old == null) {
            setFireSpreadRadius(rules, value);
            return;
        }
        rules.setOrCreateGameRule(a.old, a.inverted ? invert(value) : value);
    }

    /**
     * A mod adding a rule under a current name (or a paired one): the same rule as the old name, so a world that has
     * it keeps its value, and one that lacks it gets the old name with the mod's default.
     */
    public static void addGameRule(GameRules rules, String name, String value, GameRules.ValueType type) {
        Alias a = alias(name);
        String stored = storedName(name);
        if (!rules.hasRule(stored)) {
            if (a.old == null) {
                rules.addGameRule(DO_FIRE_TICK, "true", GameRules.ValueType.BOOLEAN_VALUE);
                setFireSpreadRadius(rules, value);
            } else {
                rules.addGameRule(a.old, a.inverted ? invert(value) : value, type);
            }
        }
        if (!ADDED.containsKey(name)) {
            ADDED.put(name, caller());
        }
    }

    /** The first class on the stack that is not GameRules or this one: who called addGameRule. */
    private static String caller() {
        for (StackTraceElement e : new Throwable().getStackTrace()) {
            String c = e.getClassName();
            if (!c.equals(GameRuleNames.class.getName()) && !c.equals("net.minecraft.world.GameRules")) {
                return c;
            }
        }
        return "unknown";
    }

    /** @return the rules other mods added under a current name, to the class that added each */
    public static Map<String, String> addedUnderCurrentNames() {
        return Collections.unmodifiableMap(ADDED);
    }

    /**
     * One {@code Backport check} line per game, at the first server start (the worlds are loaded, so every mod has
     * added its rules): whether the current names are shown, the rules other mods added under a current name (one rule
     * with the old name), the mod rules paired by hand, and the overworld's rules that keep their own name.
     */
    public static void logCheck(GameRules rules) {
        if (checked) {
            return;
        }
        checked = true;
        List<String> under = new ArrayList<String>();
        for (Map.Entry<String, String> e : new TreeMap<String, String>(ADDED).entrySet()) {
            under.add(e.getKey() + " (" + e.getValue() + ") = " + storedName(e.getKey()));
        }
        List<String> own = new ArrayList<String>();
        for (String id : rules.getRules()) {
            if (!CURRENT_OF.containsKey(id) && !"pvp".equals(id) && !PAIRED.containsKey(id)) {
                own.add(id);
            }
        }
        Collections.sort(own);
        BackportCore.LOGGER.info("Backport check: game rule names: 1.21.11's {}; added by other mods under a current name, one rule with the old name: {};"
                        + " paired: {}; keeping their own name (current Java has no rule for them): {}. Nothing to do.",
                showCurrent() ? "shown" : "taken but not shown (look before 1.21.11, or Game Rule Names off)",
                under.isEmpty() ? "none" : under, PAIRED.isEmpty() ? "none" : PAIRED, own.isEmpty() ? "none" : own);
    }

    private static String invert(String value) {
        if ("true".equals(value)) {
            return "false";
        }
        if ("false".equals(value)) {
            return "true";
        }
        return value;
    }

    // ------------------------------------------------------------------------------------------
    // fire_spread_radius_around_player
    // ------------------------------------------------------------------------------------------

    /**
     * 26.1's {@code fire_spread_radius_around_player} from 1.12.2's and 1.21.5's rules, as {@code GameRuleRegistryFix}
     * turns them into it: 0 while {@code doFireTick} is off, -1 (anywhere) while {@code allowFireTicksAwayFromPlayer}
     * is on or the world lacks it (1.12.2's fire ticks anywhere), else the radius set (128 by default).
     */
    public static int fireSpreadRadius(GameRules rules) {
        if (!rules.getBoolean(DO_FIRE_TICK)) {
            return 0;
        }
        if (!rules.hasRule(FIRE_AWAY) || rules.getBoolean(FIRE_AWAY)) {
            return -1;
        }
        if (rules.hasRule(FIRE_RADIUS_KEY)) {
            int r = rules.getInt(FIRE_RADIUS_KEY);
            if (r > 0) {
                return r;
            }
        }
        return FIRE_DEFAULT;
    }

    /** The old rules for a radius (a value that is not a whole number of -1 or more changes nothing). */
    static void setFireSpreadRadius(GameRules rules, String value) {
        int r;
        try {
            r = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return;
        }
        if (r < -1) {
            return;
        }
        if (r == 0) {
            rules.setOrCreateGameRule(DO_FIRE_TICK, "false");
            return;
        }
        rules.setOrCreateGameRule(DO_FIRE_TICK, "true");
        if (rules.hasRule(FIRE_AWAY)) {
            rules.setOrCreateGameRule(FIRE_AWAY, String.valueOf(r < 0));
        }
        if (r > 0 && (r != FIRE_DEFAULT || rules.hasRule(FIRE_RADIUS_KEY))) {
            if (rules.hasRule(FIRE_RADIUS_KEY)) {
                rules.setOrCreateGameRule(FIRE_RADIUS_KEY, String.valueOf(r));
            } else {
                rules.addGameRule(FIRE_RADIUS_KEY, String.valueOf(r), GameRules.ValueType.NUMERICAL_VALUE);
            }
        }
    }
}
