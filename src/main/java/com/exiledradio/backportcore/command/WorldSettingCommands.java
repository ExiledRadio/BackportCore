package com.exiledradio.backportcore.command;

import net.minecraft.command.CommandDefaultGameMode;
import net.minecraft.command.CommandDifficulty;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameType;

import java.util.Locale;

/**
 * 26.3's {@code /defaultgamemode <gamemode>} and {@code /difficulty [<difficulty>]} (setting
 * {@code commands.modernSyntax}): today's names suggested, 1.12.2's numbers and letters ({@code 1}, {@code c},
 * {@code h}) still taken, 26.3's messages and results. {@code /difficulty} alone tells the current difficulty; setting
 * the one already set fails, as 26.3.
 */
public final class WorldSettingCommands {

    private WorldSettingCommands() {
    }

    /** {@code /defaultgamemode}. */
    public static final class DefaultGameMode extends CommandDefaultGameMode {
        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            if (args.length != 1) {
                throw new WrongUsageException("commands.defaultgamemode.usage");
            }
            GameType type = GameType.parseGameTypeWithDefault(args[0].toLowerCase(Locale.ROOT), GameType.NOT_SET);
            if (type == GameType.NOT_SET) {
                try {
                    type = getGameModeFromCommand(sender, args[0]);
                } catch (CommandException e) {
                    throw new CommandException("argument.gamemode.invalid", args[0]);
                }
            }
            server.setGameType(type);
            // 26.3's enforceGameTypeForPlayers: with forced game mode on, the players not already in it.
            int count = 0;
            if (server.getForceGamemode()) {
                for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
                    if (player.interactionManager.getGameType() != type) {
                        player.setGameType(type);
                        count++;
                    }
                }
            }
            Responses.say(sender, this, true, "commands.defaultgamemode.success", new TextComponentTranslation("gameMode." + type.getName()));
            Responses.result(sender, count);
        }
    }

    /** {@code /difficulty}. */
    public static final class Difficulty extends CommandDifficulty {
        @Override
        public String getUsage(ICommandSender sender) {
            return "commands.backportcore.difficulty.usage";
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            EnumDifficulty current = server.getEntityWorld().getDifficulty();
            if (args.length == 0) {
                Responses.say(sender, this, false, "commands.difficulty.query", new TextComponentTranslation(current.getTranslationKey()));
                Responses.result(sender, current.getId());
                return;
            }
            if (args.length != 1) {
                throw new WrongUsageException(getUsage(sender));
            }
            EnumDifficulty difficulty = getDifficultyFromCommand(args[0]);
            if (difficulty == current) {
                throw new CommandException("commands.difficulty.failure", new TextComponentTranslation(difficulty.getTranslationKey()));
            }
            server.setDifficultyForAllWorlds(difficulty);
            Responses.say(sender, this, true, "commands.difficulty.success", new TextComponentTranslation(difficulty.getTranslationKey()));
            Responses.result(sender, 0);
        }
    }
}
