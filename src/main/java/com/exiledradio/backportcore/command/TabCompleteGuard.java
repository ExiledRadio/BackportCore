package com.exiledradio.backportcore.command;

import com.exiledradio.backportcore.BackportCore;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Patch P123's hook ({@code asm.TabCompleteTransformer}): {@code CommandHandler.getTabCompletions} asks a command for
 * its completions through this. Null or an exception becomes no completions, and the command is logged once, so a
 * broken command (any mod's) costs its suggestions, not the world.
 */
public final class TabCompleteGuard {

    private static final Logger LOG = BackportCore.LOGGER;
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private TabCompleteGuard() {
    }

    public static List<String> complete(ICommand command, MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
        try {
            List<String> out = command.getTabCompletions(server, sender, args, pos);
            if (out != null) {
                return out;
            }
            report(command, "answered null", null);
        } catch (RuntimeException e) {
            report(command, "threw", e);
        }
        return Collections.emptyList();
    }

    private static void report(ICommand command, String what, @Nullable Throwable e) {
        String key = command.getClass().getName() + " " + what;
        if (!REPORTED.add(key)) {
            return;
        }
        String text = "Tab completion of /" + command.getName() + " (" + command.getClass().getName() + ") " + what
                + "; no suggestions shown instead of a crash. Reported once.";
        if (e == null) {
            LOG.warn(text);
        } else {
            LOG.warn(text, e);
        }
    }
}
