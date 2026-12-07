package com.exiledradio.backportcore.command;

import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.command.CommandException;
import net.minecraft.command.CommandXP;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

/**
 * 1.13's {@code /experience} (and {@code /xp}) as 26.3 has it, beside 1.12.2's {@code /xp <amount>[L] [<player>]}
 * (setting {@code commands.modernSyntax}):
 * <ul>
 * <li>{@code add <targets> <amount> [points|levels]}: points by default; a negative amount takes points or levels
 * away.</li>
 * <li>{@code set <targets> <amount> [points|levels]}: 0 or more; points must stay under what the current level needs
 * ("Cannot set experience points above the maximum points for the player's current level").</li>
 * <li>{@code query <target> points|levels}.</li>
 * </ul>
 * 26.3's messages and results. A first word other than add, set or query runs 1.12.2's command unchanged.
 */
public final class ExperienceCommand extends CommandXP {

    private final String name;

    /** @param name {@code experience} or {@code xp}: Core registers both, as 26.3's {@code xp} redirects. */
    public ExperienceCommand(String name) {
        this.name = name;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.experience.usage";
    }

    private static boolean modern(String[] args) {
        return args.length > 0 && ("add".equals(args[0]) || "set".equals(args[0]) || "query".equals(args[0]));
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        // The modern form takes its own selectors (one message for all targets).
        return !modern(args) && super.isUsernameIndex(args, index);
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (!modern(args)) {
            super.execute(server, sender, args);
            return;
        }
        String verb = args[0];
        if ("query".equals(verb)) {
            if (args.length != 3) {
                throw new WrongUsageException(getUsage(sender));
            }
            EntityPlayerMP player = Args.player(server, sender, args[1]);
            boolean levels = levels(args[2], sender);
            int value = levels ? player.experienceLevel : MathHelper.floor(player.experience * (float) player.xpBarCap());
            Responses.say(sender, this, false, "commands.experience.query." + (levels ? "levels" : "points"), player.getDisplayName(), value);
            Responses.result(sender, value);
            return;
        }
        if (args.length < 3 || args.length > 4) {
            throw new WrongUsageException(getUsage(sender));
        }
        List<EntityPlayerMP> players = Args.players(server, sender, args[1]);
        boolean set = "set".equals(verb);
        int amount = set ? Args.intArg(args[2], 0, Integer.MAX_VALUE) : Args.intArg(args[2]);
        boolean levels = args.length == 4 && levels(args[3], sender);
        String type = levels ? "levels" : "points";
        Responses<EntityPlayerMP> tracker = new Responses<EntityPlayerMP>();
        for (EntityPlayerMP player : players) {
            if (!set) {
                if (levels) {
                    player.addExperienceLevel(amount);
                } else {
                    givePoints(player, amount);
                }
                tracker.track(player);
            } else if (levels) {
                player.addExperienceLevel(amount - player.experienceLevel);
                tracker.track(player);
            } else if (amount >= player.xpBarCap()) {
                tracker.track(player, false);
            } else {
                player.experience = (float) amount / (float) player.xpBarCap();
                player.addExperienceLevel(0); // resends the bar
                tracker.track(player);
            }
        }
        CommandException invalid = set && !levels ? new CommandException("commands.experience.set.points.invalid") : null;
        String key = "commands.experience." + verb + "." + type + ".success";
        tracker.send(sender, this, invalid, true, key + ".single", key + ".multiple", who -> new Object[] {amount, who});
    }

    /** The {@code points|levels} word (a literal in 26.3). */
    private boolean levels(String word, ICommandSender sender) throws CommandException {
        if ("levels".equals(word)) {
            return true;
        }
        if ("points".equals(word)) {
            return false;
        }
        throw new WrongUsageException(getUsage(sender));
    }

    /**
     * 26.3's {@code Player.giveExperiencePoints}: a negative amount takes points away, dropping levels as needed.
     * 1.12.2's {@code addExperience} only counts up.
     */
    static void givePoints(EntityPlayer player, int amount) {
        if (amount >= 0) {
            player.addExperience(amount);
            return;
        }
        player.addScore(amount);
        player.experience += (float) amount / (float) player.xpBarCap();
        player.experienceTotal = MathHelper.clamp(player.experienceTotal + amount, 0, Integer.MAX_VALUE);
        while (player.experience < 0.0F) {
            float points = player.experience * (float) player.xpBarCap();
            if (player.experienceLevel > 0) {
                player.addExperienceLevel(-1);
                player.experience = 1.0F + points / (float) player.xpBarCap();
            } else {
                player.addExperienceLevel(-1);
                player.experience = 0.0F;
            }
        }
        player.addExperienceLevel(0);
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (!Presentation.isAtLeast("1.13")) {
            return super.getTabCompletions(server, sender, args, targetPos);
        }
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "add", "set", "query");
        }
        if (!modern(args)) {
            return super.getTabCompletions(server, sender, args, targetPos);
        }
        if (args.length == 2) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if ("query".equals(args[0]) ? args.length == 3 : args.length == 4) {
            return getListOfStringsMatchingLastWord(args, "points", "levels");
        }
        return Collections.emptyList();
    }
}
