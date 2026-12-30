package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.brigadier.LiteralMessage;
import com.exiledradio.backportcore.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.DynamicCommandExceptionType;
import com.exiledradio.backportcore.brigadier.exceptions.SimpleCommandExceptionType;

/**
 * Today's command errors, in English (the engine runs pack functions, whose errors go to the log; 1.12.2's clients have
 * no translations for them).
 *
 * @since 1.9.0
 */
public final class Errors {

    private Errors() {
    }

    public static SimpleCommandExceptionType simple(String text) {
        return new SimpleCommandExceptionType(new LiteralMessage(text));
    }

    public static DynamicCommandExceptionType dynamic(String format) {
        return new DynamicCommandExceptionType(a -> new LiteralMessage(String.format(format, a)));
    }

    public static Dynamic2CommandExceptionType dynamic2(String format) {
        return new Dynamic2CommandExceptionType((a, b) -> new LiteralMessage(String.format(format, a, b)));
    }

    public static final SimpleCommandExceptionType NOT_ENTITY = simple("An entity is required to run this command here");
    public static final SimpleCommandExceptionType NOT_PLAYER = simple("A player is required to run this command here");
    public static final SimpleCommandExceptionType NO_ENTITIES = simple("No entity was found");
    public static final SimpleCommandExceptionType NO_PLAYERS = simple("No player was found");
    public static final SimpleCommandExceptionType TOO_MANY_ENTITIES = simple("Only one entity is allowed, but the provided selector allows more than one");
    public static final SimpleCommandExceptionType TOO_MANY_PLAYERS = simple("Only one player is allowed, but the provided selector allows more than one");
    public static final SimpleCommandExceptionType ONLY_PLAYERS = simple("Only players may be affected by this command, but the provided selector "
            + "includes entities");
    public static final SimpleCommandExceptionType SELECTOR_NOT_ALLOWED = simple("Selector not allowed");
    public static final SimpleCommandExceptionType POS_UNLOADED = simple("That position is not loaded");
    public static final SimpleCommandExceptionType POS_OUT_OF_WORLD = simple("That position is out of this world!");
    public static final SimpleCommandExceptionType POS_INCOMPLETE = simple("Incomplete (expected 3 coordinates)");
    public static final SimpleCommandExceptionType POS_INCOMPLETE2 = simple("Incomplete (expected 2 coordinates)");
    public static final SimpleCommandExceptionType POS_MIXED = simple("Cannot mix world & local coordinates (everything must either use ^ or not)");
    public static final DynamicCommandExceptionType UNKNOWN_ID = dynamic("Unknown id: %s");
    public static final DynamicCommandExceptionType UNKNOWN_ITEM = dynamic("Unknown item '%s'");
    public static final DynamicCommandExceptionType UNKNOWN_BLOCK = dynamic("Unknown block type '%s'");
    public static final DynamicCommandExceptionType UNKNOWN_ENTITY = dynamic("Unknown entity: %s");
    public static final DynamicCommandExceptionType UNKNOWN_FUNCTION = dynamic("Unknown function '%s'");
    public static final DynamicCommandExceptionType UNKNOWN_TAG = dynamic("Unknown tag '%s'");
    public static final DynamicCommandExceptionType UNKNOWN_OBJECTIVE = dynamic("Unknown scoreboard objective '%s'");
    public static final DynamicCommandExceptionType UNKNOWN_TEAM = dynamic("Unknown team '%s'");
    public static final DynamicCommandExceptionType UNKNOWN_DIMENSION = dynamic("Unknown dimension '%s'");
    public static final DynamicCommandExceptionType UNKNOWN_EFFECT = dynamic("Unknown effect: %s");
    public static final DynamicCommandExceptionType UNKNOWN_ENCHANTMENT = dynamic("Unknown enchantment: %s");
    public static final DynamicCommandExceptionType UNKNOWN_PARTICLE = dynamic("Unknown particle: %s");
    public static final DynamicCommandExceptionType UNKNOWN_SOUND = dynamic("Unknown sound: %s");
    public static final DynamicCommandExceptionType UNKNOWN_ATTRIBUTE = dynamic("Unknown attribute: %s");
    public static final DynamicCommandExceptionType UNKNOWN_PREDICATE = dynamic("Unknown predicate: %s");
    public static final DynamicCommandExceptionType UNKNOWN_LOOT_TABLE = dynamic("Unknown loot table: %s");
    public static final DynamicCommandExceptionType UNKNOWN_GAMERULE = dynamic("Unknown game rule: %s");
    public static final DynamicCommandExceptionType INVALID_ID = dynamic("Invalid ID: %s");
    public static final SimpleCommandExceptionType EXPECTED_ID = simple("Expected an ID");
    public static final SimpleCommandExceptionType FAILED = simple("The command failed");
    public static final SimpleCommandExceptionType NOTHING_CHANGED = simple("Nothing changed");
}
