package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.selftest.CommandTests.Recorder;

import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.util.ArrayList;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * 26.3's syntax for older commands beside 1.12.2's (setting {@code commands.modernSyntax}): for each, the 1.12.2 form,
 * the modern form and a bad line, run through the server's command manager as typed. Two connected test players stand
 * in for real ones (on the player list, so names and {@code @a} find them).
 */
final class ModernCommandTests {

    private ModernCommandTests() {
    }

    private static EntityPlayerMP a;
    private static EntityPlayerMP b;
    private static EntityPig pig;
    private static EntityCow cow;
    private static BlockPos spawn;

    private static MinecraftServer server() {
        return FMLCommonHandler.instance().getMinecraftServerInstance();
    }

    private static Object[] args(String key, List<ITextComponent> lines) {
        for (ITextComponent c : lines) {
            if (c instanceof TextComponentTranslation && key.equals(((TextComponentTranslation) c).getKey())) {
                return ((TextComponentTranslation) c).getFormatArgs();
            }
        }
        return null;
    }

    private static List<ITextComponent> keep(Recorder r, String command) {
        r.run(command);
        return new ArrayList<ITextComponent>(r.lines);
    }

    private static boolean registered(String name, Class<?> type) {
        return type.isInstance(server().getCommandManager().getCommands().get(name));
    }

    private static EntityPlayerMP join(WorldServer world, String name, double x, double z) {
        EntityPlayerMP player = PoseTests.player(world, name);
        player.setPosition(x, spawn.getY(), z);
        server().getPlayerList().getPlayers().add(player);
        world.playerEntities.add(player);
        return player;
    }

    static void schedule() {
        then(1, "modern commands: setup", world -> {
            spawn = world.getTopSolidOrLiquidBlock(world.getSpawnPoint()).up();
            a = join(world, "CmdA", spawn.getX() + 0.5, spawn.getZ() + 0.5);
            b = join(world, "CmdB", spawn.getX() + 1.5, spawn.getZ() + 0.5);
            pig = new EntityPig(world);
            pig.setPosition(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 3.5);
            pig.setNoAI(true);
            pig.addTag("bcst_c2");
            world.spawnEntity(pig);
            cow = new EntityCow(world);
            cow.setPosition(spawn.getX() + 3.5, spawn.getY(), spawn.getZ() + 3.5);
            cow.setNoAI(true);
            cow.addTag("bcst_c2");
            world.spawnEntity(cow);
            check("modern commands: two test players on the list", server().getPlayerList().getPlayerByUsername("PoseCmdA") == a
                    && server().getPlayerList().getPlayerByUsername("PoseCmdB") == b, server().getPlayerList().getPlayers());
        });
        // C2 experience
        experience();
        // C2 end experience
        then(1, "modern commands: cleanup", world -> {
            for (EntityPlayerMP player : new EntityPlayerMP[] {a, b}) {
                server().getPlayerList().getPlayers().remove(player);
                world.playerEntities.remove(player);
            }
            pig.setDead();
            cow.setDead();
        });
    }

    // C2 experience
    /** {@code /experience} and {@code /xp}: add, set, query; 1.12.2's {@code /xp <n>[L] [player]}. */
    private static void experience() {
        then(1, "experience: old and modern forms", world -> {
            check("experience: Core's /experience and /xp registered", registered("experience", com.exiledradio.backportcore.command.ExperienceCommand.class)
                    && registered("xp", com.exiledradio.backportcore.command.ExperienceCommand.class), server().getCommandManager().getCommands().get("xp"));
            Recorder gm = new Recorder(server(), 2, null);
            check("xp 5L PoseCmdA (1.12.2's form): 1.12.2's message", gm.run("xp 5L PoseCmdA").contains("commands.xp.success.levels")
                    && a.experienceLevel == 5, gm.keys);
            check("xp 3 PoseCmdA (1.12.2's points)", gm.run("xp 3 PoseCmdA").contains("commands.xp.success"), gm.keys);
            check("experience set PoseCmdA 2 levels", gm.run("experience set PoseCmdA 2 levels").contains("commands.experience.set.levels.success.single")
                    && a.experienceLevel == 2, a.experienceLevel);
            check("xp add PoseCmdA 3 levels: the /xp alias takes the modern form", gm.run("xp add PoseCmdA 3 levels")
                    .contains("commands.experience.add.levels.success.single") && a.experienceLevel == 5, a.experienceLevel);
            Object[] q = args("commands.experience.query.levels", keep(gm, "experience query PoseCmdA levels"));
            check("experience query PoseCmdA levels: 'PoseCmdA has 5 experience levels'", q != null && Integer.valueOf(5).equals(q[1]), gm.keys);
            check("experience set PoseCmdA 4 (points by default)", gm.run("experience set PoseCmdA 4").contains("commands.experience.set.points.success.single"), gm.keys);
            q = args("commands.experience.query.points", keep(gm, "experience query PoseCmdA points"));
            check("experience query PoseCmdA points: 4", q != null && Integer.valueOf(4).equals(q[1]), q == null ? gm.keys : q[1]);
            check("experience add PoseCmdA -10 points: takes points back, down a level", gm.run("experience add PoseCmdA -10 points")
                    .contains("commands.experience.add.points.success.single") && a.experienceLevel == 4, a.experienceLevel + "/" + a.experience);
            Object[] m = args("commands.experience.add.levels.success.multiple", keep(gm, "experience add @a 1 levels"));
            check("experience add @a 1 levels: 'Gave 1 experience levels to 2 players'", m != null && Integer.valueOf(2).equals(m[1]), gm.keys);
            check("experience set PoseCmdA 1000 points: above the bar", gm.run("experience set PoseCmdA 1000 points")
                    .contains("commands.experience.set.points.invalid"), gm.keys);
            check("experience set PoseCmdA -1 levels: 'Integer must not be less than 0'", gm.run("experience set PoseCmdA -1 levels")
                    .contains("argument.integer.low"), gm.keys);
            check("experience set PoseCmdA: usage", gm.run("experience set PoseCmdA").contains("commands.generic.usage"), gm.keys);
            check("experience add Nobody_Here 1: 'No player was found'", gm.run("experience add Nobody_Here 1")
                    .contains("commands.generic.player.notFound") || gm.keys.contains("argument.entity.notfound.player"), gm.keys);
            if (com.exiledradio.backportcore.presentation.Presentation.isAtLeast("1.13")) {
                check("experience: Tab offers add, set and query", new com.exiledradio.backportcore.command.ExperienceCommand("experience")
                        .getTabCompletions(server(), gm, new String[] {""}, null).containsAll(java.util.Arrays.asList("add", "set", "query")), "");
            }
        });
    }
    // C2 end experience







}
