package com.exiledradio.backportcore.selftest.mcfunction;

import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.Functions;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.selftest.entity.PoseTests;
import com.exiledradio.backportcore.structure.ModernItems;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.block.BlockCrops;
import net.minecraft.command.ICommand;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Engine fixes from play-testing real packs, each with a cut-down pack of the failing lines: a one-letter namespace
 * (Health), {@code /advancement} with today's selectors (BlazeandCave's), wrapping rotation ranges (Mine Treasure),
 * statistics 1.12.2 lacks (Mine Treasure, Enchants Plus), inline predicates and slot sources (Dungeons & Taverns),
 * line continuation (Enchantments Encore), {@code fill ... replace <filter> destroy} (More Enchants) and quoted
 * {@code /datapack} names. Group {@code playtestfixes} (also run with {@code functions}).
 */
public final class FunctionSyntaxTests {

    static final String NS = "bcst_ptf";
    static final String OBJ = "bcst_ptf";
    static final String SPACED = "bcst ptf q";

    static BlockPos at;
    static EntityPlayerMP player;

    private FunctionSyntaxTests() {
    }

    static MinecraftServer server() {
        return FunctionTests.server();
    }

    static File pack() {
        return new File(PackRepository.globalFolder(), NS);
    }

    static void write(String path, String text) throws IOException {
        File f = new File(pack(), path);
        File dir = f.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("could not make " + dir);
        }
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    static void fn(String name, String... lines) throws IOException {
        write("data/" + NS + "/function/" + name + ".mcfunction", String.join("\n", lines) + "\n");
    }

    static int run(String line) {
        return FunctionTests.run(line);
    }

    /** As the test player ({@code @s}). */
    static int runAs(String line) {
        Engine e = Engine.get();
        return e == null ? Integer.MIN_VALUE : e.run(Source.entity(player, 2), line);
    }

    static int score(World w, String holder, String objective) {
        Scoreboard sb = w.getScoreboard();
        ScoreObjective o = sb.getObjective(objective);
        if (o == null || !sb.entityHasObjective(holder, o)) {
            return Integer.MIN_VALUE;
        }
        return sb.getOrCreateScore(holder, o).getScorePoints();
    }

    static boolean parsed(String id) {
        Functions f = Functions.get();
        return f != null && f.function(Functions.id(id)) != null;
    }

    static String failed(String id) {
        Functions f = Functions.get();
        return f == null ? "no functions" : String.valueOf(f.failed.get(Functions.id(id)));
    }

    static void removeObjective(World w, String name) {
        ScoreObjective o = w.getScoreboard().getObjective(name);
        if (o != null) {
            w.getScoreboard().removeObjective(o);
        }
    }

    public static void schedule() {
        then(1, "playtest fixes: setup", world -> {
            at = new BlockPos(world.getSpawnPoint().getX() + 8, 220, world.getSpawnPoint().getZ() + 8);
            write("pack.mcmeta", "{\"pack\":{\"pack_format\":48,\"description\":\"playtest fixes self-test\"}}");
            write("data/minecraft/tags/function/load.json", "{\"values\":[\"" + NS + ":load\",\"x:init\"]}");
            fn("load", "scoreboard objectives add " + OBJ + " dummy");
            // 1: Health's data/h/function/init
            write("data/x/function/init.mcfunction", "scoreboard players add #x_init " + OBJ + " 1\n");
            // 2: BlazeandCave's reward lines
            write("data/" + NS + "/advancement/adv.json", "{\"criteria\":{\"a\":{\"trigger\":\"minecraft:impossible\"},"
                    + "\"b\":{\"trigger\":\"minecraft:impossible\"}}}");
            fn("adv", "advancement grant @a[scores={" + OBJ + "=1..},gamemode=!spectator] only " + NS + ":adv",
                    "advancement revoke @a[scores={" + OBJ + "=1..},gamemode=!spectator] only " + NS + ":adv a");
            // 3: Mine Treasure's facing checks
            fn("rot", "execute if entity @s[y_rotation=316..44] run return 1", "execute if entity @s[x_rotation=80..-80] run return 2", "return 0");
            // 4: Mine Treasure's mt:init, Enchants Plus's load
            fn("stats", "scoreboard objectives add bcst_ptf_t minecraft.used:minecraft.trident",
                    "scoreboard objectives add bcst_ptf_w minecraft.mined:minecraft.wheat",
                    "scoreboard objectives add bcst_ptf_n minecraft.crafted:minecraft.no_such_item");
            // 5: Dungeons & Taverns' inline predicates
            fn("pred", "execute if predicate {predicate:{structures:\"#" + NS + ":none\"},type:\"minecraft:location_check\"} run return 1",
                    "execute if predicate {condition:\"minecraft:random_chance\",chance:1.0} run return 2", "return 0");
            // 6: Dungeons & Taverns' slot sources
            write("data/" + NS + "/slot_source/sticks.json", "{\"type\":\"minecraft:filtered\",\"item_filter\":{\"items\":\"minecraft:stick\"},"
                    + "\"slot_source\":[{\"type\":\"minecraft:slot_range\",\"source\":\"this\",\"slots\":\"hotbar.*\"},"
                    + "{\"type\":\"minecraft:slot_range\",\"source\":\"this\",\"slots\":\"weapon.*\"}]}");
            write("data/" + NS + "/item_modifier/ten.json", "{\"function\":\"minecraft:set_count\",\"count\":10}");
            fn("slots", "item modify entity @s " + NS + ":sticks " + NS + ":ten");
            // 7: Enchantments Encore's continued lines
            fn("cont", "execute run \\", "    scoreboard players add #cont " + OBJ + " 1", "$scoreboard players set #mcont " + OBJ + " \\", "  $(v)");
            // 8: More Enchants' harvest
            fn("fill", "fill ~-1 ~ ~-1 ~1 ~ ~1 air replace minecraft:wheat[age=7] destroy");
            // 9: a pack whose name has a space
            File spaced = new File(PackRepository.globalFolder(), SPACED);
            if (!spaced.isDirectory() && !spaced.mkdirs()) {
                throw new IOException("could not make " + spaced);
            }
            Files.write(new File(spaced, "pack.mcmeta").toPath(), "{\"pack\":{\"pack_format\":48,\"description\":\"spaced\"}}".getBytes(StandardCharsets.UTF_8));
            FunctionTests.reload();
            server().getAdvancementManager().reload();
        });
        then(3, "playtest fixes: one-letter namespace", world -> {
            check("ptf: x:init loads (not folded into minecraft:init)", parsed("x:init")
                    && Functions.get().function(new ResourceLocation("x", "init")) != null, failed("x:init"));
            check("ptf: x:init ran from #minecraft:load", score(world, "#x_init", OBJ) == 1, score(world, "#x_init", OBJ));
            run("function x:init");
            check("ptf: /function x:init", score(world, "#x_init", OBJ) == 2, score(world, "#x_init", OBJ));
            check("ptf: Functions.id keeps a one-letter namespace", "x".equals(Functions.id("x:init").getNamespace()), Functions.id("x:init"));
        });
        then(1, "playtest fixes: advancement", world -> {
            player = PoseTests.player((WorldServer) world, "Ptf");
            player.setPosition(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
            Advancement adv = server().getAdvancementManager().getAdvancement(new ResourceLocation(NS, "adv"));
            check("ptf: pack advancement loaded", adv != null, "");
            if (adv == null) {
                return;
            }
            check("ptf: /advancement in a function parses", parsed(NS + ":adv"), failed(NS + ":adv"));
            String sel = "@s[scores={" + OBJ + "=1..},gamemode=!spectator]";
            run("scoreboard players set " + player.getName() + " " + OBJ + " 0");
            check("ptf: advancement grant skips a player the selector leaves out", runAs("advancement grant " + sel + " only " + NS + ":adv") == 0
                    && !player.getAdvancements().getProgress(adv).hasProgress(), "");
            run("scoreboard players set " + player.getName() + " " + OBJ + " 1");
            int granted = runAs("advancement grant " + sel + " only " + NS + ":adv");
            AdvancementProgress p = player.getAdvancements().getProgress(adv);
            check("ptf: advancement grant only (scores=, gamemode=!)", granted == 1 && p.isDone(), granted);
            check("ptf: advancement grant again fails (already has it)", runAs("advancement grant " + sel + " only " + NS + ":adv") == 0, "");
            int revoked = runAs("advancement revoke " + sel + " only " + NS + ":adv a");
            p = player.getAdvancements().getProgress(adv);
            check("ptf: advancement revoke one criterion", revoked == 1 && !p.isDone() && p.getCriterionProgress("b").isObtained()
                    && !p.getCriterionProgress("a").isObtained(), revoked);
            check("ptf: advancement unknown criterion fails", runAs("advancement grant @s only " + NS + ":adv zz") == 0, "");
            int all = runAs("advancement revoke @s through " + NS + ":adv");
            check("ptf: advancement revoke through", all == 1 && !player.getAdvancements().getProgress(adv).hasProgress(), all);
        });
        then(1, "playtest fixes: rotation ranges", world -> {
            check("ptf: a function with y_rotation=316..44 parses", parsed(NS + ":rot"), failed(NS + ":rot"));
            player.rotationYaw = 0F;
            player.rotationPitch = 0F;
            check("ptf: facing 0 is in 316..44", runAs("execute if entity @s[y_rotation=316..44]") == 1, "");
            check("ptf: facing 350 (-10) is in 316..44", runAs("execute if entity @s[y_rotation=316..44]") == 1 && (player.rotationYaw = 350F) == 350F
                    && runAs("execute if entity @s[y_rotation=316..44]") == 1, "");
            player.rotationYaw = 90F;
            check("ptf: facing 90 is not in 316..44", runAs("execute if entity @s[y_rotation=316..44]") == 0, "");
            player.rotationYaw = 0F;
            player.rotationPitch = 85F;
            check("ptf: x_rotation=80..-80 wraps too", runAs("function " + NS + ":rot") == 1 && (player.rotationYaw = 90F) == 90F
                    && runAs("function " + NS + ":rot") == 2, "");
            player.rotationYaw = 0F;
            player.rotationPitch = 0F;
        });
        then(1, "playtest fixes: statistics", world -> {
            check("ptf: a load function with used:trident and mined:wheat parses", parsed(NS + ":stats"), failed(NS + ":stats"));
            for (String o : new String[] {"bcst_ptf_t", "bcst_ptf_w", "bcst_ptf_n"}) {
                removeObjective(world, o);
            }
            run("function " + NS + ":stats");
            boolean trident = ModernItems.item("minecraft:trident") != null;
            ScoreObjective t = world.getScoreboard().getObjective("bcst_ptf_t");
            check("ptf: minecraft.used:minecraft.trident makes an objective", t != null
                    && (trident ? t.getCriteria().getName().startsWith("stat.useItem.") : "dummy".equals(t.getCriteria().getName())),
                    t == null ? null : t.getCriteria().getName() + ", trident here " + trident);
            ScoreObjective w = world.getScoreboard().getObjective("bcst_ptf_w");
            check("ptf: minecraft.mined:minecraft.wheat is Core's statistic", w != null && "stat.mineBlock.minecraft.wheat".equals(w.getCriteria().getName()),
                    w == null ? null : w.getCriteria().getName());
            check("ptf: an id nothing adds still makes an objective", world.getScoreboard().getObjective("bcst_ptf_n") != null, "");
            check("ptf: a custom statistic that does not exist still fails", run("scoreboard objectives add bcst_ptf_x minecraft.custom:minecraft.no_such_stat") == 0, "");
            BlockPos crop = at.east(4);
            world.setBlockState(crop.down(), Blocks.FARMLAND.getDefaultState(), 2);
            world.setBlockState(crop, Blocks.WHEAT.getDefaultState().withProperty(BlockCrops.AGE, 7), 2);
            player.interactionManager.tryHarvestBlock(crop);
            check("ptf: breaking wheat counts minecraft.mined:minecraft.wheat", world.isAirBlock(crop) && score(world, player.getName(), "bcst_ptf_w") == 1,
                    world.getBlockState(crop) + ", " + score(world, player.getName(), "bcst_ptf_w"));
            world.setBlockToAir(crop.down());
            for (EntityItem i : world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(crop).grow(2))) {
                i.setDead();
            }
            for (String o : new String[] {"bcst_ptf_t", "bcst_ptf_w", "bcst_ptf_n"}) {
                removeObjective(world, o);
            }
        });
        then(1, "playtest fixes: inline predicates", world -> {
            check("ptf: inline predicates parse", parsed(NS + ":pred"), failed(NS + ":pred"));
            check("ptf: inline random_chance 1.0", run("execute if predicate {condition:\"minecraft:random_chance\",chance:1.0}") == 1, "");
            check("ptf: inline random_chance 0.0", run("execute if predicate {condition:\"minecraft:random_chance\",chance:0.0}") == 0
                    && run("execute unless predicate {type:\"minecraft:random_chance\",chance:0.0}") == 1, "");
            check("ptf: inline list", run("execute if predicate [{condition:\"minecraft:random_chance\",chance:1.0},{condition:\"minecraft:random_chance\",chance:1.0}]") == 1
                    && run("execute if predicate [{condition:\"minecraft:random_chance\",chance:1.0},{condition:\"minecraft:random_chance\",chance:0.0}]") == 0, "");
            check("ptf: inline entity_properties", runAs("execute if predicate {condition:\"minecraft:entity_properties\",entity:\"this\",predicate:{type:\"minecraft:player\"}}") == 1
                    && runAs("execute if predicate {condition:\"minecraft:entity_properties\",entity:\"this\",predicate:{type:\"minecraft:pig\"}}") == 0, "");
            String here = "execute positioned 5 %s 5 if predicate {condition:\"minecraft:location_check\",predicate:{dimension:\"minecraft:overworld\",position:{y:{min:60,max:62}}}}";
            check("ptf: a location test where the command runs, with no entity", run(String.format(here, "61")) == 1
                    && run(String.format(here, "90")) == 0, "");
            check("ptf: an id still works", run("execute if predicate " + NS + ":missing") == 0, "");
        });
        then(1, "playtest fixes: slot sources", world -> {
            check("ptf: item modify with a slot source parses", parsed(NS + ":slots"), failed(NS + ":slots"));
            player.inventory.clear();
            player.inventory.currentItem = 0;
            player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK));
            player.inventory.setInventorySlotContents(1, new ItemStack(Blocks.DIRT));
            player.inventory.setInventorySlotContents(2, new ItemStack(Items.STICK, 2));
            player.setHeldItem(net.minecraft.util.EnumHand.OFF_HAND, new ItemStack(Items.STICK, 3));
            int r = runAs("function " + NS + ":slots");
            List<ItemStack> inv = player.inventory.mainInventory;
            check("ptf: item modify <slot source> changes each matching slot", inv.get(0).getCount() == 10 && inv.get(2).getCount() == 10
                    && inv.get(1).getCount() == 1 && player.getHeldItemOffhand().getCount() == 10,
                    inv.get(0) + ", " + inv.get(1) + ", " + inv.get(2) + ", " + player.getHeldItemOffhand() + ", r " + r);
            inv.get(0).setCount(1);
            check("ptf: item modify <slot> still works", runAs("item modify entity @s weapon.mainhand " + NS + ":ten") == 1 && inv.get(0).getCount() == 10, inv.get(0));
            check("ptf: item modify with an unknown slot source fails", runAs("item modify entity @s " + NS + ":nope " + NS + ":ten") == 0, "");
            player.inventory.clear();
        });
        then(1, "playtest fixes: line continuation", world -> {
            check("ptf: continued lines parse", parsed(NS + ":cont"), failed(NS + ":cont"));
            run("function " + NS + ":cont {v:7}");
            check("ptf: 'run \\' joins the indented next line", score(world, "#cont", OBJ) == 1, score(world, "#cont", OBJ));
            check("ptf: a macro line continues", score(world, "#mcont", OBJ) == 7, score(world, "#mcont", OBJ));
        });
        then(1, "playtest fixes: fill replace destroy", world -> {
            check("ptf: fill ... replace <filter> destroy parses", parsed(NS + ":fill"), failed(NS + ":fill"));
            BlockPos c = at.up(4);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    world.setBlockState(c.add(dx, -1, dz), Blocks.FARMLAND.getDefaultState(), 2);
                    world.setBlockState(c.add(dx, 0, dz), Blocks.WHEAT.getDefaultState().withProperty(BlockCrops.AGE, dx == 1 && dz == 1 ? 3 : 7), 2);
                }
            }
            Engine e = Engine.get();
            int r = e == null ? Integer.MIN_VALUE : e.run(Source.server(server()).withWorld((WorldServer) world)
                    .withPos(new net.minecraft.util.math.Vec3d(c.getX() + 0.5, c.getY(), c.getZ() + 0.5)), "function " + NS + ":fill");
            boolean ripeGone = world.isAirBlock(c) && world.isAirBlock(c.add(-1, 0, -1));
            boolean youngKept = world.getBlockState(c.add(1, 0, 1)).getBlock() == Blocks.WHEAT;
            AxisAlignedBB box = new AxisAlignedBB(c).grow(3);
            List<EntityItem> drops = world.getEntitiesWithinAABB(EntityItem.class, box);
            check("ptf: fill destroy removes only the filter's blocks and drops them", ripeGone && youngKept && !drops.isEmpty(),
                    "ripe gone " + ripeGone + ", young kept " + youngKept + ", drops " + drops.size() + ", r " + r);
            for (EntityItem i : drops) {
                i.setDead();
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    world.setBlockToAir(c.add(dx, 0, dz));
                    world.setBlockToAir(c.add(dx, -1, dz));
                }
            }
        });
        then(1, "playtest fixes: quoted datapack names", world -> {
            MinecraftServer server = server();
            String id = "global/" + SPACED;
            PackRepository.Pack pk = PackRepository.find(id);
            check("ptf: the spaced pack is listed", pk != null, "");
            if (pk == null) {
                return;
            }
            int r = server.getCommandManager().executeCommand(server, "datapack disable \"" + id + "\"");
            check("ptf: /datapack disable \"global/bcst ptf q\"", r > 0 && !PackRepository.find(id).enabled(), r);
            r = server.getCommandManager().executeCommand(server, "datapack enable '" + id + "'");
            check("ptf: /datapack enable in single quotes", r > 0 && PackRepository.find(id).enabled(), r);
            ICommand dp = server.getCommandManager().getCommands().get("datapack");
            List<String> first = dp.getTabCompletions(server, server, new String[] {"disable", "\"global/bcst"}, null);
            List<String> later = dp.getTabCompletions(server, server, new String[] {"disable", "\"global/bcst", "pt"}, null);
            check("ptf: /datapack suggests a spaced name quoted", first.contains("\"" + id + "\"") && later.contains("ptf q\""), first + " / " + later);
        });
        then(1, "playtest fixes: cleanup", world -> {
            removeObjective(world, OBJ);
            player = null;
            PackRepository.Pack pk = PackRepository.find("global/" + SPACED);
            if (pk != null && !pk.enabled()) {
                PackRepository.setEnabled(pk, true);
            }
            FunctionTests.deleteTree(new File(PackRepository.globalFolder(), SPACED));
            FunctionTests.deleteTree(pack());
            FunctionTests.reload();
            server().getAdvancementManager().reload();
            check("ptf: pack gone after reload", !parsed("x:init") && !parsed(NS + ":adv"), "");
        });
    }
}
