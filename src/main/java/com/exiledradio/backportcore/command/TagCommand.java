package com.exiledradio.backportcore.command;

import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 1.13's {@code /tag <targets> add|remove <name>} and {@code /tag <targets> list} as 26.3 has them (setting
 * {@code commands.modernSyntax}; permission level 2). The same tags as 1.12.2's {@code /scoreboard players tag}, which
 * keeps working.
 */
public final class TagCommand extends CommandBase {

    @Override
    public String getName() {
        return "tag";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.tag.usage";
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 2) {
            throw new WrongUsageException(getUsage(sender));
        }
        String verb = args[1];
        boolean list = "list".equals(verb);
        if (list ? args.length != 2 : args.length != 3 || !"add".equals(verb) && !"remove".equals(verb)) {
            throw new WrongUsageException(getUsage(sender));
        }
        List<Entity> targets = Args.entities(server, sender, args[0]);
        Responses<Entity> tracker = new Responses<Entity>();
        if (list) {
            Set<String> tags = new LinkedHashSet<String>();
            for (Entity entity : targets) {
                tags.addAll(entity.getTags());
                tracker.track(entity, entity.getTags().size());
            }
            if (tags.isEmpty()) {
                tracker.send(sender, this, null, false, "commands.tag.list.single.empty", "commands.tag.list.multiple.empty", who -> new Object[] {who});
            } else {
                int size = tags.size();
                Object joined = Responses.list(tags);
                tracker.send(sender, this, null, false, "commands.tag.list.single.success", "commands.tag.list.multiple.success",
                        who -> new Object[] {who, size, joined});
            }
            Responses.result(sender, tags.size());
            return;
        }
        String name = args[2];
        boolean add = "add".equals(verb);
        for (Entity entity : targets) {
            // 1.12.2's addTag says true for a tag already there; 26.3's says false.
            tracker.track(entity, add ? !entity.getTags().contains(name) && entity.addTag(name) : entity.removeTag(name));
        }
        String key = "commands.tag." + verb + ".success";
        tracker.send(sender, this, new CommandException("commands.tag." + verb + ".failed"), true, key + ".single", key + ".multiple",
                who -> new Object[] {name, who});
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 2) {
            return getListOfStringsMatchingLastWord(args, "add", "remove", "list");
        }
        if (args.length == 3 && "remove".equals(args[1]) && Presentation.isAtLeast("1.13")) {
            // 26.3 suggests the tags the targets have.
            Set<String> tags = new LinkedHashSet<String>();
            try {
                for (Entity entity : Args.entities(server, sender, args[0])) {
                    tags.addAll(entity.getTags());
                }
            } catch (CommandException ignored) {
                // no targets: nothing to suggest
            }
            return getListOfStringsMatchingLastWord(args, tags);
        }
        return Collections.emptyList();
    }
}
