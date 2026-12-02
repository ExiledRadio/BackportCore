package com.exiledradio.backportcore.command;

import com.exiledradio.backportcore.gamerules.GameRuleNames;
import com.exiledradio.backportcore.gamerules.GameRuleTable;

import net.minecraft.command.CommandException;
import net.minecraft.command.CommandGameRule;
import net.minecraft.command.CommandResultStats;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.GameRules;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * 1.12.2's {@code /gamerule} with 1.21.11's names ({@link GameRuleNames}): it suggests, lists and answers with each
 * rule's current name while they are shown, takes the old and the current names (and {@code minecraft:advance_time}),
 * checks a number against the rule's bounds as 1.21.11's {@code IntegerArgument} does, and tells other mods of a
 * change under the rule's stored (old) name, so vanilla's {@code reducedDebugInfo} packet and Forge's
 * {@code GameRuleChangeEvent} listeners see the name they know. 1.12.2's list (no arguments) and its errors stay.
 *
 * <p>Game Drops - Backport turns on 26.3's messages through {@link #modernMessages}: "Game rule %s is currently set
 * to %s", "Game rule %s is now set to %s" (sent to operators), and the error "Game rule %s is already set to %s".
 * Since Core 1.6.0 (Game Drops - Backport had its own before).
 */
public final class GameRuleCommand extends CommandGameRule {

    private static volatile BooleanSupplier messages = () -> false;

    /** For Game Drops - Backport: while {@code on} answers true, 26.3's messages. */
    public static void modernMessages(BooleanSupplier on) {
        messages = on;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        GameRules rules = server.getWorld(0).getGameRules();
        if (args.length == 0) {
            sender.sendMessage(new TextComponentString(joinNiceStringFromCollection(GameRuleNames.shownNames(rules, false))));
            return;
        }
        boolean modern = messages.getAsBoolean();
        String typed = args[0];
        String shown = GameRuleNames.shownName(typed);
        if (args.length == 1) {
            if (!rules.hasRule(typed)) {
                throw new CommandException("commands.gamerule.norule", typed);
            }
            String value = rules.getString(typed);
            if (modern) {
                sender.sendMessage(new TextComponentTranslation("commands.gamerule.query", shown, value));
            } else {
                sender.sendMessage(new TextComponentString(shown).appendText(" = ").appendText(value));
            }
            sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, result(rules, typed, modern));
            return;
        }
        String value = buildString(args, 1);
        if (rules.areSameType(typed, GameRules.ValueType.BOOLEAN_VALUE) && !"true".equals(value) && !"false".equals(value)) {
            throw new CommandException("commands.generic.boolean.invalid", value);
        }
        if (GameRuleNames.showCurrent() && rules.areSameType(typed, GameRules.ValueType.NUMERICAL_VALUE)) {
            int[] bounds = bounds(typed);
            parseInt(value, bounds[0], bounds[1]);
        }
        if (modern && rules.hasRule(typed) && rules.getString(typed).equals(value)) {
            throw new CommandException("commands.gamerule.not_set", shown, value);
        }
        rules.setOrCreateGameRule(typed, value);
        notifyChange(rules, typed, server);
        sender.setCommandStat(CommandResultStats.Type.QUERY_RESULT, result(rules, typed, modern));
        notifyCommandListener(sender, this, modern ? "commands.gamerule.set" : "commands.gamerule.success", shown, value);
    }

    /** {@code notifyGameRuleChange} under the stored name(s) of a rule set under any of its names. */
    public static void notifyChange(GameRules rules, String typed, MinecraftServer server) {
        String stored = GameRuleNames.storedName(typed);
        notifyGameRuleChange(rules, stored, server);
        if (GameRuleNames.DO_FIRE_TICK.equals(stored) && !GameRuleNames.DO_FIRE_TICK.equals(typed) && rules.hasRule(GameRuleNames.FIRE_AWAY)) {
            notifyGameRuleChange(rules, GameRuleNames.FIRE_AWAY, server);
        }
    }

    /** 26.3's {@code getCommandResult} (a boolean is 1 or 0); 1.12.2's {@code getInt} otherwise. */
    private static int result(GameRules rules, String typed, boolean modern) {
        if (modern && rules.areSameType(typed, GameRules.ValueType.BOOLEAN_VALUE)) {
            return rules.getBoolean(typed) ? 1 : 0;
        }
        return rules.getInt(typed);
    }

    /** 1.21.11's bounds of a number rule ({@code GameRuleTable}'s, or -1 and up for the fire radius). */
    private static int[] bounds(String typed) {
        if (GameRuleNames.FIRE.equals(GameRuleNames.shownNameAlways(typed))) {
            return new int[] {-1, Integer.MAX_VALUE};
        }
        GameRuleTable.Rule rule = GameRuleTable.known(GameRuleNames.storedName(typed));
        return rule == null || !rule.numeric ? new int[] {Integer.MIN_VALUE, Integer.MAX_VALUE} : new int[] {rule.min, rule.max};
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, GameRuleNames.shownNames(server.getWorld(0).getGameRules(), true));
        }
        if (args.length == 2) {
            return super.getTabCompletions(server, sender, args, targetPos);
        }
        return Collections.emptyList();
    }
}
