package com.exiledradio.backportcore.selftest.command;

import com.exiledradio.backportcore.selftest.command.CommandTests.Recorder;
import com.exiledradio.backportcore.selftest.entity.PoseTests;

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
public final class ModernCommandTests {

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
        // C2 teleport
        teleport();
        // C2 end teleport
        // C2 enchant
        enchant();
        // C2 end enchant
        // C2 clear
        clear();
        // C2 end clear
        // C2 weather
        weather();
        // C2 end weather
        // C2 spawn
        spawn();
        // C2 end spawn
        // C2 settings
        settings();
        // C2 end settings
        // C2 tagteam
        tag();
        team();
        // C2 end tagteam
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

    // C2 teleport
    /** {@code /tp} and {@code /teleport} with {@code facing}; 1.12.2's forms unchanged. */
    private static void teleport() {
        then(1, "tp: facing", world -> {
            check("tp: Core's /tp and /teleport registered", registered("tp", com.exiledradio.backportcore.command.TeleportFacing.Tp.class)
                    && registered("teleport", com.exiledradio.backportcore.command.TeleportFacing.Teleport.class), "");
            Recorder gm = new Recorder(server(), 2, null);
            String p = pig.getCachedUniqueIdString();
            String c = cow.getCachedUniqueIdString();
            int x = spawn.getX();
            int y = spawn.getY();
            int z = spawn.getZ();
            check("tp <pig> x y z (1.12.2's form): 1.12.2's message", gm.run("tp " + p + " " + x + " " + y + " " + (z + 6)).contains("commands.tp.success.coordinates")
                    && Math.abs(pig.posZ - (z + 6.5)) < 0.01, gm.keys);
            check("tp <pig> x y z facing x y z+5: looks south", gm.run("tp " + p + " " + x + " " + y + " " + (z + 4) + " facing " + x + " " + y + " " + (z + 9))
                    .contains("commands.teleport.success.location.single") && Math.abs(pig.posZ - (z + 4.5)) < 0.01 && Math.abs(pig.rotationYaw) < 0.01F, pig.rotationYaw);
            cow.setPosition(x + 3.5, y, z + 4.5);
            check("teleport <pig> x y z facing entity <cow>: looks east", gm.run("teleport " + p + " " + x + " " + y + " " + (z + 4) + " facing entity " + c)
                    .contains("commands.teleport.success.location.single") && Math.abs(pig.rotationYaw + 90.0F) < 0.01F, pig.rotationYaw);
            gm.run("tp " + p + " " + x + " " + y + " " + (z + 4) + " facing entity " + c + " eyes");
            check("tp ... facing entity <cow> eyes: looks up", pig.rotationPitch < -5.0F, pig.rotationPitch);
            Object[] m = args("commands.teleport.success.location.multiple", keep(gm, "tp @e[tag=bcst_c2] ~ 80 ~ facing 0 80 0"));
            check("tp @e[tag=..] ~ 80 ~ facing: 'Teleported 2 entities'", m != null && Integer.valueOf(2).equals(m[0]), gm.keys);
            check("tp ... facing entity <cow> knee: bad anchor", gm.run("tp " + p + " " + x + " " + y + " " + z + " facing entity " + c + " knee")
                    .contains("argument.anchor.invalid"), gm.keys);
            check("tp <pig> 40000000 70 0 facing 0 70 0: 'Invalid position for teleport'", gm.run("tp " + p + " 40000000 70 0 facing 0 70 0")
                    .contains("commands.teleport.invalidPosition"), gm.keys);
            check("tp <pig> x y z facing 1 2: usage", gm.run("tp " + p + " " + x + " " + y + " " + z + " facing 1 2").contains("commands.generic.usage"), gm.keys);
            pig.setPosition(x + 0.5, y, z + 3.5);
            cow.setPosition(x + 3.5, y, z + 3.5);
        });
    }
    // C2 end teleport

    // C2 enchant
    /** {@code /enchant <targets> <enchantment> [<level>]}: 1.12.2's numbers, {@code minecraft:} names, 26.3's errors. */
    private static void enchant() {
        then(1, "enchant: old and modern forms", world -> {
            check("enchant: Core's /enchant registered", registered("enchant", com.exiledradio.backportcore.command.EnchantCommand.class), "");
            Recorder gm = new Recorder(server(), 2, null);
            a.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            check("enchant PoseCmdA 16 2 (1.12.2's number): sharpness II", gm.run("enchant PoseCmdA 16 2").contains("commands.enchant.success.single")
                    && net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(Enchantments.SHARPNESS, a.getHeldItemMainhand()) == 2, gm.keys);
            check("enchant PoseCmdA minecraft:unbreaking 3", gm.run("enchant PoseCmdA minecraft:unbreaking 3").contains("commands.enchant.success.single")
                    && net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(Enchantments.UNBREAKING, a.getHeldItemMainhand()) == 3, gm.keys);
            check("enchant PoseCmdA sharpness 9: above its maximum", gm.run("enchant PoseCmdA sharpness 9").contains("commands.enchant.failed.level"), gm.keys);
            check("enchant PoseCmdA smite: clashes with sharpness", gm.run("enchant PoseCmdA smite").contains("commands.enchant.failed.incompatible"), gm.keys);
            check("enchant <pig> sharpness: holds nothing", gm.run("enchant " + pig.getCachedUniqueIdString() + " sharpness").contains("commands.enchant.failed.itemless"), gm.keys);
            check("enchant @e[tag=bcst_c2] sharpness: none can take it", gm.run("enchant @e[tag=bcst_c2] sharpness").contains("commands.enchant.failed"), gm.keys);
            check("enchant PoseCmdA nosuch: 'Can't find element'", gm.run("enchant PoseCmdA nosuch").contains("argument.resource.not_found"), gm.keys);
            check("enchant PoseCmdA: usage", gm.run("enchant PoseCmdA").contains("commands.generic.usage"), gm.keys);
            a.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
        });
    }
    // C2 end enchant

    // C2 clear
    /** {@code /clear [<targets>] [<item>] [<maxCount>]} beside 1.12.2's data value and NBT. */
    private static void clear() {
        then(1, "clear: old and modern forms", world -> {
            check("clear: Core's /clear registered", registered("clear", com.exiledradio.backportcore.command.ClearCommand.class), "");
            Recorder gm = new Recorder(server(), 2, null);
            a.inventory.clear();
            b.inventory.clear();
            a.inventory.addItemStackToInventory(new ItemStack(Blocks.STONE, 10));
            a.inventory.addItemStackToInventory(new ItemStack(Blocks.DIRT, 5));
            Object[] r = args("commands.clear.success.single", keep(gm, "clear PoseCmdA minecraft:stone 0 3"));
            check("clear PoseCmdA minecraft:stone 0 3 (1.12.2's data value): removes 3", r != null && Integer.valueOf(3).equals(r[0]), gm.keys);
            r = args("commands.clear.test.single", keep(gm, "clear PoseCmdA stone -1 0"));
            check("clear PoseCmdA stone -1 0: counts 7, removes none", r != null && Integer.valueOf(7).equals(r[0]), gm.keys);
            r = args("commands.clear.success.single", keep(gm, "clear PoseCmdA stone"));
            check("clear PoseCmdA stone: 'Removed 7 item(s) from player PoseCmdA'", r != null && Integer.valueOf(7).equals(r[0]), gm.keys);
            check("clear PoseCmdA stone again: 'No items were found on player PoseCmdA'", gm.run("clear PoseCmdA stone").contains("clear.failed.single"), gm.keys);
            check("clear @a stone: 'No items were found on 2 players'", gm.run("clear @a stone").contains("clear.failed.multiple"), gm.keys);
            check("clear PoseCmdA minecraft:nosuch: 'Unknown item'", gm.run("clear PoseCmdA minecraft:nosuch").contains("argument.item.id.invalid"), gm.keys);
            check("clear PoseCmdA dirt -1 -1 {bad: 1.12.2's tag error", gm.run("clear PoseCmdA dirt -1 -1 {bad").contains("commands.clear.tagError"), gm.keys);
            check("clear @a: one player had items, 'from player PoseCmdA'", gm.run("clear @a").contains("commands.clear.success.single")
                    && a.inventory.isEmpty(), gm.keys);
            check("clear from the console: needs a player", gm.run("clear").contains("permissions.requires.player"), gm.keys);
        });
    }
    // C2 end clear

    // C2 weather
    /** {@code /weather}: 26.3's units and random lengths; a bare number stays 1.12.2's seconds. */
    private static void weather() {
        then(1, "weather: old and modern forms", world -> {
            check("weather: Core's /weather registered", registered("weather", com.exiledradio.backportcore.command.WeatherCommand.class), "");
            Recorder gm = new Recorder(server(), 2, null);
            WorldInfo info = server().worlds[0].getWorldInfo();
            check("weather rain 30 (1.12.2's seconds): 600 ticks", gm.run("weather rain 30").contains("commands.weather.set.rain")
                    && info.isRaining() && !info.isThundering() && info.getRainTime() == 600, info.getRainTime());
            check("weather thunder 100t: 100 ticks", gm.run("weather thunder 100t").contains("commands.weather.set.thunder")
                    && info.isThundering() && info.getThunderTime() == 100, info.getThunderTime());
            check("weather clear 1d: 24000 ticks", gm.run("weather clear 1d").contains("commands.weather.set.clear")
                    && !info.isRaining() && info.getCleanWeatherTime() == 24000, info.getCleanWeatherTime());
            gm.run("weather rain");
            check("weather rain: 26.3's random 12000 to 24000", info.getRainTime() >= 12000 && info.getRainTime() <= 24000, info.getRainTime());
            check("weather rain 5x: 'Invalid unit'", gm.run("weather rain 5x").contains("argument.time.invalid_unit"), gm.keys);
            check("weather snow: usage", gm.run("weather snow").contains("commands.generic.usage"), gm.keys);
            gm.run("weather clear");
            check("weather clear: 26.3's random 12000 to 180000", info.getCleanWeatherTime() >= 12000 && info.getCleanWeatherTime() <= 180000, info.getCleanWeatherTime());
        });
    }
    // C2 end weather

    // C2 spawn
    /** {@code /setworldspawn} and {@code /spawnpoint} with an angle (checked, not kept). */
    private static void spawn() {
        then(1, "setworldspawn, spawnpoint", world -> {
            check("spawn: Core's /setworldspawn and /spawnpoint registered", registered("setworldspawn", com.exiledradio.backportcore.command.SpawnCommands.WorldSpawn.class)
                    && registered("spawnpoint", com.exiledradio.backportcore.command.SpawnCommands.PlayerSpawn.class), "");
            Recorder gm = new Recorder(server(), 2, null);
            BlockPos old = world.getSpawnPoint();
            int x = spawn.getX();
            int y = spawn.getY();
            int z = spawn.getZ();
            Object[] s = args("commands.setworldspawn.success.new", keep(gm, "setworldspawn " + x + " " + y + " " + (z + 1)));
            check("setworldspawn x y z (1.12.2's form): 'Set the world spawn point to ... in minecraft:overworld'", s != null
                    && "minecraft:overworld".equals(s[5]) && world.getSpawnPoint().equals(new BlockPos(x, y, z + 1)), gm.keys);
            check("setworldspawn x y z 90 0: the angle is taken", gm.run("setworldspawn " + x + " " + y + " " + (z + 2) + " 90 0")
                    .contains("commands.setworldspawn.success.new") && world.getSpawnPoint().equals(new BlockPos(x, y, z + 2)), gm.keys);
            check("setworldspawn x y z 90: usage", gm.run("setworldspawn " + x + " " + y + " " + z + " 90").contains("commands.generic.usage"), gm.keys);
            check("setworldspawn x y z 90 up: not a number", gm.run("setworldspawn " + x + " " + y + " " + z + " 90 up").contains("commands.generic.num.invalid"), gm.keys);
            world.setSpawnPoint(old);

            check("spawnpoint PoseCmdA (1.12.2's form): the player's own position", gm.run("spawnpoint PoseCmdA").contains("commands.spawnpoint.success")
                    && a.getPosition().equals(a.getBedLocation(0)), a.getBedLocation(0));
            check("spawnpoint PoseCmdA x y z", gm.run("spawnpoint PoseCmdA " + x + " " + y + " " + (z + 5)).contains("commands.spawnpoint.success.single.new")
                    && new BlockPos(x, y, z + 5).equals(a.getBedLocation(0)) && a.isSpawnForced(0), a.getBedLocation(0));
            Object[] m = args("commands.spawnpoint.success.multiple.new", keep(gm, "spawnpoint @a " + x + " " + y + " " + (z + 6) + " 45 10"));
            check("spawnpoint @a x y z 45 10: 'for 2 players'", m != null && Integer.valueOf(2).equals(m[6])
                    && new BlockPos(x, y, z + 6).equals(b.getBedLocation(0)), gm.keys);
            check("spawnpoint PoseCmdA x y: usage", gm.run("spawnpoint PoseCmdA " + x + " " + y).contains("commands.generic.usage"), gm.keys);
            check("spawnpoint from the console: needs a player", gm.run("spawnpoint").contains("permissions.requires.player"), gm.keys);
        });
    }
    // C2 end spawn

    // C2 settings
    /** {@code /defaultgamemode} and {@code /difficulty}: names and 1.12.2's numbers. */
    private static void settings() {
        then(1, "defaultgamemode, difficulty", world -> {
            check("settings: Core's /defaultgamemode and /difficulty registered",
                    registered("defaultgamemode", com.exiledradio.backportcore.command.WorldSettingCommands.DefaultGameMode.class)
                    && registered("difficulty", com.exiledradio.backportcore.command.WorldSettingCommands.Difficulty.class), "");
            Recorder gm = new Recorder(server(), 2, null);
            GameType type = world.getWorldInfo().getGameType();
            Object[] d = args("commands.defaultgamemode.success", keep(gm, "defaultgamemode 1"));
            check("defaultgamemode 1 (1.12.2's number): creative", d != null && server().getGameType() == GameType.CREATIVE
                    && "gameMode.creative".equals(((TextComponentTranslation) d[0]).getKey()), gm.keys);
            check("defaultgamemode adventure", gm.run("defaultgamemode adventure").contains("commands.defaultgamemode.success")
                    && server().getGameType() == GameType.ADVENTURE, server().getGameType());
            check("defaultgamemode wizard: 'Unknown game mode'", gm.run("defaultgamemode wizard").contains("argument.gamemode.invalid"), gm.keys);
            server().setGameType(type);

            EnumDifficulty difficulty = world.getDifficulty();
            check("difficulty: 'The difficulty is ...'", gm.run("difficulty").contains("commands.difficulty.query"), gm.keys);
            check("difficulty 3 (1.12.2's number): hard", gm.run("difficulty 3").contains("commands.difficulty.success")
                    && world.getDifficulty() == EnumDifficulty.HARD, world.getDifficulty());
            check("difficulty hard again: 'did not change'", gm.run("difficulty hard").contains("commands.difficulty.failure"), gm.keys);
            check("difficulty e (1.12.2's letter): easy", gm.run("difficulty e").contains("commands.difficulty.success")
                    && world.getDifficulty() == EnumDifficulty.EASY, world.getDifficulty());
            check("difficulty nightmare: 1.12.2's error", !gm.run("difficulty nightmare").isEmpty()
                    && !gm.keys.contains("commands.difficulty.success"), gm.keys);
            server().setDifficultyForAllWorlds(difficulty);
        });
    }
    // C2 end settings

    // C2 tagteam
    /** {@code /tag}: the same tags as {@code /scoreboard players tag}. */
    private static void tag() {
        then(1, "tag", world -> {
            check("tag: Core's /tag registered", registered("tag", com.exiledradio.backportcore.command.TagCommand.class), "");
            Recorder gm = new Recorder(server(), 2, null);
            String p = pig.getCachedUniqueIdString();
            check("tag <pig> add bcst_a", gm.run("tag " + p + " add bcst_a").contains("commands.tag.add.success.single") && pig.getTags().contains("bcst_a"), gm.keys);
            check("tag <pig> add bcst_a again: 'already has the tag'", gm.run("tag " + p + " add bcst_a").contains("commands.tag.add.failed"), gm.keys);
            Object[] m = args("commands.tag.add.success.multiple", keep(gm, "tag @e[tag=bcst_c2] add bcst_b"));
            check("tag @e[tag=bcst_c2] add bcst_b: '... to 2 entities'", m != null && Integer.valueOf(2).equals(m[1]), gm.keys);
            Object[] l = args("commands.tag.list.single.success", keep(gm, "tag " + p + " list"));
            check("tag <pig> list: 3 tags", l != null && Integer.valueOf(3).equals(l[1]), gm.keys);
            check("tag <pig> remove bcst_a", gm.run("tag " + p + " remove bcst_a").contains("commands.tag.remove.success.single") && !pig.getTags().contains("bcst_a"), gm.keys);
            check("tag <pig> remove bcst_a again: 'does not have this tag'", gm.run("tag " + p + " remove bcst_a").contains("commands.tag.remove.failed"), gm.keys);
            check("scoreboard players tag <pig> add bcst_old (1.12.2's form) still works", gm.run("scoreboard players tag " + p + " add bcst_old")
                    .contains("commands.scoreboard.players.tag.success.add") && pig.getTags().contains("bcst_old"), gm.keys);
            // 26.3 counts only entities with tags, so one tagless entity reads "no tags on the 0 entities"; kept as 26.3 has it.
            Object[] e = args("commands.tag.list.multiple.empty", keep(gm, "tag PoseCmdA list"));
            check("tag PoseCmdA list: no tags, 26.3's 'There are no tags on the 0 entities'", e != null && Integer.valueOf(0).equals(e[0]), gm.keys);
            check("tag <pig> paint red: usage", gm.run("tag " + p + " paint red").contains("commands.generic.usage"), gm.keys);
            pig.removeTag("bcst_b");
            pig.removeTag("bcst_old");
            cow.removeTag("bcst_b");
        });
    }

    /** {@code /team} over 1.12.2's teams; {@code /scoreboard teams} keeps working on the same teams. */
    private static void team() {
        then(1, "team", world -> {
            check("team: Core's /team registered", registered("team", com.exiledradio.backportcore.command.TeamCommand.class), "");
            Recorder gm = new Recorder(server(), 2, null);
            check("team add bcst_t", gm.run("team add bcst_t").contains("commands.team.add.success")
                    && world.getScoreboard().getTeam("bcst_t") != null, gm.keys);
            check("team add bcst_t again: 'A team already exists'", gm.run("team add bcst_t").contains("commands.team.add.duplicate"), gm.keys);
            check("team join bcst_t PoseCmdA", gm.run("team join bcst_t PoseCmdA").contains("commands.team.join.success.single")
                    && world.getScoreboard().getPlayersTeam("PoseCmdA") != null, gm.keys);
            Object[] l = args("commands.team.list.members.success", keep(gm, "team list bcst_t"));
            check("team list bcst_t: 1 member", l != null && Integer.valueOf(1).equals(l[1]), gm.keys);
            ScorePlayerTeam team = world.getScoreboard().getTeam("bcst_t");
            check("team modify bcst_t color red", gm.run("team modify bcst_t color red").contains("commands.team.option.color.success")
                    && team.getColor() == net.minecraft.util.text.TextFormatting.RED, team.getColor());
            check("team modify bcst_t color red again: unchanged", gm.run("team modify bcst_t color red").contains("commands.team.option.color.unchanged"), gm.keys);
            check("team modify bcst_t friendlyFire false", gm.run("team modify bcst_t friendlyFire false").contains("commands.team.option.friendlyfire.disabled")
                    && !team.getAllowFriendlyFire(), gm.keys);
            check("team modify bcst_t nametagVisibility hideForOwnTeam", gm.run("team modify bcst_t nametagVisibility hideForOwnTeam")
                    .contains("commands.team.option.nametagVisibility.success")
                    && team.getNameTagVisibility() == net.minecraft.scoreboard.Team.EnumVisible.HIDE_FOR_OWN_TEAM, gm.keys);
            check("team modify bcst_t color mauve: 'Unknown color'", gm.run("team modify bcst_t color mauve").contains("argument.color.invalid"), gm.keys);
            check("team leave PoseCmdA", gm.run("team leave PoseCmdA").contains("commands.team.leave.success.single")
                    && world.getScoreboard().getPlayersTeam("PoseCmdA") == null, gm.keys);
            check("team empty bcst_t: already empty", gm.run("team empty bcst_t").contains("commands.team.empty.unchanged"), gm.keys);
            check("team remove bcst_t", gm.run("team remove bcst_t").contains("commands.team.remove.success")
                    && world.getScoreboard().getTeam("bcst_t") == null, gm.keys);
            check("team remove bcst_t again: 'Unknown team'", gm.run("team remove bcst_t").contains("team.notFound"), gm.keys);
            check("scoreboard teams add bcst_old (1.12.2's form) still works", gm.run("scoreboard teams add bcst_old")
                    .contains("commands.scoreboard.teams.add.success"), gm.keys);
            check("team remove bcst_old: the same teams", gm.run("team remove bcst_old").contains("commands.team.remove.success"), gm.keys);
            check("team paint: usage", gm.run("team paint").contains("commands.generic.usage"), gm.keys);
        });
    }
    // C2 end tagteam
}
