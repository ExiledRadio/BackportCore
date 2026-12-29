package com.exiledradio.backportcore.selftest.mcfunction;

import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.TopLevelCommands;
import com.exiledradio.backportcore.selftest.command.CommandTests;
import com.exiledradio.backportcore.selftest.entity.PoseTests;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityCommandBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Today's engine in chat without {@code /modern} ({@code mcfunction/TopLevelCommands}): today's commands 1.12.2 lacks
 * at top level, today's syntax behind 1.12.2's own commands when 1.12.2's rejects a line, 1.12.2's syntax unchanged,
 * completion, command blocks, and another mod's command of the same name left alone. Group {@code toplevel} (also run
 * with {@code commands} and {@code functions}).
 */
public final class TopLevelCommandTests {

    private TopLevelCommandTests() {
    }

    /** Another mod's command, for the name collisions. */
    static final class ModCommand extends CommandBase {
        private final String name;

        ModCommand(String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getUsage(ICommandSender sender) {
            return "/" + name;
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
        }
    }

    static MinecraftServer server() {
        return FunctionTests.server();
    }

    static int run(CommandTests.Recorder r, String line) {
        r.keys.clear();
        r.lines.clear();
        return server().getCommandManager().executeCommand(r, line);
    }

    static List<String> red(CommandTests.Recorder r) {
        List<String> out = new ArrayList<String>();
        for (ITextComponent c : r.lines) {
            if (c.getStyle().getColor() == TextFormatting.RED) {
                out.add(c.getUnformattedText());
            }
        }
        return out;
    }

    static List<String> complete(ICommandSender sender, String input) {
        return server().getCommandManager().getTabCompletions(sender, input, null);
    }

    public static void schedule() {
        then(1, "toplevel: commands", world -> {
            if (Engine.get() == null) {
                check("toplevel: engine running", false, "dataPacks.functions is off");
                return;
            }
            MinecraftServer server = server();
            WorldServer ws = (WorldServer) world;
            EntityPlayerMP p = PoseTests.player(ws, "Tl");
            BlockPos spawn = ws.getTopSolidOrLiquidBlock(ws.getSpawnPoint());
            p.setPosition(spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5);
            // In the world (1.12.2's handler turns @a into UUIDs, looked up there) and the player list (@a's source).
            ws.spawnEntity(p);
            server.getPlayerList().getPlayers().add(p);
            // and by UUID, as 1.12.2's scoreboard names an expanded @a's player
            java.util.Map<java.util.UUID, EntityPlayerMP> byUuid = net.minecraftforge.fml.common.ObfuscationReflectionHelper.getPrivateValue(
                    net.minecraft.server.management.PlayerList.class, server.getPlayerList(), "field_177454_f");
            byUuid.put(p.getUniqueID(), p);
            try {
                runAll(server, ws, p);
            } finally {
                server.getPlayerList().getPlayers().remove(p);
                byUuid.remove(p.getUniqueID());
                ws.removeEntity(p);
            }
        });
        then(1, "toplevel: name collisions", TopLevelCommandTests::collisions);
    }

    static void runAll(MinecraftServer server, WorldServer world, EntityPlayerMP p) {
        Map<String, ICommand> map = server.getCommandManager().getCommands();
        for (String name : new String[] {"fillbiome", "damage", "item", "place", "return", "data", "bossbar", "forceload", "schedule"}) {
            check("toplevel: /" + name + " is a top-level command", map.get(name) instanceof TopLevelCommands.Modern, map.get(name));
        }
        for (String name : new String[] {"execute", "scoreboard", "summon", "give", "kill", "setblock", "fill", "clone", "particle", "tellraw", "title"}) {
            ICommand c = map.get(name);
            check("toplevel: 1.12.2's /" + name + " has today's syntax behind it", c instanceof TopLevelCommands.Fallback
                    && ((TopLevelCommands.Fallback) c).vanilla().getClass().getName().startsWith("net.minecraft."), c);
        }

        CommandTests.Recorder player = new CommandTests.Recorder(server, 2, p);
        CommandTests.Recorder guest = new CommandTests.Recorder(server, 0, p);
        CommandTests.Recorder ops = new CommandTests.Recorder(server, 4, null);

        // Today's commands 1.12.2 lacks, typed by a player.
        List<String> names = complete(player, "fill");
        check("toplevel: completing \"fill\" offers fillbiome (and fill)", names.contains("fillbiome") && names.contains("fill"), names);
        check("toplevel: a level-0 player is not offered /fillbiome (today's level 2)", !complete(guest, "fill").contains("fillbiome")
                && !map.get("fillbiome").checkPermission(server, guest), complete(guest, "fill"));
        List<String> sub = complete(player, "bossbar ");
        List<String> item = complete(player, "item re");
        check("toplevel: today's commands' arguments complete through today's engine", sub.contains("add") && sub.contains("list")
                && item.contains("replace") && !item.contains("modify"), sub + " " + item);
        BlockPos at = p.getPosition();
        Biome was = world.getBiome(at);
        Biome to = was == Biomes.DESERT ? Biomes.JUNGLE : Biomes.DESERT;
        int r = run(player, "fillbiome ~ ~ ~ ~3 ~3 ~3 " + to.getRegistryName());
        check("toplevel: a player's /fillbiome ~ ~ ~ ~3 ~3 ~3 sets the biome", r == 1 && world.getBiome(at) == to && red(player).isEmpty(),
                r + " " + world.getBiome(at).getRegistryName() + " " + red(player));
        run(player, "fillbiome ~ ~ ~ ~3 ~3 ~3 " + was.getRegistryName());
        check("toplevel: and back", world.getBiome(at) == was, world.getBiome(at).getRegistryName());
        r = run(player, "fillbiome ~ ~ ~ ~3 ~3 ~3 minecraft:not_a_biome");
        check("toplevel: a bad /fillbiome fails with today's error", r == 0 && red(player).size() == 1, red(player));
        r = run(guest, "random value 1..6");
        check("toplevel: /random value 1..6 at top level (level 0)", r == 1 && red(guest).isEmpty() && !guest.lines.isEmpty(), r + " " + guest.keys);

        // Today's /execute through 1.12.2's.
        r = run(ops, "execute as @a run say hi");
        check("toplevel: today's execute as @a run say hi works through /execute", r == 1 && red(ops).isEmpty(), r + " " + ops.keys);
        p.removeTag("bcst_tl");
        r = run(ops, "execute as @a[name=" + p.getName() + "] run tag @s add bcst_tl");
        check("toplevel: today's execute as ... run tag runs as the player", r == 1 && p.getTags().contains("bcst_tl"), r + " " + ops.keys);
        p.removeTag("bcst_tl");
        r = run(ops, "execute as @n[type=player] run tag @s add bcst_tl");
        check("toplevel: today's @n selector reaches today's engine", r == 1 && p.getTags().contains("bcst_tl"), r + " " + ops.keys);
        r = run(ops, "execute as @a run nosuchcommand");
        check("toplevel: a broken line in today's syntax gets today's error", r == 0 && red(ops).size() == 1
                && !ops.keys.contains("commands.generic.usage") && red(ops).get(0).contains("<--[HERE]"), red(ops));

        // 1.12.2's own syntax, unchanged.
        r = run(ops, "execute @a ~ ~ ~ say hi");
        check("toplevel: 1.12.2's execute @a ~ ~ ~ say hi still works", r >= 1 && red(ops).isEmpty(), r + " " + ops.keys);
        p.removeTag("bcst_tl_old");
        r = run(ops, "execute " + p.getName() + " ~ ~ ~ scoreboard players tag @s add bcst_tl_old");
        check("toplevel: 1.12.2's execute <player> ~ ~ ~ <command> runs as the player", r == 1 && p.getTags().contains("bcst_tl_old"), r + " " + ops.keys);
        r = run(ops, "execute @a ~ ~");
        check("toplevel: a broken 1.12.2 line keeps 1.12.2's usage error", r == 0 && ops.keys.contains("commands.generic.usage"), ops.keys);
        run(ops, "scoreboard objectives remove bcst_tl");
        r = run(ops, "scoreboard objectives add bcst_tl dummy");
        int set = run(ops, "scoreboard players set " + p.getName() + " bcst_tl 7");
        net.minecraft.scoreboard.Scoreboard board = world.getScoreboard();
        net.minecraft.scoreboard.ScoreObjective obj = board.getObjective("bcst_tl");
        check("toplevel: 1.12.2's scoreboard players set still works", r == 1 && set == 1 && obj != null
                && board.getOrCreateScore(p.getName(), obj).getScorePoints() == 7, set + " " + ops.keys);
        set = run(ops, "scoreboard players add @a[name=" + p.getName() + "] bcst_tl 3");
        check("toplevel: 1.12.2's selector form too", set == 1 && board.getOrCreateScore(p.getName(), obj).getScorePoints() == 10, set + " " + ops.keys);
        run(ops, "scoreboard objectives remove bcst_tl");

        // 1.12.2 read the line and it failed: its own error, today's engine never runs it.
        BlockPos sb = new BlockPos(p.posX, 249, p.posZ);
        world.setBlockState(sb, Blocks.STONE.getDefaultState(), 2);
        r = run(ops, "setblock " + sb.getX() + " " + sb.getY() + " " + sb.getZ() + " minecraft:stone");
        check("toplevel: setblock onto the same block keeps 1.12.2's noChange (no fallback)", r == 0 && ops.keys.contains("commands.setblock.noChange"), ops.keys);
        // A line only today's syntax reads: setblock ... minecraft:oak_log[axis=x] names no 1.12.2 block; today's reads it as oak, axis x.
        r = run(ops, "setblock " + sb.getX() + " " + sb.getY() + " " + sb.getZ() + " minecraft:oak_log[axis=x]");
        check("toplevel: setblock with today's [state] falls back to today's", r == 1 && world.getBlockState(sb).getBlock() == Blocks.LOG
                && red(ops).isEmpty(), world.getBlockState(sb) + " " + ops.keys);
        world.setBlockToAir(sb);

        // A selector only today's syntax reads, through 1.12.2's /kill.
        List<EntityPig> pigs = new ArrayList<EntityPig>();
        for (int i = 0; i < 2; i++) {
            EntityPig pig = new EntityPig(world);
            pig.setPosition(p.posX + 2 + i, p.posY, p.posZ);
            pig.setNoAI(true);
            pig.addTag("bcst_tl_pig");
            world.spawnEntity(pig);
            pigs.add(pig);
        }
        r = run(ops, "kill @e[type=minecraft:pig,tag=bcst_tl_pig,limit=1]");
        int dead = (dead(pigs.get(0)) ? 1 : 0) + (dead(pigs.get(1)) ? 1 : 0);
        check("toplevel: kill @e[...,limit=1] (today's selector) kills one", r == 1 && dead == 1, dead + " " + ops.keys);
        r = run(ops, "kill @e[type=pig,tag=bcst_tl_pig]");
        check("toplevel: 1.12.2's kill @e[type=pig,tag=...] still works", r >= 1 && dead(pigs.get(0)) && dead(pigs.get(1)), ops.keys);

        // Today's subcommands completed through 1.12.2's /execute, 1.12.2's own still offered.
        List<String> ex = complete(ops, "execute ");
        check("toplevel: completing /execute offers today's as and 1.12.2's player names", ex.contains("as") && ex.contains(p.getName()), ex);
        ex = complete(ops, "execute as @a ");
        check("toplevel: after execute as @a, today's subcommands only", ex.contains("run") && ex.contains("at") && !ex.contains(p.getName()), ex);
        ex = complete(ops, "scoreboard ");
        check("toplevel: completing /scoreboard still offers 1.12.2's teams", ex.contains("teams") && ex.contains("objectives"), ex);

        // A command block runs the same way.
        BlockPos cb = new BlockPos(p.posX, 250, p.posZ);
        world.setBlockState(cb, Blocks.COMMAND_BLOCK.getDefaultState(), 2);
        TileEntityCommandBlock te = (TileEntityCommandBlock) world.getTileEntity(cb);
        p.removeTag("bcst_tl_cb");
        // The dev server has enable-command-block=false: the block's own sender, through the same command manager trigger() calls.
        r = server.getCommandManager().executeCommand(te.getCommandBlockLogic(), "execute as @a[name=" + p.getName() + "] run tag @s add bcst_tl_cb");
        check("toplevel: a command block runs today's execute", r == 1 && p.getTags().contains("bcst_tl_cb"), r + " " + te.getCommandBlockLogic().getLastOutput());
        world.setBlockToAir(cb);
        p.removeTag("bcst_tl");
        p.removeTag("bcst_tl_old");
        p.removeTag("bcst_tl_cb");
    }

    static boolean dead(EntityPig pig) {
        return pig.isDead || pig.getHealth() <= 0;
    }

    static void collisions(net.minecraft.world.World world) {
        Engine e = Engine.get();
        if (e == null) {
            return;
        }
        MinecraftServer server = server();
        Map<String, ICommand> map = server.getCommandManager().getCommands();
        ICommand damage = map.get("damage");
        ICommand summon = map.get("summon");
        ModCommand modDamage = new ModCommand("damage");
        ModCommand modSummon = new ModCommand("summon");
        map.put("damage", modDamage);
        map.put("summon", modSummon);
        try {
            TopLevelCommands.install(server, e);
            check("toplevel: another mod's /damage keeps the name", map.get("damage") == modDamage && TopLevelCommands.skipped().contains("damage"),
                    map.get("damage") + " " + TopLevelCommands.skipped());
            check("toplevel: another mod's /summon is not wrapped", map.get("summon") == modSummon && TopLevelCommands.skipped().contains("summon")
                    && !TopLevelCommands.wrapped().contains("summon"), map.get("summon"));
            check("toplevel: today's /damage stays in the engine", e.command("damage") != null, "");
        } finally {
            map.put("damage", damage);
            map.put("summon", summon);
            TopLevelCommands.install(server, e);
        }
        check("toplevel: reinstalled as before", map.get("damage") instanceof TopLevelCommands.Modern && map.get("summon") instanceof TopLevelCommands.Fallback
                && !TopLevelCommands.skipped().contains("damage") && !TopLevelCommands.skipped().contains("summon"), TopLevelCommands.skipped());
    }
}
