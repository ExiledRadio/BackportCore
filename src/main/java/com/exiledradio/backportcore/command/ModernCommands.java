package com.exiledradio.backportcore.command;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.attribute.AttributeCommand;
import com.exiledradio.backportcore.command.random.RandomCommand;
import com.exiledradio.backportcore.command.swing.SwingCommand;
import com.exiledradio.backportcore.command.tick.TickEvents;
import com.exiledradio.backportcore.gamerules.GameRuleNames;
import com.exiledradio.backportcore.gametest.GameTestRegistry;
import com.exiledradio.backportcore.gametest.GameTestTicker;
import com.exiledradio.backportcore.gametest.TestCommand;

import net.minecraftforge.fml.common.event.FMLServerStartingEvent;

/**
 * Today's commands that 1.12.2 lacks, each behind its own setting ({@code commands.*}, read when a world loads).
 * Commands are shared infrastructure, so they live in Core; a command that only makes sense with one backport's
 * content belongs to that backport. The survey of the rest is {@code family-notes/COMMANDS.md}.
 */
public final class ModernCommands {

    private ModernCommands() {
    }

    public static void serverStarting(FMLServerStartingEvent event) {
        CoreConfig.Commands on = CoreConfig.commands;
        // Always: it takes 1.21.11's names and tells other mods of a change under the old name (gamerules/GameRuleNames).
        event.registerServerCommand(new GameRuleCommand());
        GameRuleNames.logCheck(event.getServer().getWorld(0).getGameRules());
        if (on.tick) {
            TickEvents.serverStarting(event);
        }
        if (on.modernSyntax) {
            event.registerServerCommand(new EffectCommand());
            event.registerServerCommand(new ExperienceCommand("experience"));
            event.registerServerCommand(new ExperienceCommand("xp"));
            event.registerServerCommand(new TeleportFacing.Tp());
            event.registerServerCommand(new TeleportFacing.Teleport());
            event.registerServerCommand(new EnchantCommand());
            event.registerServerCommand(new ClearCommand());
            event.registerServerCommand(new WeatherCommand());
            event.registerServerCommand(new SpawnCommands.WorldSpawn());
            event.registerServerCommand(new SpawnCommands.PlayerSpawn());
            event.registerServerCommand(new WorldSettingCommands.DefaultGameMode());
            event.registerServerCommand(new WorldSettingCommands.Difficulty());
            event.registerServerCommand(new TagCommand());
            event.registerServerCommand(new TeamCommand());
        }
        if (on.random) {
            event.registerServerCommand(new RandomCommand());
        }
        if (on.attribute) {
            event.registerServerCommand(new AttributeCommand());
        }
        if (on.ride) {
            event.registerServerCommand(new RideCommand());
        }
        if (on.rotate) {
            event.registerServerCommand(new RotateCommand());
        }
        if (on.spectate) {
            event.registerServerCommand(new SpectateCommand());
        }
        if (on.teamMsg) {
            event.registerServerCommand(new TeamMsgCommand());
        }
        if (on.swing) {
            event.registerServerCommand(new SwingCommand());
        }
        // 1.21.5's test instances: read now, as today's game reads its registries when the server starts.
        GameTestRegistry.reload();
        if (on.test) {
            event.registerServerCommand(new TestCommand());
        }
    }

    public static void serverStopped() {
        TickEvents.serverStopped();
        GameTestTicker.SINGLETON.reset();
    }
}
