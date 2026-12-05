package com.exiledradio.backportcore.datapack.dump;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code /backportdump <recipes|loot|tags|trades|advancements|catalog|all>}: writes {@link Dumps} to
 * {@code <game>/backportcore/dumps/}. Permission level 3: a test tool for pack makers and the family's own checks.
 *
 * @since 1.8.0
 */
public final class DumpCommand extends CommandBase {

    @Override
    public String getName() {
        return "backportdump";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.dump.usage";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 3;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length != 1 || !args[0].equals("all") && !Dumps.KINDS.contains(args[0])) {
            throw new WrongUsageException(getUsage(sender));
        }
        List<String> kinds = args[0].equals("all") ? Dumps.KINDS : Collections.singletonList(args[0]);
        for (String kind : kinds) {
            try {
                File f = Dumps.write(server, kind);
                sender.sendMessage(new TextComponentTranslation("commands.backportcore.dump.written", kind, f.getPath()));
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.error("Could not dump {}.", kind, e);
                throw new CommandException("commands.backportcore.dump.failed", kind, e.toString());
            }
        }
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
        if (args.length == 1) {
            List<String> all = new ArrayList<String>(Dumps.KINDS);
            all.add("all");
            return getListOfStringsMatchingLastWord(args, all);
        }
        return Collections.emptyList();
    }
}
