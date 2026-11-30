package com.exiledradio.backportcore.tweak;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * {@code /backporttweaks [system] [args]}, for pack makers checking their scripts: with no system, the systems
 * scripts can change and the mods applying them; with one, what each mod's part of it does now, such as
 * {@code /backporttweaks stonecutter minecraft:stone} or {@code /backporttweaks villagertrades minecraft:farmer/farmer 1}.
 * Operators only. Plain English, like CraftTweaker's own commands.
 */
public final class TweaksCommand extends CommandBase {

    @Override
    public String getName() {
        return "backporttweaks";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/backporttweaks [system] [item or career] [level]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            List<String> systems = RecipeTweaks.systems();
            if (systems.isEmpty()) {
                sender.sendMessage(new TextComponentString("No installed backport has a system scripts can change."));
                return;
            }
            for (String system : systems) {
                sender.sendMessage(new TextComponentString("mods.backport." + system + ": "
                        + String.join(", ", RecipeTweaks.handlers(system))));
            }
            return;
        }
        String system = RecipeTweaks.systemNamed(args[0]);
        if (system == null) {
            throw new WrongUsageException(getUsage(sender));
        }
        String[] rest = Arrays.copyOfRange(args, 1, args.length);
        for (Map.Entry<String, RecipeTweaks.Probe> entry : RecipeTweaks.probes(system).entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            List<String> lines = entry.getValue().describe(rest);
            sender.sendMessage(new TextComponentString(system + " (" + entry.getKey() + "): "
                    + (lines.isEmpty() ? "nothing" : lines.size() + "")));
            for (String line : lines) {
                sender.sendMessage(new TextComponentString("  " + line));
            }
        }
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
                                          @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, RecipeTweaks.systems());
        }
        return Collections.emptyList();
    }
}
