package com.exiledradio.backportcore.structure;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code /backportcore export-structure <name>|*|<folder>/* [<namespace>]}: writes today's copy ({@link ModernExport}) of
 * structures the structure block saved in this world before, to {@code <world>/generated/<namespace>/structure/}
 * ({@code minecraft} unless named, as a structure block names them; {@code <namespace>:<name>} works too). Permission
 * level 2, as the structure block. Since 1.6.0. {@code /backportcore water ...}: waterlogging checks (1.7.0, {@code
 * waterlog/builtin/WaterCommand}).
 */
public final class StructureCommand extends CommandBase {

    private static final int SHOWN = 20;

    @Override
    public String getName() {
        return "backportcore";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.export.usage";
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length >= 1 && "water".equals(args[0])) {
            com.exiledradio.backportcore.waterlog.builtin.WaterCommand.execute(server, sender,
                    java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length < 2 || args.length > 3 || !"export-structure".equals(args[0])) {
            throw new WrongUsageException(getUsage(sender));
        }
        String name = args[1];
        String namespace = args.length == 3 ? args[2] : "minecraft";
        int colon = name.indexOf(':');
        if (colon > 0) {
            namespace = name.substring(0, colon);
            name = name.substring(colon + 1);
        }
        File root = server.getWorld(0).getSaveHandler().getWorldDirectory();
        List<String> report = new ArrayList<String>();
        int written = ModernExport.exportSaved(root, name, namespace, report);
        if (report.isEmpty()) {
            throw new CommandException("commands.backportcore.export.none", args[1]);
        }
        for (int i = 0; i < report.size() && i < SHOWN; i++) {
            sender.sendMessage(new TextComponentString(report.get(i)));
        }
        if (report.size() > SHOWN) {
            sender.sendMessage(new TextComponentTranslation("commands.backportcore.export.more", report.size() - SHOWN));
        }
        notifyCommandListener(sender, this, "commands.backportcore.export.done", written, ModernIds.version());
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "export-structure", "water");
        }
        if (args.length >= 2 && "water".equals(args[0])) {
            if (args.length >= 3 && args.length <= 5 && ("get".equals(args[1]) || "set".equals(args[1]) || "dump".equals(args[1]))) {
                return getTabCompletionCoordinate(args, 2, targetPos);
            }
            return com.exiledradio.backportcore.waterlog.builtin.WaterCommand.complete(java.util.Arrays.copyOfRange(args, 1, args.length));
        }
        if (args.length == 2 && "export-structure".equals(args[0])) {
            List<String> names = new ArrayList<String>();
            names.add("*");
            names.addAll(ModernExport.savedNames(server.getWorld(0).getSaveHandler().getWorldDirectory()));
            return getListOfStringsMatchingLastWord(args, names);
        }
        return Collections.emptyList();
    }
}
