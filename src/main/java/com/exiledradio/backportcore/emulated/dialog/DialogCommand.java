package com.exiledradio.backportcore.emulated.dialog;

import com.exiledradio.backportcore.command.Args;
import com.google.gson.JsonObject;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 1.21.6's {@code /dialog show <targets> <dialog>} (an id, or the dialog written out) and
 * {@code /dialog clear <targets>}, permission level 2. Both give the number of players.
 *
 * @since 1.9.0
 */
public final class DialogCommand extends CommandBase {

    @Override
    public String getName() {
        return "dialog";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.backportcore.dialog.usage";
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 2) {
            throw new WrongUsageException(getUsage(sender));
        }
        List<EntityPlayerMP> targets = Args.players(server, sender, args[1]);
        if ("clear".equals(args[0]) && args.length == 2) {
            for (EntityPlayerMP p : targets) {
                Dialogs.clear(p);
            }
            notifyCommandListener(sender, this, targets.size() == 1 ? "commands.dialog.clear.single" : "commands.dialog.clear.multiple",
                    targets.size() == 1 ? targets.get(0).getDisplayName() : targets.size());
            return;
        }
        if (!"show".equals(args[0]) || args.length < 3) {
            throw new WrongUsageException(getUsage(sender));
        }
        String text = buildString(args, 2);
        JsonObject dialog = Dialogs.parse(text);
        if (dialog == null) {
            throw new CommandException("commands.backportcore.dialog.unknown", text);
        }
        for (EntityPlayerMP p : targets) {
            Dialogs.show(p, dialog);
        }
        notifyCommandListener(sender, this, targets.size() == 1 ? "commands.dialog.show.single" : "commands.dialog.show.multiple",
                targets.size() == 1 ? targets.get(0).getDisplayName() : targets.size());
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "show", "clear");
        }
        if (args.length == 2) {
            return getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames());
        }
        if (args.length == 3 && "show".equals(args[0])) {
            List<String> ids = new ArrayList<String>();
            for (ResourceLocation id : Dialogs.ids()) {
                ids.add(id.toString());
            }
            return getListOfStringsMatchingLastWord(args, ids);
        }
        return Collections.emptyList();
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        return index == 1;
    }
}
