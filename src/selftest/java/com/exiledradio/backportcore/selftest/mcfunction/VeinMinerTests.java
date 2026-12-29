package com.exiledradio.backportcore.selftest.mcfunction;

import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.mcfunction.Functions;
import com.exiledradio.backportcore.selftest.entity.PoseTests;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * VeinMiner 1.3.6 (Miraculixx), cut down to its pickaxe path with the same commands: a {@code minecraft.used} score
 * for the tool, a {@code minecraft.mined} score for the ore, then {@code at @n[type=item,nbt={Age:0s},distance=..5.0]}
 * to find where the block broke, and a recursive {@code positioned}/{@code if block}/{@code setblock ... destroy} walk.
 * The block is broken the way a client's dig packet breaks it: in the server's task queue, after the tick's start and
 * before the worlds tick, so the drop is still {@code Age:0s} only if the tick functions run after the queue, as
 * today's game runs them. Also its sneak setting ({@code input.sneak}). Group {@code veinminer} (also run with
 * {@code functions}).
 */
public final class VeinMinerTests {

    static final String NS = "bcst_vein";
    static final String[] OBJECTIVES = {NS + ".settings", NS + ".cooldown", NS + ".silk", NS + ".enchantment",
            NS + ".b.minecraft.coal_ore", NS + ".b.minecraft.iron_ore", NS + ".t.minecraft.iron_pickaxe", NS + ".t.minecraft.diamond_pickaxe"};

    /** The vein: five connected coal ore, an L with a step up. The player breaks the first. */
    static final BlockPos[] VEIN = {new BlockPos(0, 0, 0), new BlockPos(1, 0, 0), new BlockPos(2, 0, 0), new BlockPos(2, 0, 1), new BlockPos(2, 1, 1)};

    static BlockPos at;
    static EntityPlayerMP player;
    static final AtomicBoolean broke = new AtomicBoolean();

    private VeinMinerTests() {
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

    static void writePack() throws IOException {
        String d = NS + ":data";
        write("pack.mcmeta", "{\"pack\":{\"pack_format\":121,\"description\":\"VeinMiner self-test\",\"min_format\":[121,0],\"max_format\":121}}");
        write("data/minecraft/tags/function/load.json", "{\"values\":[\"" + NS + ":internal/setup\"]}");
        write("data/minecraft/tags/function/tick.json", "{\"values\":[\"" + NS + ":internal/tick\"]}");
        write("data/" + NS + "/predicate/sneaking.json", "{\"type\":\"minecraft:entity_properties\",\"entity\":\"this\","
                + "\"predicate\":{\"minecraft:type_specific/player\":{\"input\":{\"sneak\":true}}}}");
        fn("internal/setup",
                "scoreboard objectives add " + NS + ".settings dummy",
                "scoreboard objectives add " + NS + ".cooldown dummy",
                "scoreboard objectives add " + NS + ".silk dummy",
                "scoreboard objectives add " + NS + ".enchantment dummy",
                "data modify storage " + d + " category set value {pickaxe: 1b, shovel: 1b, axe: 1b, hoe: 1b}",
                "execute unless score init " + NS + ".settings matches 1.. run function " + NS + ":_reset",
                "execute unless score sneak " + NS + ".settings matches 0.. run scoreboard players set sneak " + NS + ".settings 0",
                "execute unless score disabled " + NS + ".settings matches 0.. run scoreboard players set disabled " + NS + ".settings 0",
                "execute unless score default " + NS + ".cooldown matches 0.. run scoreboard players set default " + NS + ".cooldown 10",
                "scoreboard players set init " + NS + ".settings 1");
        fn("_reset",
                "data remove storage " + d + " blocks",
                "data modify storage " + d + " blocks.shovel set value []",
                "function " + NS + ":block_add {namespace: \"minecraft\", id: \"coal_ore\", category: \"pickaxe\"}",
                "function " + NS + ":block_add {namespace: \"minecraft\", id: \"iron_ore\", category: \"pickaxe\"}",
                "data remove storage " + d + " tools",
                "data modify storage " + d + " tools.shovel set value []",
                "function " + NS + ":tool_add {namespace: \"minecraft\", id: \"iron_pickaxe\", category: \"pickaxe\"}",
                "function " + NS + ":tool_add {namespace: \"minecraft\", id: \"diamond_pickaxe\", category: \"pickaxe\"}",
                "scoreboard players set sneak " + NS + ".settings 0",
                "scoreboard players set disabled " + NS + ".settings 0",
                "scoreboard players set default " + NS + ".cooldown 10");
        fn("block_add",
                "$execute unless data storage " + d + " category.$(category) run return fail",
                "$data modify storage " + d + " blocks.$(category) append value {\"namespace\":\"$(namespace)\", \"id\":\"$(id)\"}",
                "$scoreboard objectives add " + NS + ".b.$(namespace).$(id) minecraft.mined:$(namespace).$(id)",
                "$scoreboard players reset @a " + NS + ".b.$(namespace).$(id)");
        fn("tool_add",
                "$execute unless data storage " + d + " category.$(category) run return fail",
                "$data modify storage " + d + " tools.$(category) append value {\"namespace\":\"$(namespace)\", \"id\":\"$(id)\"}",
                "$scoreboard objectives add " + NS + ".t.$(namespace).$(id) minecraft.used:$(namespace).$(id)",
                "$scoreboard players reset @a " + NS + ".t.$(namespace).$(id)");
        fn("internal/tick",
                "execute if score disabled " + NS + ".settings matches 1 run return 0",
                "function " + NS + ":internal/check/_general",
                "execute as @a run execute unless score @s " + NS + ".cooldown matches 0.. run scoreboard players set @s " + NS + ".cooldown 0",
                "execute as @a[scores={" + NS + ".cooldown=1..}] run scoreboard players remove @s " + NS + ".cooldown 1");
        fn("internal/check/_general",
                "scoreboard players set c " + NS + ".settings 0",
                "execute store result score c " + NS + ".settings run data get storage " + d + " tools.pickaxe",
                "execute unless score c " + NS + ".settings matches 0 run function " + NS + ":internal/check/pickaxe",
                "execute store result score c " + NS + ".settings run data get storage " + d + " tools.shovel",
                "execute unless score c " + NS + ".settings matches 0 run function " + NS + ":internal/check/shovel");
        for (String tool : new String[] {"pickaxe", "shovel"}) {
            fn("internal/check/" + tool,
                    "data modify storage " + d + " temp0.list set from storage " + d + " tools." + tool,
                    "data modify storage " + d + " temp0.type set value \"" + tool + "\"",
                    "function " + NS + ":internal/check/_loop");
        }
        fn("internal/check/_loop",
                "data modify storage " + d + " temp0.current set from storage " + d + " temp0.list[-1]",
                "data remove storage " + d + " temp0.list[-1]",
                "function " + NS + ":internal/check/_loopi with storage " + d + " temp0.current",
                "execute store result score l0 " + NS + ".settings run data get storage " + d + " temp0.list",
                "execute if score l0 " + NS + ".settings matches 1.. run function " + NS + ":internal/check/_loop");
        fn("internal/check/_loopi",
                "$execute as @a[scores={" + NS + ".t.$(namespace).$(id)=1..}] at @s run function " + NS + ":internal/check/_mine with storage " + d + " temp0.current");
        fn("internal/check/_mine",
                "$scoreboard players reset @s " + NS + ".t.$(namespace).$(id)",
                "execute if score init " + NS + ".enchantment matches 1 unless entity @s[nbt={SelectedItem:{components:{\"minecraft:enchantments\":{\"veinminer-enchantment:veinminer\": 1}}}}] run return fail",
                "scoreboard players set @s " + NS + ".enchantment 0",
                "execute if score sneak " + NS + ".settings matches 1 unless predicate " + NS + ":sneaking run return fail",
                "execute if entity @s[scores={" + NS + ".cooldown=1..}] run return fail",
                "scoreboard players set @s " + NS + ".silk 0",
                "execute if entity @s[nbt={SelectedItem:{components:{\"minecraft:enchantments\":{\"minecraft:fortune\": 1}}}}] run scoreboard players set @s " + NS + ".silk 1",
                "execute if entity @s[nbt={SelectedItem:{components:{\"minecraft:enchantments\":{\"minecraft:silk_touch\": 1}}}}] run scoreboard players set @s " + NS + ".silk 10",
                "function " + NS + ":internal/check/perform_mine with storage " + d + " temp0");
        fn("internal/check/perform_mine",
                "$execute store result score c " + NS + ".settings run data get storage " + d + " blocks.$(type)",
                "execute if score c " + NS + ".settings matches 0 run return fail",
                "$data modify storage " + d + " temp1.list set from storage " + d + " blocks.$(type)",
                "function " + NS + ":internal/mine/_loop");
        fn("internal/mine/_loop",
                "data modify storage " + d + " temp1.current set from storage " + d + " temp1.list[-1]",
                "data remove storage " + d + " temp1.list[-1]",
                "function " + NS + ":internal/mine/_loopi with storage " + d + " temp1.current",
                "execute store result score l1 " + NS + ".settings run data get storage " + d + " temp1.list",
                "execute if score l1 " + NS + ".settings matches 1.. run function " + NS + ":internal/mine/_loop");
        fn("internal/mine/_loopi",
                "$execute if entity @s[scores={" + NS + ".b.$(namespace).$(id)=1..}] anchored eyes positioned ^ ^ ^1.5 at @n[type=item,nbt={Age:0s},distance=..5.0] run function " + NS + ":internal/mine/check_aligning",
                "$scoreboard players reset @s " + NS + ".b.$(namespace).$(id)",
                "scoreboard players operation @s " + NS + ".cooldown = default " + NS + ".cooldown");
        fn("internal/mine/check_aligning",
                "execute positioned ~ ~ ~1 run function " + NS + ":internal/mine/try with storage " + d + " temp1.current",
                "execute positioned ~ ~ ~-1 run function " + NS + ":internal/mine/try with storage " + d + " temp1.current",
                "execute positioned ~1 ~ ~ run function " + NS + ":internal/mine/try with storage " + d + " temp1.current",
                "execute positioned ~-1 ~ ~ run function " + NS + ":internal/mine/try with storage " + d + " temp1.current",
                "execute positioned ~ ~1 ~ run function " + NS + ":internal/mine/try with storage " + d + " temp1.current",
                "execute positioned ~ ~-1 ~ run function " + NS + ":internal/mine/try with storage " + d + " temp1.current");
        fn("internal/mine/try",
                "$execute if block ~ ~ ~ $(namespace):$(id) run function " + NS + ":internal/mine/mine");
        fn("internal/mine/mine",
                "execute unless block ~ ~ ~ air run setblock ~ ~ ~ air destroy",
                "function " + NS + ":internal/mine/check_aligning");
    }

    static void placeVein(World world) {
        for (BlockPos p : VEIN) {
            world.setBlockState(at.add(p), Blocks.COAL_ORE.getDefaultState(), 2);
        }
    }

    static int left(World world) {
        int n = 0;
        for (BlockPos p : VEIN) {
            if (world.getBlockState(at.add(p)).getBlock() == Blocks.COAL_ORE) {
                n++;
            }
        }
        return n;
    }

    static void clearAround(World world) {
        for (BlockPos p : VEIN) {
            world.setBlockToAir(at.add(p));
        }
        for (EntityItem i : world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(at).grow(6))) {
            i.setDead();
        }
    }

    /**
     * Breaks the vein's first block as a client's dig packet does: queued from another thread, so it runs in the next
     * tick's task queue (after the tick's start, before the worlds tick), not in this self-test step.
     */
    static void digLikeAClient(WorldServer world) throws InterruptedException {
        broke.set(false);
        final MinecraftServer server = world.getMinecraftServer();
        Thread t = new Thread(() -> server.addScheduledTask(() -> broke.set(player.interactionManager.tryHarvestBlock(at))), "bcst vein dig");
        t.start();
        t.join();
    }

    /** One case: sets the pack's sneak setting and the player's sneaking, places the vein, digs. */
    static void dig(World world, int sneakSetting, boolean sneaking) throws InterruptedException {
        clearAround(world);
        placeVein(world);
        player.inventory.clear();
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        player.setSneaking(sneaking);
        run("scoreboard players set sneak " + NS + ".settings " + sneakSetting);
        digLikeAClient((WorldServer) world);
    }

    public static void schedule() {
        then(1, "veinminer: setup", world -> {
            at = new BlockPos(world.getSpawnPoint().getX() - 40, 200, world.getSpawnPoint().getZ() + 40);
            for (String o : OBJECTIVES) {
                run("scoreboard objectives remove " + o);
            }
            run("data remove storage " + NS + ":data blocks");
            writePack();
            FunctionTests.reload();
        });
        then(3, "veinminer: loaded", world -> {
            Functions f = Functions.get();
            StringBuilder failed = new StringBuilder();
            if (f != null) {
                f.failed.forEach((k, v) -> {
                    if (k.getNamespace().equals(NS)) {
                        failed.append(k).append(": ").append(v).append("; ");
                    }
                });
            }
            check("veinminer: every function parses", f != null && failed.length() == 0, failed);
            check("veinminer: load ran (init 1, stat objectives made)", Integer.valueOf(1).equals(FunctionPackTests.score(world.getScoreboard(), "init", NS + ".settings"))
                    && com.exiledradio.backportcore.mcfunction.arg.Objectives.find(world.getScoreboard(), null, NS + ".b.minecraft.coal_ore") != null
                    && com.exiledradio.backportcore.mcfunction.arg.Objectives.find(world.getScoreboard(), null, NS + ".t.minecraft.iron_pickaxe") != null,
                    FunctionPackTests.score(world.getScoreboard(), "init", NS + ".settings"));
            player = PoseTests.player((WorldServer) world, "Vein");
            // west of the vein, facing east, eyes level with it: ^ ^ ^1.5 lands near the first block, as a player mining it
            player.setPositionAndRotation(at.getX() - 1.5, at.getY() - 1.1, at.getZ() + 0.5, -90F, 0F);
            player.rotationYawHead = -90F;
            server().getPlayerList().getPlayers().add(player);
            world.playerEntities.add(player);
            dig(world, 0, false);
        });
        then(4, "veinminer: default (sneak off), standing", world -> {
            check("veinminer: the dig broke the first block", broke.get(), world.getBlockState(at));
            check("veinminer: standing with sneak off mines the whole vein", left(world) == 0, left(world) + " of " + VEIN.length + " coal ore left");
        });
        then(15, "veinminer: default (sneak off), sneaking", world -> dig(world, 0, true));
        then(4, "veinminer: default (sneak off), sneaking result", world -> {
            check("veinminer: sneaking with sneak off still mines the whole vein", broke.get() && left(world) == 0, left(world) + " left");
        });
        then(15, "veinminer: sneak on, standing", world -> dig(world, 1, false));
        then(4, "veinminer: sneak on, standing result", world -> {
            check("veinminer: standing with sneak on mines one block", broke.get() && left(world) == VEIN.length - 1, left(world) + " left");
        });
        then(15, "veinminer: sneak on, sneaking", world -> dig(world, 1, true));
        then(4, "veinminer: sneak on, sneaking result", world -> {
            check("veinminer: sneaking with sneak on mines the whole vein", broke.get() && left(world) == 0, left(world) + " left");
        });
        then(1, "veinminer: cleanup", world -> {
            clearAround(world);
            player.setSneaking(false);
            server().getPlayerList().getPlayers().remove(player);
            world.playerEntities.remove(player);
            player = null;
            for (String o : OBJECTIVES) {
                run("scoreboard objectives remove " + o);
            }
            run("data remove storage " + NS + ":data blocks");
            run("data remove storage " + NS + ":data tools");
            FunctionTests.deleteTree(pack());
            FunctionTests.reload();
            check("veinminer: pack gone after reload", Functions.get() == null || Functions.get().function(Functions.id(NS + ":internal/tick")) == null, "");
        });
    }
}
