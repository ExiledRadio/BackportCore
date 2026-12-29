package com.exiledradio.backportcore.command;

import net.minecraft.command.CommandException;
import net.minecraft.command.CommandWeather;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldInfo;

import java.util.Locale;
import java.util.Random;

/**
 * 26.3's {@code /weather clear|rain|thunder [<duration>]} beside 1.12.2's (setting {@code commands.modernSyntax}):
 * a duration with a unit ({@code 600t}, {@code 30s}, {@code 1d}) is 26.3's time; a bare number stays 1.12.2's seconds
 * (26.3 reads it as ticks), so old command blocks keep their meaning. No duration: 26.3's random lengths (clear 12000
 * to 180000 ticks, rain 12000 to 24000, thunder 3600 to 15600). 26.3's messages; the result is the duration typed in
 * ticks, or -1 when none was.
 */
public final class WeatherCommand extends CommandWeather {

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 1 || args.length > 2) {
            throw new WrongUsageException("commands.weather.usage");
        }
        String type = args[0].toLowerCase(Locale.ROOT); // 1.12.2 took any case
        if (!"clear".equals(type) && !"rain".equals(type) && !"thunder".equals(type)) {
            throw new WrongUsageException("commands.weather.usage");
        }
        int typed = -1;
        if (args.length == 2) {
            String word = args[1];
            boolean unit = !word.isEmpty() && Character.isLetter(word.charAt(word.length() - 1));
            typed = unit ? Args.time(word, 1) : parseInt(word, 1, 1000000) * 20;
        }
        World world = server.worlds[0];
        WorldInfo info = world.getWorldInfo();
        Random random = world.rand;
        if ("clear".equals(type)) {
            set(info, typed != -1 ? typed : uniform(random, 12000, 180000), 0, false, false);
        } else if ("rain".equals(type)) {
            set(info, 0, typed != -1 ? typed : uniform(random, 12000, 24000), true, false);
        } else {
            set(info, 0, typed != -1 ? typed : uniform(random, 3600, 15600), true, true);
        }
        Responses.say(sender, this, true, "commands.weather.set." + type);
        Responses.result(sender, typed);
    }

    /** 26.3's {@code MinecraftServer.setWeatherParameters}. */
    private static void set(WorldInfo info, int clearTime, int rainTime, boolean raining, boolean thundering) {
        info.setCleanWeatherTime(clearTime);
        info.setRainTime(rainTime);
        info.setThunderTime(rainTime);
        info.setRaining(raining);
        info.setThundering(thundering);
    }

    /** {@code UniformInt.of(min, max)}: both ends included. */
    private static int uniform(Random random, int min, int max) {
        return min + random.nextInt(max - min + 1);
    }
}
