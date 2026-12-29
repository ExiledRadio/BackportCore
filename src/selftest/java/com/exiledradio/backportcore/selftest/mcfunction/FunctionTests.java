package com.exiledradio.backportcore.selftest.mcfunction;

import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.Functions;
import com.exiledradio.backportcore.mcfunction.ModernFunctions;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.selftest.entity.PoseTests;
import com.exiledradio.backportcore.structure.DataPacks;

import net.minecraft.block.BlockStairs;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Data packs, phase 7 ({@code mcfunction/}): pack functions in today's syntax. Group {@code functions}
 * ({@code -Pselftest=functions}).
 */
public final class FunctionTests {

    static final String NS = "bcst_fn";
    static final String OBJ = "bcst_fn";

    static BlockPos at;

    private FunctionTests() {
    }

    public static MinecraftServer server() {
        return FMLCommonHandler.instance().getMinecraftServerInstance();
    }

    static File pack() {
        return new File(PackRepository.globalFolder(), "bcst_fn");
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

    /** Writes the pack, reads the packs again and the functions with them. */
    static void reload() {
        PackRepository.reload();
        DataPacks.scanDropIns();
        ModernFunctions.reloadFunctions();
    }

    /** As today, nothing is placed where a chunk of the template's area isn't loaded, and none gets loaded for it. */
    private static void placeAtTheEdge(WorldServer world, BlockPos at) throws Exception {
        int cx = at.getX() >> 4;
        int cz = at.getZ() >> 4;
        while (world.getChunkProvider().getLoadedChunk(cx + 1, cz) != null) {
            cx++;
        }
        BlockPos edge = new BlockPos((cx << 4) + 12, 200, cz << 4);
        int chunks = world.getChunkProvider().getLoadedChunkCount();
        check("place: a template over the loaded area's edge fails", run("place template minecraft:igloo/igloo_top " + xyz(edge)) == 0
                && world.getChunkProvider().getLoadedChunkCount() == chunks, edge);
        check("place: a feature next to a chunk that isn't loaded fails", run("place feature minecraft:oak " + xyz(edge)) == 0
                && world.getChunkProvider().getLoadedChunkCount() == chunks, edge);
        net.minecraft.nbt.NBTTagCompound hive = net.minecraft.nbt.JsonToNBT.getTagFromJson(
                "{bees:[{entity_data:{id:\"minecraft:zombified_piglin\"},ticks_in_hive:10,min_ticks_in_hive:600}]}");
        com.exiledradio.backportcore.supply.tile.ModernTileData.upgrade(hive, null, 0);
        String id = hive.getTagList("Bees", 10).getCompoundTagAt(0).getCompoundTag("EntityData").getString("id");
        check("hive: who is inside has 1.12.2's id", "minecraft:zombie_pigman".equals(id), id);
    }

    /** A chunk's blocks on their way into the world, in sections with a list of states each. */
    private static void packedBlocks() {
        com.exiledradio.backportcore.worldgen.pack.gen.Blocks b = new com.exiledradio.backportcore.worldgen.pack.gen.Blocks(0, 0, -64, 384);
        com.exiledradio.backportcore.worldgen.pack.block.State[] all = new com.exiledradio.backportcore.worldgen.pack.block.State[256 * 384];
        java.util.Arrays.fill(all, com.exiledradio.backportcore.worldgen.pack.block.State.AIR);
        com.exiledradio.backportcore.worldgen.pack.block.State[] kinds = new com.exiledradio.backportcore.worldgen.pack.block.State[700];
        for (int i = 0; i < kinds.length; i++) {
            kinds[i] = com.exiledradio.backportcore.worldgen.pack.block.State.of("bcst:kind_" + i);
        }
        java.util.Random r = new java.util.Random(5L);
        for (int i = 0; i < 200000; i++) {
            int up = r.nextInt(320); // the highest four sections stay empty
            int kind = r.nextInt(up < 64 ? kinds.length : 9);
            int column = r.nextInt(256);
            all[column * 384 + up] = kind == 0 ? com.exiledradio.backportcore.worldgen.pack.block.State.AIR : kinds[kind];
            b.set(column >> 4, up - 64, column & 15, all[column * 384 + up]);
        }
        com.exiledradio.backportcore.worldgen.pack.gen.Blocks copy = b.copy();
        b.set(3, 10, 4, kinds[1]);
        b.set(3, -60, 4, kinds[1]);
        int wrong = 0;
        for (int i = 0; i < all.length; i++) {
            wrong += copy.at(i / 384, i % 384) == all[i] ? 0 : 1;
        }
        check("pack chunks: packed sections keep every state", wrong == 0 && copy.empty(260) && copy.empty(400) && !copy.empty(0)
                && copy.bytes() < 384L * 256L * 4L / 2L, wrong + " " + copy.bytes());
    }

    public static int run(String line) {
        Engine e = Engine.get();
        return e == null ? Integer.MIN_VALUE : e.run(Source.server(server()), line);
    }

    static int score(World w, String holder) {
        Scoreboard sb = w.getScoreboard();
        ScoreObjective o = sb.getObjective(OBJ);
        if (o == null || !sb.entityHasObjective(holder, o)) {
            return Integer.MIN_VALUE;
        }
        return sb.getOrCreateScore(holder, o).getScorePoints();
    }

    static String name(String criterion) {
        net.minecraft.scoreboard.IScoreCriteria c = com.exiledradio.backportcore.mcfunction.cmd.ScoreCommands.criterion(criterion);
        return c == null ? null : c.getName();
    }

    static int points(World w, net.minecraft.entity.player.EntityPlayer p, String objective) {
        ScoreObjective o = w.getScoreboard().getObjective(objective);
        return o == null || !w.getScoreboard().entityHasObjective(p.getName(), o) ? 0 : w.getScoreboard().getOrCreateScore(p.getName(), o).getScorePoints();
    }

    static String xyz(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    static List<Entity> tagged(WorldServer w, String tag) {
        List<Entity> out = new ArrayList<Entity>();
        for (Entity e : w.loadedEntityList) {
            if (!e.isDead && e.getTags().contains(tag)) {
                out.add(e);
            }
        }
        return out;
    }

    public static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                deleteTree(c);
            }
        }
        if (f.exists() && !f.delete()) {
            f.deleteOnExit();
        }
    }

    /** Phase 7b: {@code /data}, command storage, NBT paths and selector options. */
    static void data() {
        then(1, "functions: data", world -> {
            String st = "storage " + NS + ":s";
            run("data modify " + st + " a set value 5");
            check("data: storage set and get", run("data get " + st + " a") == 5, "");
            run("data modify " + st + " list set value [{k:1,v:10},{k:2,v:20}]");
            run("data modify " + st + " list append value {k:3,v:30}");
            run("data modify " + st + " list prepend value {k:0,v:0}");
            run("data modify " + st + " list insert 1 value {k:9,v:90}");
            check("data: append, prepend, insert", run("data get " + st + " list") == 5 && run("data get " + st + " list[1].v") == 90
                    && run("data get " + st + " list[-1].v") == 30, run("data get " + st + " list"));
            check("data: path with a compound filter", run("data get " + st + " list[{k:2}].v") == 20, "");
            check("data: scaled get", run("data get " + st + " list[{k:2}].v 0.5") == 10, "");
            run("data modify " + st + " b merge value {x:1,y:{z:2}}");
            check("data: merge creates the path", run("data get " + st + " b.y.z") == 2, "");
            run("data modify " + st + " name set value \"hello world\"");
            run("data modify " + st + " cut set string " + st + " name 6");
            run("data modify " + st + " cut2 set string " + st + " name 0 -6");
            check("data: string with start and end", run("data get " + st + " cut") == 5 && run("data get " + st + " cut2") == 5, "");
            run("data modify " + st + " copy set from " + st + " list[{k:3}]");
            check("data: set from", run("data get " + st + " copy.v") == 30, "");
            check("data: remove", run("data remove " + st + " list[0]") == 1 && run("data get " + st + " list") == 4, "");
            check("data: a change that changes nothing fails", run("data modify " + st + " a set value 5") == 0, "");
            check("data: storage saves in today's file", com.exiledradio.backportcore.mcfunction.Storage.ids(server(), NS).contains(new net.minecraft.util.ResourceLocation(NS, "s")), "");
            // an entity
            run("summon minecraft:armor_stand " + xyz(at.up(4)) + " {Tags:[\"bcst_fn_d\"],NoGravity:1b,CustomName:'\"Dee\"'}");
            String me = "@e[type=minecraft:armor_stand,tag=bcst_fn_d,limit=1,sort=nearest,x=" + at.getX() + ",y=" + at.getY() + ",z=" + at.getZ() + ",distance=..10]";
            run("data merge entity " + me + " {Invisible:1b}");
            List<Entity> d = tagged((WorldServer) world, "bcst_fn_d");
            check("data: merge entity", d.size() == 1 && d.get(0).isInvisible(), d);
            check("data: get entity Pos scaled", run("data get entity " + me + " Pos[1] 10") == (at.getY() + 4) * 10, run("data get entity " + me + " Pos[1] 10"));
            check("data: selector name= and nbt=", run("kill @e[name=Nobody,tag=bcst_fn_d]") == 0
                    && run("data get entity @e[name=Dee,nbt={Invisible:1b},limit=1] Invisible") == 1, "");
            run("data modify entity " + me + " CustomName set value '\"Renamed\"'");
            check("data: CustomName as today's text", d.size() == 1 && "Renamed".equals(d.get(0).getCustomNameTag()), d.isEmpty() ? "" : d.get(0).getCustomNameTag());
            run("data modify " + st + " pos set from entity " + me + " Pos");
            check("data: copy from an entity", run("data get " + st + " pos") == 3, "");
            // a block entity, with today's item shape
            run("setblock " + xyz(at.up(2)) + " minecraft:chest");
            run("data modify block " + xyz(at.up(2)) + " Items append value {Slot:0b,id:\"minecraft:diamond\",count:3}");
            net.minecraft.tileentity.TileEntity te = world.getTileEntity(at.up(2));
            net.minecraft.item.ItemStack slot = te instanceof net.minecraft.tileentity.TileEntityChest ? ((net.minecraft.tileentity.TileEntityChest) te).getStackInSlot(0) : net.minecraft.item.ItemStack.EMPTY;
            check("data: block items in today's shape", slot.getItem() == net.minecraft.init.Items.DIAMOND && slot.getCount() == 3, slot);
            check("data: block items read back as today's", run("data get block " + xyz(at.up(2)) + " Items[0].count") == 3, "");
        });
    }

    /** Phase 7c: {@code /execute}. */
    static void execute() {
        then(1, "functions: execute", world -> {
            WorldServer w = (WorldServer) world;
            String st = "storage " + NS + ":s";
            run("summon minecraft:armor_stand " + xyz(at.up(8)) + " {Tags:[\"bcst_fn_x\"],NoGravity:1b}");
            run("summon minecraft:armor_stand " + xyz(at.up(8).east()) + " {Tags:[\"bcst_fn_x\"],NoGravity:1b}");
            check("execute: as", run("execute as @e[tag=bcst_fn_x] run tag @s add bcst_fn_y") == 2 && tagged(w, "bcst_fn_y").size() == 2, tagged(w, "bcst_fn_y"));
            run("execute positioned " + xyz(at.up(6)) + " run setblock ~ ~ ~ minecraft:stone");
            check("execute: positioned", world.getBlockState(at.up(6)).getBlock() == Blocks.STONE, world.getBlockState(at.up(6)));
            run("execute at @e[tag=bcst_fn_x,limit=1,sort=nearest,x=" + (at.getX() + 1.5) + ",y=" + (at.getY() + 8) + ",z=" + (at.getZ() + 0.5) + "] run setblock ~ ~-1 ~ minecraft:glass");
            check("execute: at", world.getBlockState(at.up(7).east()).getBlock() == Blocks.GLASS, world.getBlockState(at.up(7).east()));
            check("execute: if block", run("execute if block " + xyz(at.up(6)) + " minecraft:stone") == 1
                    && run("execute unless block " + xyz(at.up(6)) + " minecraft:stone") == 0
                    && run("execute if block " + xyz(at.up(6)) + " #minecraft:base_stone_overworld") == 1, "");
            run("execute if block " + xyz(at.up(6)) + " minecraft:stone run scoreboard players set #ifb " + OBJ + " 1");
            run("execute unless block " + xyz(at.up(6)) + " minecraft:stone run scoreboard players set #unb " + OBJ + " 1");
            check("execute: if/unless then run", score(world, "#ifb") == 1 && score(world, "#unb") == Integer.MIN_VALUE, "");
            run("execute store result score #st " + OBJ + " run data get " + st + " a");
            check("execute: store result score", score(world, "#st") == 5, score(world, "#st"));
            run("execute store success score #ss " + OBJ + " if entity @e[tag=bcst_fn_nobody]");
            check("execute: store success of a failed test", score(world, "#ss") == 0, score(world, "#ss"));
            run("execute store result " + st + " r int 2 run data get " + st + " a");
            check("execute: store result storage, scaled", run("data get " + st + " r") == 10, run("data get " + st + " r"));
            run("execute store result entity @e[tag=bcst_fn_x,limit=1] Invisible byte 1 if entity @e[tag=bcst_fn_x]");
            check("execute: store into an entity", tagged(w, "bcst_fn_x").stream().anyMatch(Entity::isInvisible), "");
            check("execute: if score matches and compare", run("execute if score #st " + OBJ + " matches 5") == 1
                    && run("execute if score #st " + OBJ + " matches 6..") == 0
                    && run("execute if score #st " + OBJ + " >= #ifb " + OBJ) == 1, "");
            check("execute: if data counts", run("execute if data " + st + " list[]") == 4, run("execute if data " + st + " list[]"));
            check("execute: if entity counts", run("execute if entity @e[tag=bcst_fn_x]") == 2, "");
            check("execute: if function", run("execute if function " + NS + ":ret") == 1 && run("execute if function " + NS + ":cont") == 0, "");
            check("execute: if items", run("execute if items block " + xyz(at.up(2)) + " container.* minecraft:diamond") == 3, run("execute if items block " + xyz(at.up(2)) + " container.* minecraft:diamond"));
            check("execute: if dimension and loaded", run("execute if dimension minecraft:overworld") == 1 && run("execute if loaded " + xyz(at)) == 1, "");
            check("execute: if blocks", run("execute if blocks " + xyz(at.up(6)) + " " + xyz(at.up(6)) + " " + xyz(at.up(6)) + " all") == 1
                    && run("execute if blocks " + xyz(at.up(6)) + " " + xyz(at.up(6)) + " " + xyz(at.up(7)) + " all") == 0, "");
            run("execute positioned " + xyz(at.up(8)) + " summon minecraft:armor_stand run tag @s add bcst_fn_sum");
            check("execute: summon", tagged(w, "bcst_fn_sum").size() == 1, "");
            if (com.exiledradio.backportcore.emulated.EmulatedContent.entities()) {
                // Today's ids of Core's emulated entities (Phase 8/9) through summon.
                run("summon minecraft:marker " + xyz(at.up(8)) + " {Tags:[\"bcst_fn_mark\"]}");
                List<Entity> mark = tagged(w, "bcst_fn_mark");
                check("summon: minecraft:marker is Core's marker", mark.size() == 1 && mark.get(0) instanceof com.exiledradio.backportcore.emulated.EntityMarker, mark);
                run("summon minecraft:text_display " + xyz(at.up(8)) + " {Tags:[\"bcst_fn_txt\"],text:'\"Hi\"'}");
                List<Entity> txt = tagged(w, "bcst_fn_txt");
                String saved = txt.size() == 1 ? txt.get(0).writeToNBT(new net.minecraft.nbt.NBTTagCompound()).toString() : "";
                check("summon: minecraft:text_display is Core's, with its text", txt.size() == 1
                        && txt.get(0) instanceof com.exiledradio.backportcore.emulated.EntityDisplay.TextDisplay && saved.contains("Hi"), saved);
                for (Entity e : mark) {
                    e.setDead();
                }
                for (Entity e : txt) {
                    e.setDead();
                }
            }
            run("execute positioned " + (at.getX() + 0.5) + " " + (at.getY() + 9) + " " + (at.getZ() + 0.5) + " rotated 90 0 run summon minecraft:armor_stand ^ ^ ^2 {Tags:[\"bcst_fn_loc\"],NoGravity:1b}");
            List<Entity> loc = tagged(w, "bcst_fn_loc");
            check("execute: rotated and local coordinates", loc.size() == 1 && Math.abs(loc.get(0).posX - (at.getX() + 0.5 - 2)) < 0.01, loc.isEmpty() ? "" : loc.get(0).posX + "," + loc.get(0).posZ);
            check("execute: as with a failing condition runs nothing", run("execute as @e[tag=bcst_fn_x] if entity @s[tag=bcst_fn_nobody] run kill @s") == 0
                    && tagged(w, "bcst_fn_x").size() == 2, "");
        });
    }

    /** Phase 7d: {@code /scoreboard}, {@code /trigger}, {@code /bossbar}, {@code /team}. */
    static void scores() {
        then(1, "functions: scoreboard", world -> {
            MinecraftServer server = server();
            net.minecraft.entity.player.EntityPlayerMP p = PoseTests.player((WorldServer) world, "Fn");
            p.setPosition(at.getX() + 0.5, at.getY() + 10, at.getZ() + 0.5);
            server.getPlayerList().getPlayers().add(p);
            world.playerEntities.add(p);
            try {
                check("score: objectives add with today's criterion", run("scoreboard objectives add bcst_fn_j minecraft.custom:minecraft.jump {\"text\":\"Jumps\"}") > 0
                        && world.getScoreboard().getObjective("bcst_fn_j") != null
                        && "stat.jump".equals(world.getScoreboard().getObjective("bcst_fn_j").getCriteria().getName()), "");
                check("score: mined criterion", run("scoreboard objectives add bcst_fn_m minecraft.mined:minecraft.stone") > 0, "");
                String longName = "bcst_fn.a_name_longer_than_sixteen";
                check("score: names over 16 characters", run("scoreboard objectives add " + longName + " dummy") > 0
                        && run("scoreboard players set #l " + longName + " 6") == 6 && run("execute if score #l " + longName + " matches 6") == 1
                        && com.exiledradio.backportcore.mcfunction.arg.Objectives.find(world.getScoreboard(), null, longName).getName().length() <= 16
                        && run("scoreboard objectives add " + longName + " dummy") == 0 && run("scoreboard objectives remove " + longName) >= 0
                        && com.exiledradio.backportcore.mcfunction.arg.Objectives.find(world.getScoreboard(), null, longName) == null, "");
                check("score: unknown criterion fails", run("scoreboard objectives add bcst_fn_x minecraft.custom:minecraft.no_such_stat") == 0, "");
                run("scoreboard players set #a " + OBJ + " 7");
                run("scoreboard players set #b " + OBJ + " 3");
                run("scoreboard players operation #a " + OBJ + " %= #b " + OBJ);
                check("score: operation %=", score(world, "#a") == 1, score(world, "#a"));
                run("scoreboard players operation #a " + OBJ + " >< #b " + OBJ);
                check("score: operation swap", score(world, "#a") == 3 && score(world, "#b") == 1, "");
                check("score: add returns the new value", run("scoreboard players add #a " + OBJ + " 4") == 7, "");
                check("score: get", run("scoreboard players get #a " + OBJ) == 7, "");
                run("scoreboard players reset #b " + OBJ);
                check("score: reset", score(world, "#b") == Integer.MIN_VALUE, "");
                check("score: numberformat and display name accepted", run("scoreboard objectives modify " + OBJ + " numberformat styled {\"color\":\"red\"}") >= 0
                        && run("scoreboard players display name #a " + OBJ + " {\"text\":\"A\"}") == 1
                        && run("scoreboard objectives modify " + OBJ + " displayautoupdate true") >= 0, "");
                check("score: setdisplay below_name", run("scoreboard objectives setdisplay below_name " + OBJ) >= 0
                        && world.getScoreboard().getObjectiveInDisplaySlot(2) == world.getScoreboard().getObjective(OBJ), "");
                run("scoreboard objectives setdisplay below_name");
                // trigger
                run("scoreboard objectives add bcst_fn_t trigger");
                Source ps = Source.entity(p, 0);
                check("trigger: locked until enabled", Engine.get().run(ps, "trigger bcst_fn_t") == 0, "");
                run("scoreboard players enable " + p.getName() + " bcst_fn_t");
                check("trigger: add after enable", Engine.get().run(ps, "trigger bcst_fn_t add 5") == 5, "");
                check("trigger: locked again", Engine.get().run(ps, "trigger bcst_fn_t") == 0, "");
                server.getCommandManager().executeCommand(server, "scoreboard players enable " + p.getName() + " bcst_fn_t");
                server.getCommandManager().executeCommand(p, "trigger bcst_fn_t set 9");
                check("trigger: from chat in today's syntax", world.getScoreboard().getOrCreateScore(p.getName(), world.getScoreboard().getObjective("bcst_fn_t")).getScorePoints() == 9, "");
                // team
                run("team add bcst_fn_team");
                check("team: join with today's selector", run("team join bcst_fn_team @a[name=" + p.getName() + ",distance=..50,x=" + at.getX() + ",y=" + at.getY() + ",z=" + at.getZ() + "]") == 1
                        && world.getScoreboard().getPlayersTeam(p.getName()) != null, "");
                run("team modify bcst_fn_team color red");
                check("team: Core's /team for the rest", world.getScoreboard().getTeam("bcst_fn_team").getColor() == net.minecraft.util.text.TextFormatting.RED, "");
                check("team: leave", run("team leave " + p.getName()) == 1 && world.getScoreboard().getPlayersTeam(p.getName()) == null, "");
                run("team remove bcst_fn_team");
                // bossbar
                check("bossbar: add", run("bossbar add " + NS + ":bar {\"text\":\"Bar\"}") == 1, "");
                run("bossbar set " + NS + ":bar max 20");
                run("bossbar set " + NS + ":bar players " + p.getName());
                run("execute store result bossbar " + NS + ":bar value run scoreboard players get #a " + OBJ);
                check("bossbar: store result into value", run("bossbar get " + NS + ":bar value") == 7, run("bossbar get " + NS + ":bar value"));
                check("bossbar: players", run("bossbar get " + NS + ":bar players") == 1, "");
                check("bossbar: remove", run("bossbar remove " + NS + ":bar") == 0 && run("bossbar get " + NS + ":bar max") == 0, "");
            } finally {
                for (String o : new String[] {"bcst_fn_j", "bcst_fn_m", "bcst_fn_t"}) {
                    if (world.getScoreboard().getObjective(o) != null) {
                        world.getScoreboard().removeObjective(world.getScoreboard().getObjective(o));
                    }
                }
                server.getPlayerList().getPlayers().remove(p);
                world.playerEntities.remove(p);
            }
        });
    }

    static ItemStack chestStack(World w, BlockPos p, int slot) {
        net.minecraft.tileentity.TileEntity te = w.getTileEntity(p);
        return te instanceof net.minecraft.inventory.IInventory ? ((net.minecraft.inventory.IInventory) te).getStackInSlot(slot) : ItemStack.EMPTY;
    }

    static int items(WorldServer w, BlockPos p) {
        int n = 0;
        for (Entity e : w.loadedEntityList) {
            if (e instanceof net.minecraft.entity.item.EntityItem && !e.isDead && e.getDistanceSq(p) < 4) {
                n++;
            }
        }
        return n;
    }

    /** A 1x1x1 template of today's shape: one jigsaw named bcst:t that becomes a gold block. */
    static void jigsawTemplate(File f) throws IOException {
        net.minecraft.nbt.NBTTagCompound t = new net.minecraft.nbt.NBTTagCompound();
        net.minecraft.nbt.NBTTagList size = new net.minecraft.nbt.NBTTagList();
        for (int i = 0; i < 3; i++) {
            size.appendTag(new net.minecraft.nbt.NBTTagInt(1));
        }
        t.setTag("size", size);
        net.minecraft.nbt.NBTTagCompound state = new net.minecraft.nbt.NBTTagCompound();
        state.setString("Name", "minecraft:jigsaw");
        net.minecraft.nbt.NBTTagCompound props = new net.minecraft.nbt.NBTTagCompound();
        props.setString("orientation", "up_north");
        state.setTag("Properties", props);
        net.minecraft.nbt.NBTTagList palette = new net.minecraft.nbt.NBTTagList();
        palette.appendTag(state);
        t.setTag("palette", palette);
        net.minecraft.nbt.NBTTagCompound block = new net.minecraft.nbt.NBTTagCompound();
        net.minecraft.nbt.NBTTagList pos = new net.minecraft.nbt.NBTTagList();
        for (int i = 0; i < 3; i++) {
            pos.appendTag(new net.minecraft.nbt.NBTTagInt(0));
        }
        block.setTag("pos", pos);
        block.setInteger("state", 0);
        net.minecraft.nbt.NBTTagCompound be = new net.minecraft.nbt.NBTTagCompound();
        be.setString("id", "minecraft:jigsaw");
        be.setString("name", "bcst:t");
        be.setString("target", "minecraft:empty");
        be.setString("pool", "minecraft:empty");
        be.setString("final_state", "minecraft:gold_block");
        be.setString("joint", "rollable");
        block.setTag("nbt", be);
        net.minecraft.nbt.NBTTagList blocks = new net.minecraft.nbt.NBTTagList();
        blocks.appendTag(block);
        t.setTag("blocks", blocks);
        t.setTag("entities", new net.minecraft.nbt.NBTTagList());
        t.setInteger("DataVersion", 3953);
        File dir = f.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("could not make " + dir);
        }
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
            net.minecraft.nbt.CompressedStreamTools.writeCompressed(t, out);
        }
    }

    public static void schedule() {
        then(1, "functions: today's sound names", world -> {
            java.util.function.Predicate<net.minecraft.util.ResourceLocation> known =
                    net.minecraftforge.fml.common.registry.ForgeRegistries.SOUND_EVENTS::containsKey;
            String wrong = "";
            for (String tone : new String[] {"basedrum", "bass", "bell", "chime", "flute", "guitar", "harp", "hat", "pling", "snare", "xylophone"}) {
                String old = String.valueOf(com.exiledradio.backportcore.client.modernpacks.PackNames.oldSound(
                        new net.minecraft.util.ResourceLocation("block.note_block." + tone), known));
                if (!old.equals("minecraft:block.note." + tone)) {
                    wrong += " " + tone + "=" + old;
                }
            }
            check("functions: note_block sounds are 1.12.2's note sounds", wrong.isEmpty(), wrong);
            net.minecraft.util.ResourceLocation here = new net.minecraft.util.ResourceLocation("entity.pig.ambient");
            net.minecraft.util.ResourceLocation packs = new net.minecraft.util.ResourceLocation("mypack:block.note_block.bell");
            check("functions: a sound this game has, or a pack's own, keeps its name",
                    com.exiledradio.backportcore.client.modernpacks.PackNames.oldSound(here, known).equals(here)
                            && com.exiledradio.backportcore.client.modernpacks.PackNames.oldSound(packs, known).equals(packs), null);
        });
        then(1, "functions: setup", world -> {
            at = new BlockPos(world.getSpawnPoint().getX(), 200, world.getSpawnPoint().getZ());
            write("pack.mcmeta", "{\"pack\":{\"pack_format\":48,\"description\":\"functions self-test\"}}");
            write("data/minecraft/tags/function/load.json", "{\"values\":[\"" + NS + ":load\"]}");
            // 1.20's folder names, in the same pack
            write("data/minecraft/tags/functions/tick.json", "{\"values\":[\"" + NS + ":tick\",{\"id\":\"" + NS + ":missing\",\"required\":false}]}");
            fn("load", "scoreboard objectives add " + OBJ + " dummy", "scoreboard players add #load " + OBJ + " 1");
            write("data/" + NS + "/item_modifier/ten.json", "{\"function\":\"minecraft:set_count\",\"count\":10}");
            write("data/" + NS + "/worldgen/template_pool/j.json", "{\"fallback\":\"minecraft:empty\",\"elements\":[{\"weight\":1,\"element\":"
                    + "{\"element_type\":\"minecraft:single_pool_element\",\"location\":\"" + NS + ":j\",\"projection\":\"rigid\",\"processors\":\"minecraft:empty\"}}]}");
            jigsawTemplate(new File(pack(), "data/" + NS + "/structure/j.nbt"));
            write("data/" + NS + "/timeline/week.json", "{\"clock\":\"minecraft:overworld\",\"period_ticks\":168000,"
                    + "\"time_markers\":{\"" + NS + ":monday\":{\"ticks\":0,\"show_in_commands\":true}}}");
            fn("tick", "# counts ticks", "", "scoreboard players add #tick " + OBJ + " 1");
            fn("ret", "return 7", "scoreboard players set #after " + OBJ + " 1");
            fn("retrun", "return run function " + NS + ":ret");
            fn("mac", "$scoreboard players set #mac " + OBJ + " $(v)");
            fn("cont", "scoreboard players \\", "    set #cont " + OBJ + " 5");
            fn("sched", "scoreboard players add #sched " + OBJ + " 1");
            fn("broken", "say fine", "notacommand foo");
            fn("rec", "scoreboard players add #rec " + OBJ + " 1", "execute if score #rec " + OBJ + " matches ..1999 run function " + NS + ":rec");
            String[] many = new String[30];
            for (int i = 0; i < many.length; i++) {
                many[i] = "scoreboard players add #many " + OBJ + " 1";
            }
            fn("many", many);
            fn("fail", "return fail");
            fn("early", "execute if score #early " + OBJ + " matches 1.. run return 3", "return 4");
            write("data/" + NS + "/functions/old.mcfunction", "scoreboard players set #old " + OBJ + " 3\n");
            reload();
        });
        then(3, "functions: load, tick and parse", world -> {
            Functions f = Functions.get();
            check("functions: engine and functions up", Engine.get() != null && f != null, "");
            if (f == null) {
                return;
            }
            check("functions: read from function/ and functions/", f.function(Functions.id(NS + ":ret")) != null && f.function(Functions.id(NS + ":old")) != null, f.failed);
            check("functions: a line that does not parse fails its function", f.function(Functions.id(NS + ":broken")) == null
                    && f.failed.containsKey(Functions.id(NS + ":broken")), f.failed);
            check("functions: #minecraft:load ran once", score(world, "#load") == 1, score(world, "#load"));
            check("functions: #minecraft:tick runs each tick", score(world, "#tick") >= 2, score(world, "#tick"));
        });
        then(1, "functions: running", world -> {
            check("functions: /function gives the return value", run("function " + NS + ":ret") == 7 && score(world, "#after") == Integer.MIN_VALUE, score(world, "#after"));
            check("functions: return run", run("function " + NS + ":retrun") == 7, "");
            run("function " + NS + ":mac {v:42}");
            check("functions: macro arguments", score(world, "#mac") == 42, score(world, "#mac"));
            run("function " + NS + ":cont");
            check("functions: line continuation", score(world, "#cont") == 5, score(world, "#cont"));
            run("function " + NS + ":old");
            check("functions: 1.20's functions/ folder", score(world, "#old") == 3, score(world, "#old"));
            check("functions: /function of a missing function fails", run("function " + NS + ":nope") == 0, "");
            check("functions: schedule", run("schedule function " + NS + ":sched 2t") > 0, "");
        });
        then(4, "functions: schedule ran", world -> {
            check("functions: scheduled function ran once", score(world, "#sched") == 1, score(world, "#sched"));
            run("schedule function " + NS + ":sched 2t");
            run("schedule clear " + NS + ":sched");
        });
        then(4, "functions: commands", world -> {
            check("functions: schedule clear", score(world, "#sched") == 1, score(world, "#sched"));
            run("setblock " + xyz(at) + " minecraft:stone");
            check("functions: setblock", world.getBlockState(at).getBlock() == Blocks.STONE, world.getBlockState(at));
            run("setblock " + xyz(at.east()) + " minecraft:oak_stairs[facing=east,half=top]");
            IBlockState stairs = world.getBlockState(at.east());
            check("functions: setblock with today's properties", stairs.getBlock() == Blocks.OAK_STAIRS
                    && stairs.getValue(BlockStairs.FACING) == EnumFacing.EAST && stairs.getValue(BlockStairs.HALF) == BlockStairs.EnumHalf.TOP, stairs);
            int filled = run("fill " + xyz(at.up()) + " " + xyz(at.up().east(2)) + " minecraft:glass");
            check("functions: fill", filled == 3 && world.getBlockState(at.up().east(2)).getBlock() == Blocks.GLASS, filled);
            run("fill " + xyz(at.up()) + " " + xyz(at.up().east(2)) + " minecraft:white_wool");
            check("functions: fill with a flattened name", world.getBlockState(at.up().east()).getBlock() == Blocks.WOOL, world.getBlockState(at.up().east()));
            run("summon minecraft:armor_stand " + xyz(at.up(3)) + " {Tags:[\"bcst_fn_s\"],NoGravity:1b,CustomName:'\"Standy\"'}");
            List<Entity> s = tagged((WorldServer) world, "bcst_fn_s");
            check("functions: summon with data", s.size() == 1 && "Standy".equals(s.get(0).getCustomNameTag()), s);
            run("tag @e[tag=bcst_fn_s,limit=1] add bcst_fn_t");
            check("functions: tag", tagged((WorldServer) world, "bcst_fn_t").size() == 1, "");
            run("tp @e[tag=bcst_fn_s] " + xyz(at.up(5)));
            check("functions: tp", !s.isEmpty() && Math.abs(s.get(0).posY - (at.getY() + 5)) < 0.01, s.isEmpty() ? "" : s.get(0).posY);
            check("functions: kill", run("kill @e[tag=bcst_fn_s]") == 1, "");
            // 1.12.2's command, offered as it is
            check("functions: 1.12.2 commands pass through", run("scoreboard players set #pass " + OBJ + " 4") >= 0 && score(world, "#pass") == 4, score(world, "#pass"));
            // chat: /modern runs one line in today's syntax; /function in chat runs a pack function
            server().getCommandManager().executeCommand(server(), "modern setblock " + xyz(at) + " minecraft:oak_planks");
            check("functions: /modern from chat", world.getBlockState(at).getBlock() == Blocks.PLANKS, world.getBlockState(at));
            server().getCommandManager().executeCommand(server(), "scoreboard players set #cont " + OBJ + " 0");
            server().getCommandManager().executeCommand(server(), "function " + NS + ":cont");
            check("functions: /function in chat runs a pack function", score(world, "#cont") == 5, score(world, "#cont"));
            server().getCommandManager().executeCommand(server(), "reload");
        });
        then(3, "functions: /reload", world -> {
            check("functions: /reload runs #minecraft:load again", score(world, "#load") == 2, score(world, "#load"));
        });
        data();
        execute();
        scores();
        then(1, "functions: 7e", world -> {
            run("data modify storage " + NS + ":s m set value {v:11}");
            run("function " + NS + ":mac with storage " + NS + ":s m");
            check("macro: with storage", score(world, "#mac") == 11, score(world, "#mac"));
            check("macro: missing argument fails", run("function " + NS + ":mac {w:1}") == 0, "");
            run("execute store result score #rv " + OBJ + " run function " + NS + ":ret");
            check("return: value stored", score(world, "#rv") == 7, score(world, "#rv"));
            check("return: fail", run("function " + NS + ":fail") == 0, "");
            run("execute store success score #rf " + OBJ + " run function " + NS + ":fail");
            check("return: fail stores no success", score(world, "#rf") == 0, score(world, "#rf"));
            check("return run in a condition", run("function " + NS + ":early") == 4 && run("scoreboard players set #early " + OBJ + " 1") >= 0
                    && run("function " + NS + ":early") == 3, "");
            run("function " + NS + ":rec");
            check("functions: 2000 deep recursion", score(world, "#rec") == 2000, score(world, "#rec"));
            run("gamerule maxCommandChainLength 10");
            run("function " + NS + ":many");
            check("functions: maxCommandChainLength stops a function", score(world, "#many") == 10, score(world, "#many"));
            run("gamerule maxCommandChainLength 65536");
            run("execute store result score #rand " + OBJ + " run random value 4..5");
            check("random: value", score(world, "#rand") == 4 || score(world, "#rand") == 5, score(world, "#rand"));
        });
        then(1, "functions: block and entity data under today's and older names", world -> {
            BlockPos b = at.up(14);
            run("setblock " + xyz(b) + " minecraft:oak_slab[waterlogged=true]");
            check("functions: setblock waterlogged", com.exiledradio.backportcore.waterlog.Waterlogging.hasWaterSource(world, b)
                    && run("execute if block " + xyz(b) + " minecraft:oak_slab[waterlogged=true]") > 0
                    && run("execute if block " + xyz(b) + " minecraft:oak_slab[waterlogged=false]") == 0, world.getBlockState(b));
            check("functions: the same again changes nothing", run("setblock " + xyz(b) + " minecraft:oak_slab[waterlogged=true]") == 0, "");
            check("functions: setblock dries it", run("setblock " + xyz(b) + " minecraft:oak_slab[waterlogged=false]") == 1
                    && !com.exiledradio.backportcore.waterlog.Waterlogging.hasWaterSource(world, b), world.getBlockState(b));
            check("functions: fill waterlogged", run("fill " + xyz(b) + " " + xyz(b.east(2)) + " minecraft:oak_slab[waterlogged=true]") == 3
                    && com.exiledradio.backportcore.waterlog.Waterlogging.hasWaterSource(world, b.east(2)), "");
            run("fill " + xyz(b) + " " + xyz(b.east(2)) + " minecraft:air");
            check("functions: fill air takes the water", !com.exiledradio.backportcore.waterlog.Waterlogging.hasWaterSource(world, b), "");

            run("setblock " + xyz(b) + " minecraft:furnace{lit_time_remaining:100}");
            net.minecraft.tileentity.TileEntityFurnace f = (net.minecraft.tileentity.TileEntityFurnace) world.getTileEntity(b);
            check("data: a furnace's today's name", f.getField(0) == 100, f.getField(0));
            run("data merge block " + xyz(b) + " {lit_time_remaining:200}");
            check("data: merge today's name", f.getField(0) == 200, f.getField(0));
            run("data merge block " + xyz(b) + " {BurnTime:300s}");
            check("data: merge the older name", f.getField(0) == 300, f.getField(0));
            run("data merge block " + xyz(b) + " {Items:[{Slot:0b,id:\"minecraft:sand\",count:4}]}");
            run("data modify block " + xyz(b) + " Items[0].Count set value 9b");
            check("data: an item's older count", f.getStackInSlot(0).getCount() == 9, f.getStackInSlot(0));
            run("data modify block " + xyz(b) + " Items[0].count set value 12");
            check("data: an item's today's count", f.getStackInSlot(0).getCount() == 12, f.getStackInSlot(0));
            run("data modify block " + xyz(b) + " components set value {\"minecraft:custom_data\":{mine:1b}}");
            check("data: a block's own components are kept", run("execute if data block " + xyz(b) + " components.\"minecraft:custom_data\".mine") > 0
                    && f.getField(0) == 300, "");
            run("data remove block " + xyz(b) + " components");
            check("data: and go", run("execute if data block " + xyz(b) + " components") == 0, "");
            run("setblock " + xyz(b) + " minecraft:air");

            run("setblock " + xyz(b) + " minecraft:oak_sign{front_text:{messages:[\"one\",\"\",\"\",\"\"]}}");
            net.minecraft.tileentity.TileEntitySign sign = (net.minecraft.tileentity.TileEntitySign) world.getTileEntity(b);
            check("data: setblock a sign's text", "one".equals(sign.signText[0].getUnformattedText()), sign.signText[0]);
            run("data modify block " + xyz(b) + " front_text.messages[1] set value \"two\"");
            check("data: a sign's line", "one".equals(sign.signText[0].getUnformattedText()) && "two".equals(sign.signText[1].getUnformattedText()), sign.signText[1]);
            run("data merge block " + xyz(b) + " {Text1:'{\"text\":\"old\"}'}");
            check("data: a sign's line by the older name", "old".equals(sign.signText[0].getUnformattedText())
                    && "two".equals(sign.signText[1].getUnformattedText()), sign.signText[0]);
            run("setblock " + xyz(b) + " minecraft:air");

            run("summon minecraft:zombie " + xyz(b) + " {Tags:[bcst_fn_both],NoAI:1b,attributes:[{id:\"minecraft:max_health\",base:40.0d,"
                    + "modifiers:[{id:\"bcst:more\",amount:10.0d,operation:\"add_value\"}]}]}");
            List<Entity> zombies = tagged((WorldServer) world, "bcst_fn_both");
            net.minecraft.entity.EntityLivingBase z = zombies.isEmpty() ? null : (net.minecraft.entity.EntityLivingBase) zombies.get(0);
            check("data: a mob's attribute modifiers", z != null && z.getMaxHealth() == 50.0F, z == null ? "" : z.getMaxHealth());
            run("data merge entity @e[tag=bcst_fn_both,limit=1] {CustomName:{text:\"Zed\",color:\"red\"}}");
            check("data: merging something else adds no modifier twice", z != null && z.getMaxHealth() == 50.0F, z == null ? "" : z.getMaxHealth());
            run("data modify entity @e[tag=bcst_fn_both,limit=1] attributes[{id:\"minecraft:max_health\"}].base set value 30.0d");
            check("data: nor does changing the attribute", z != null && z.getMaxHealth() == 40.0F, z == null ? "" : z.getMaxHealth());
            check("data: a colored name is found by its text", run("execute if entity @e[name=Zed]") > 0, z == null ? "" : z.getCustomNameTag());
            run("data merge entity @e[tag=bcst_fn_both,limit=1] {HandItems:[{id:\"minecraft:stone_sword\",Count:1b},{}]}");
            check("data: gear by the older name", z != null && z.getHeldItemMainhand().getItem() == net.minecraft.init.Items.STONE_SWORD, z == null ? "" : z.getHeldItemMainhand());
            run("data merge entity @e[tag=bcst_fn_both,limit=1] {equipment:{mainhand:{id:\"minecraft:iron_sword\",count:1}}}");
            check("data: and by today's", z != null && z.getHeldItemMainhand().getItem() == net.minecraft.init.Items.IRON_SWORD, z == null ? "" : z.getHeldItemMainhand());
            run("kill @e[tag=bcst_fn_both]");
        });
        then(1, "functions: mobs' stats from packs of 1.16 to 26.4", world -> {
            BlockPos at = new BlockPos(world.getSpawnPoint().getX(), 230, world.getSpawnPoint().getZ());
            String more = ",Modifiers:[{UUID:[I;1,2,3,-4],Name:\"a\",Amount:5.0d,Operation:0},{UUID:[I;5,6,7,8],Name:\"b\",Amount:5.0d,Operation:0}]";
            String now = ",modifiers:[{id:\"bcst:a\",amount:5.0d,operation:\"add_value\"},{id:\"bcst:b\",amount:5.0d,operation:\"add_value\"}]";
            String[][] forms = {
                    {"1.16", "2586", "Attributes:[{Name:\"%sgeneric.max_health\",Base:60.0d" + more + "},{Name:\"%sgeneric.movement_speed\",Base:0.4d},{Name:\"%shorse.jump_strength\",Base:0.9d}]", "minecraft:"},
                    {"1.20.4, no namespace", "3700", "Attributes:[{Name:\"%sgeneric.max_health\",Base:60.0d" + more + "},{Name:\"%sgeneric.movement_speed\",Base:0.4d},{Name:\"%shorse.jump_strength\",Base:0.9d}]", ""},
                    {"1.20.6", "3839", "Attributes:[{Name:\"%sgeneric.max_health\",Base:60.0d" + more + "},{Name:\"%sgeneric.movement_speed\",Base:0.4d},{Name:\"%sgeneric.jump_strength\",Base:0.9d}]", "minecraft:"},
                    {"1.21", "3953", "attributes:[{id:\"%sgeneric.max_health\",base:60.0d" + now + "},{id:\"%sgeneric.movement_speed\",base:0.4d},{id:\"%sgeneric.jump_strength\",base:0.9d}]", "minecraft:"},
                    {"1.21.2 and later", "4080", "attributes:[{id:\"%smax_health\",base:60.0d" + now + "},{id:\"%smovement_speed\",base:0.4d},{id:\"%sjump_strength\",base:0.9d}]", "minecraft:"},
                    {"1.21.2 and later, no namespace", "4080", "attributes:[{id:\"%smax_health\",base:60.0d" + now + "},{id:\"%smovement_speed\",base:0.4d},{id:\"%sjump_strength\",base:0.9d}]", ""}};
            for (String[] form : forms) {
                String data = "Tags:[bcst_fn_s],NoAI:1b,Health:70.0f," + form[2].replace("%s", form[3]);
                for (String how : new String[] {"summon", "structure"}) {
                    if ("summon".equals(how)) {
                        run("summon minecraft:horse " + xyz(at) + " {" + data + "}");
                    } else {
                        net.minecraft.nbt.NBTTagCompound t = com.exiledradio.backportcore.mcfunction.nbt.Snbt.compound("{DataVersion:" + form[1]
                                + ",size:[1,1,1],palette:[],blocks:[],entities:[{pos:[0.5d,0.0d,0.5d],blockPos:[0,0,0],nbt:{id:\"minecraft:horse\"," + data + "}}]}");
                        com.exiledradio.backportcore.structure.ModernTemplate.read(new net.minecraft.util.ResourceLocation("bcst", "stats"), t).place(world, at,
                                com.exiledradio.backportcore.structure.TemplatePlacement.of(net.minecraft.util.Rotation.NONE, net.minecraft.util.Mirror.NONE).entities(true));
                    }
                    List<Entity> made = tagged((WorldServer) world, "bcst_fn_s");
                    net.minecraft.entity.EntityLivingBase horse = made.size() == 1 ? (net.minecraft.entity.EntityLivingBase) made.get(0) : null;
                    double health = horse == null ? -1 : horse.getMaxHealth();
                    double speed = horse == null ? -1 : horse.getEntityAttribute(net.minecraft.entity.SharedMonsterAttributes.MOVEMENT_SPEED).getBaseValue();
                    double jump = horse == null ? -1 : ((net.minecraft.entity.passive.AbstractHorse) horse).getHorseJumpStrength();
                    check("stats: " + form[0] + ", " + how, health == 70.0D && horse.getHealth() == 70.0F && speed == 0.4D && jump == 0.9D,
                            "health " + health + (horse == null ? "" : " (" + horse.getHealth() + ")") + ", speed " + speed + ", jump " + jump);
                    for (Entity e : made) {
                        world.removeEntityDangerously(e); // a killed one lies there for a second
                    }
                }
            }
        });
        then(1, "functions: today's details of blocks and mobs", world -> {
            String halves = "";
            for (String half : new String[] {"lower", "upper"}) {
                for (String facing : new String[] {"north", "south", "east", "west"}) {
                    for (String rest : new String[] {"open=true,hinge=left,powered=false", "open=false,hinge=right,powered=true", "open=true,hinge=right,powered=true"}) {
                        IBlockState s = com.exiledradio.backportcore.structure.ModernPalette.resolve("minecraft:iron_door[half=" + half + ",facing=" + facing + "," + rest + "]").state;
                        if (!half.equals(String.valueOf(s.getValue(net.minecraft.block.BlockDoor.HALF)))) {
                            halves += " " + half + "/" + facing + "/" + rest;
                        }
                    }
                }
            }
            check("details: both halves of every door", halves.isEmpty(), halves);
            for (String[] boat : new String[][] {{"spruce_boat", "spruce"}, {"dark_oak_boat", "dark_oak"}}) {
                run("summon minecraft:" + boat[0] + " " + xyz(at.up(20)) + " {Tags:[bcst_fn_b]}");
                List<Entity> boats = tagged((WorldServer) world, "bcst_fn_b");
                check("details: a " + boat[0], boats.size() == 1 && boats.get(0) instanceof net.minecraft.entity.item.EntityBoat
                        && boat[1].equals(((net.minecraft.entity.item.EntityBoat) boats.get(0)).getBoatType().getName()), boats);
                check("details: @e[type=" + boat[0] + "]", run("execute if entity @e[tag=bcst_fn_b,type=" + boat[0] + "]") > 0
                        && run("execute if entity @e[tag=bcst_fn_b,type=jungle_boat]") == 0, boats);
                run("kill @e[tag=bcst_fn_b]");
            }
            run("summon minecraft:item " + xyz(at.up(40)) + " {Tags:[bcst_fn_b],Item:{id:\"minecraft:bread\",count:2},PickupDelay:40}");
            List<Entity> items = tagged((WorldServer) world, "bcst_fn_b");
            check("details: an item lies there", items.size() == 1 && ((net.minecraft.entity.item.EntityItem) items.get(0)).getItem().getCount() == 2,
                    items);
            run("kill @e[tag=bcst_fn_b]");
            java.util.UUID known = new java.util.UUID(1234L, 5678L);
            world.getMinecraftServer().getPlayerProfileCache().addEntry(new com.mojang.authlib.GameProfile(known, "bcst_owner"));
            run("summon minecraft:item " + xyz(at.up(40)) + " {Tags:[bcst_fn_b],Item:{id:\"minecraft:bread\",count:2},Owner:[I;0,1234,0,5678]}");
            items = tagged((WorldServer) world, "bcst_fn_b");
            check("details: an item's owner", items.size() == 1 && "bcst_owner".equals(((net.minecraft.entity.item.EntityItem) items.get(0)).getOwner()), items);
            run("kill @e[tag=bcst_fn_b]");
            run("summon minecraft:wither_skull " + xyz(at.up(40)) + " {Tags:[bcst_fn_b],dangerous:1b}");
            List<Entity> skulls = tagged((WorldServer) world, "bcst_fn_b");
            check("details: a blue wither skull", skulls.size() == 1 && ((net.minecraft.entity.projectile.EntityWitherSkull) skulls.get(0)).isInvulnerable(), skulls);
            run("kill @e[tag=bcst_fn_b]");
            run("summon minecraft:fireball " + xyz(at.up(40)) + " {Tags:[bcst_fn_b],Motion:[0.0d,0.2d,0.0d],ExplosionPower:0}");
            List<Entity> balls = tagged((WorldServer) world, "bcst_fn_b");
            check("details: a fireball flies", balls.size() == 1 && Math.abs(((net.minecraft.entity.projectile.EntityFireball) balls.get(0)).accelerationY - 0.1D) < 1.0E-6D
                    && balls.get(0).motionY > 0.0D, balls);
            run("kill @e[tag=bcst_fn_b]");

            BlockPos b = at.up(14);
            run("setblock " + xyz(b) + " minecraft:chest[facing=north,type=left]");
            run("setblock " + xyz(b.west()) + " minecraft:chest");
            check("details: a chest half by command", world.getTileEntity(b).getTileData().getByte("UpdateAquaticChestPair")
                    == net.minecraft.util.EnumFacing.EAST.getIndex(), world.getTileEntity(b).getTileData());
            check("details: a single chest by command", world.getTileEntity(b.west()).getTileData().getByte("UpdateAquaticChestPair") == -1,
                    world.getTileEntity(b.west()).getTileData());
            run("setblock " + xyz(b) + " minecraft:air");
            run("setblock " + xyz(b.west()) + " minecraft:air");

            run("summon minecraft:tnt " + xyz(b.up(40)) + " {Tags:[bcst_fn_t],explosion_power:9.0f,fuse:500}");
            List<Entity> tnt = tagged((WorldServer) world, "bcst_fn_t");
            Entity lit = tnt.isEmpty() ? null : tnt.get(0);
            float size = 0.0F;
            if (lit != null) {
                net.minecraft.world.Explosion boom = new net.minecraft.world.Explosion(world, lit, lit.posX, lit.posY, lit.posZ, 4.0F, false, false);
                net.minecraftforge.event.ForgeEventFactory.onExplosionStart(world, boom);
                size = net.minecraftforge.fml.relauncher.ReflectionHelper.<Float, net.minecraft.world.Explosion>getPrivateValue(
                        net.minecraft.world.Explosion.class, boom, "size", "field_77280_f");
            }
            check("details: TNT's explosion power", size == 9.0F, size);
            run("kill @e[tag=bcst_fn_t]");

            run("setblock " + xyz(b) + " minecraft:spawner{SpawnData:{entity:{id:\"minecraft:zombie\"},"
                    + "custom_spawn_rules:{block_light_limit:[I;0,15],sky_light_limit:[I;0,15]}}}");
            check("details: a spawner's rules are shown", run("execute if data block " + xyz(b)
                    + " SpawnData.custom_spawn_rules.sky_light_limit") > 0, "");
            for (int[] limit : new int[][] {{0, 15}, {16, 16}}) {
                net.minecraft.nbt.NBTTagCompound mob = new net.minecraft.nbt.NBTTagCompound();
                mob.setString("id", "minecraft:zombie");
                net.minecraft.nbt.NBTTagCompound rules = new net.minecraft.nbt.NBTTagCompound();
                rules.setIntArray("sky_light_limit", limit);
                net.minecraft.nbt.NBTTagCompound spawn = new net.minecraft.nbt.NBTTagCompound();
                spawn.setTag("custom_spawn_rules", rules);
                com.exiledradio.backportcore.structure.SpawnRules.toLegacy(spawn, mob);
                Entity e = net.minecraft.entity.EntityList.createEntityFromNBT(mob, world);
                e.setPosition(b.getX() + 0.5D, b.getY() + 40, b.getZ() + 0.5D);
                boolean may = net.minecraftforge.event.ForgeEventFactory.canEntitySpawnSpawner((net.minecraft.entity.EntityLiving) e, world,
                        (float) e.posX, (float) e.posY, (float) e.posZ, null);
                check("details: a spawner's light " + limit[0] + " to " + limit[1], may == (limit[0] == 0), may);
            }
            run("setblock " + xyz(b) + " minecraft:air");

            run("summon minecraft:cow " + xyz(b.up(2)) + " {Tags:[bcst_fn_h],NoAI:1b,home_pos:[I;5,6,7],home_radius:8}");
            List<Entity> cows = tagged((WorldServer) world, "bcst_fn_h");
            net.minecraft.entity.EntityCreature cow = cows.isEmpty() ? null : (net.minecraft.entity.EntityCreature) cows.get(0);
            check("details: a mob's home", cow != null && new BlockPos(5, 6, 7).equals(cow.getHomePosition()) && cow.getMaximumHomeDistance() == 8.0F,
                    cow == null ? "" : cow.getHomePosition());
            run("kill @e[tag=bcst_fn_h]");
        });
        then(1, "functions: 7f item, loot, place, fillbiome", world -> {
            BlockPos box = at.up(9);
            run("setblock " + xyz(box) + " minecraft:chest");
            check("item: replace with", run("item replace block " + xyz(box) + " container.0 with minecraft:diamond 3") == 1
                    && chestStack(world, box, 0).getItem() == net.minecraft.init.Items.DIAMOND && chestStack(world, box, 0).getCount() == 3, chestStack(world, box, 0));
            run("item modify block " + xyz(box) + " container.0 {function:\"minecraft:set_count\",count:5}");
            check("item: modify inline", chestStack(world, box, 0).getCount() == 5, chestStack(world, box, 0));
            run("item modify block " + xyz(box) + " container.0 " + NS + ":ten");
            check("item: modify by id", chestStack(world, box, 0).getCount() == 10, chestStack(world, box, 0));
            run("summon armor_stand " + xyz(box.east(3)) + " {Tags:[bcst_fn_item],NoGravity:1b}");
            run("item replace entity @e[tag=bcst_fn_item] weapon.mainhand from block " + xyz(box) + " container.0");
            List<Entity> holders = tagged((WorldServer) world, "bcst_fn_item");
            check("item: replace from a block into an entity", holders.size() == 1
                    && ((net.minecraft.entity.EntityLivingBase) holders.get(0)).getHeldItemMainhand().getCount() == 10, holders);
            check("loot: insert from a table", run("loot insert " + xyz(box) + " loot minecraft:chests/simple_dungeon") > 0 && !chestStack(world, box, 1).isEmpty(),
                    chestStack(world, box, 1));
            check("loot: replace a slot", run("loot replace block " + xyz(box) + " container.20 loot minecraft:chests/simple_dungeon") > 0
                    && !chestStack(world, box, 20).isEmpty(), chestStack(world, box, 20));
            world.setBlockState(box.west(2), net.minecraft.init.Blocks.COAL_ORE.getDefaultState());
            int before = items((WorldServer) world, box.west(2));
            check("loot: spawn what mining drops", run("loot spawn " + xyz(box.west(2)) + " mine " + xyz(box.west(2)) + " minecraft:iron_pickaxe") == 1
                    && items((WorldServer) world, box.west(2)) == before + 1, items((WorldServer) world, box.west(2)));
            check("loot: unknown table fails", run("loot insert " + xyz(box) + " loot " + NS + ":nope") == 0, "");

            BlockPos tree = at.up(30).north(12);
            world.setBlockState(tree.down(), net.minecraft.init.Blocks.DIRT.getDefaultState());
            check("place: feature", run("place feature minecraft:oak " + xyz(tree)) == 1 && world.getBlockState(tree).getBlock() == net.minecraft.init.Blocks.LOG,
                    world.getBlockState(tree));
            check("place: unknown feature fails", run("place feature " + NS + ":nope " + xyz(tree)) == 0, "");
            BlockPos igloo = at.up(30).south(12);
            int placed = 0;
            boolean ran = run("place template minecraft:igloo/igloo_top " + xyz(igloo)) == 1;
            for (BlockPos p : BlockPos.getAllInBox(igloo, igloo.add(8, 5, 8))) {
                if (!world.isAirBlock(p)) {
                    placed++;
                }
            }
            check("place: template", ran && placed > 20, placed);
            placeAtTheEdge((WorldServer) world, at);
            packedBlocks();
            BlockPos joint = at.up(40);
            check("place: jigsaw at its target", run("place jigsaw " + NS + ":j bcst:t 1 " + xyz(joint)) == 1
                    // today's start piece sits with its floor one below the position: the jigsaw lands there
                    && world.getBlockState(joint.down()).getBlock() == net.minecraft.init.Blocks.GOLD_BLOCK, world.getBlockState(joint.down()));
            check("place: unknown structure fails", run("place structure " + NS + ":nope " + xyz(joint)) == 0, "");

            BlockPos col = new BlockPos(at.getX() + 64, 70, at.getZ() + 64);
            net.minecraft.world.biome.Biome was = world.getBiome(col);
            check("fillbiome: sets a biome", run("fillbiome " + xyz(col) + " " + xyz(col.add(3, 3, 3)) + " minecraft:desert") > 0
                    && world.getBiome(col.add(2, 0, 2)) == net.minecraft.init.Biomes.DESERT, world.getBiome(col.add(2, 0, 2)));
            check("fillbiome: replace leaves other biomes", run("fillbiome " + xyz(col) + " " + xyz(col.add(3, 3, 3)) + " minecraft:jungle replace minecraft:plains") == 0
                    && world.getBiome(col) == net.minecraft.init.Biomes.DESERT, world.getBiome(col));
            run("fillbiome " + xyz(col) + " " + xyz(col.add(3, 3, 3)) + " " + com.exiledradio.backportcore.locate.BiomeLocate.id(was));

            String team = "bcst_fn.a_team_name_over_16";
            check("team: names over 16 characters", run("team add " + team) > 0
                    && com.exiledradio.backportcore.mcfunction.arg.Teams.find(world.getScoreboard(), null, team) != null
                    && com.exiledradio.backportcore.mcfunction.arg.Teams.find(world.getScoreboard(), null, team).getName().length() <= 16, "");
            run("team join " + team + " @e[tag=bcst_fn_item]");
            check("team: join and select by the long name", run("execute if entity @e[team=" + team + "]") == 1, "");
            run("team modify " + team + " color red");
            check("team: modify by the long name", com.exiledradio.backportcore.mcfunction.arg.Teams.find(world.getScoreboard(), null, team) != null
                    && com.exiledradio.backportcore.mcfunction.arg.Teams.find(world.getScoreboard(), null, team).getColor() == net.minecraft.util.text.TextFormatting.RED, "");
            run("team remove " + team);
            check("team: remove forgets the stand-in", com.exiledradio.backportcore.mcfunction.arg.Teams.find(world.getScoreboard(), null, team) == null
                    && !com.exiledradio.backportcore.mcfunction.arg.Teams.internal(null, team).startsWith("bc."), "");

            run("scoreboard objectives modify " + OBJ + " numberformat styled {\"color\":\"gold\"}");
            run("scoreboard players display name #mac " + OBJ + " \"Macro\"");
            net.minecraft.nbt.NBTTagCompound sent = com.exiledradio.backportcore.mcfunction.cmd.ScoreCommands.Extras.snapshot(server()).getCompoundTag(OBJ);
            check("score formats: sent to clients", sent.getString("number_format").startsWith("styled")
                    && sent.getCompoundTag("scores").getCompoundTag("#mac").hasKey("name"), sent);

            for (Entity e : tagged((WorldServer) world, "bcst_fn_item")) {
                e.setDead();
            }
            world.removeTileEntity(box);
            world.setBlockToAir(box);
            for (BlockPos p : BlockPos.getAllInBox(tree.add(-4, -1, -4), tree.add(4, 10, 4))) {
                world.setBlockToAir(p);
            }
            for (BlockPos p : BlockPos.getAllInBox(igloo.add(-1, -1, -1), igloo.add(9, 6, 9))) {
                world.removeTileEntity(p);
                world.setBlockToAir(p);
            }
            world.setBlockToAir(joint);
            world.setBlockToAir(joint.down());
            for (Entity e : new ArrayList<Entity>(world.loadedEntityList)) {
                if (e instanceof net.minecraft.entity.item.EntityItem && e.getDistanceSq(box) < 400) {
                    e.setDead();
                }
            }
        });
        then(1, "functions: 7g time forms and today's statistics", world -> {
            // ---- /time, 26.1's world-clock forms beside the older ones
            long saved = world.getWorldTime();
            String cycle = world.getGameRules().getString("doDaylightCycle");
            for (WorldServer w : server().worlds) {
                w.setWorldTime(3 * 24000L + 5000L);
            }
            check("time: query minecraft:day (26.1 timeline)", run("time query minecraft:day") == 5000, run("time query minecraft:day"));
            check("time: query minecraft:day repetition", run("time query minecraft:day repetition") == 3, run("time query minecraft:day repetition"));
            check("time: query minecraft:moon", run("time query minecraft:moon") == 77000, run("time query minecraft:moon"));
            check("time: query time (the clock)", run("time query time") == 77000, run("time query time"));
            check("time: bare day is still the day count", run("time query day") == 3 && run("time query daytime") == 5000, run("time query day"));
            check("time: of <clock> query", run("time of minecraft:overworld query minecraft:day") == 5000, "");
            check("time: a pack timeline", run("time query " + NS + ":week") == 77000 % 168000 && run("time query " + NS + ":week repetition") == 0, run("time query " + NS + ":week"));
            check("time: unknown timeline fails", run("time query " + NS + ":nope") == 0, "");
            run("time set minecraft:noon");
            check("time: set a time marker moves forward to it", world.getWorldTime() == 3 * 24000L + 6000L, world.getWorldTime());
            run("time set minecraft:noon");
            check("time: on the marker, set waits a whole day", world.getWorldTime() == 4 * 24000L + 6000L, world.getWorldTime());
            run("time set " + NS + ":monday");
            check("time: a pack's time marker", world.getWorldTime() == 168000L, world.getWorldTime());
            run("time set day");
            check("time: set day keeps its older meaning", world.getWorldTime() == 7 * 24000L + 1000L, world.getWorldTime());
            run("time pause");
            check("time: pause stops the daylight cycle", !world.getGameRules().getBoolean("doDaylightCycle"), "");
            run("time resume");
            check("time: resume", world.getGameRules().getBoolean("doDaylightCycle"), "");
            run("time rate 2");
            long before = world.getWorldTime();
            com.exiledradio.backportcore.mcfunction.cmd.TimeCommands.tick(server());
            check("time: rate 2 adds a tick a tick", world.getWorldTime() == before + 1, world.getWorldTime() - before);
            run("time rate 1");
            world.getGameRules().setOrCreateGameRule("doDaylightCycle", cycle);
            for (WorldServer w : server().worlds) {
                w.setWorldTime(saved);
            }

            // ---- today's custom statistics 1.12.2 never kept
            check("stats: criterion damage_absorbed", "stat.damageAbsorbed".equals(name("minecraft.custom:minecraft.damage_absorbed")),
                    name("minecraft.custom:minecraft.damage_absorbed"));
            check("stats: swim_one_cm is today's swimming, not 1.12.2's swimOneCm", "stat.swimmingOneCm".equals(name("minecraft.custom:minecraft.swim_one_cm"))
                    && "stat.swimOneCm".equals(name("minecraft.custom:minecraft.walk_on_water_one_cm")), name("minecraft.custom:minecraft.swim_one_cm"));
            String[] all = {"damage_absorbed", "damage_resisted", "damage_blocked_by_shield", "damage_dealt_absorbed", "damage_dealt_resisted",
                    "total_world_time", "time_since_rest", "swim_one_cm", "strider_one_cm", "happy_ghast_one_cm", "nautilus_one_cm",
                    "interact_with_anvil", "interact_with_grindstone", "interact_with_smithing_table", "interact_with_blast_furnace",
                    "interact_with_smoker", "interact_with_lectern", "interact_with_campfire", "interact_with_cartography_table",
                    "interact_with_loom", "interact_with_stonecutter", "open_barrel", "bell_ring", "target_hit", "raid_trigger", "raid_win"};
            List<String> unknown = new ArrayList<String>();
            for (String s : all) {
                if (name("minecraft.custom:minecraft." + s) == null) {
                    unknown.add(s);
                }
            }
            check("stats: every 26.1 custom statistic 1.12.2 lacks is a criterion", unknown.isEmpty(), unknown);
            for (String o : new String[] {"bcab", "bcrs", "bcsh", "bcan", "bcrw"}) {
                ScoreObjective old = world.getScoreboard().getObjective(o);
                if (old != null) {
                    world.getScoreboard().removeObjective(old);
                }
            }
            run("scoreboard objectives add bcab minecraft.custom:minecraft.damage_absorbed");
            run("scoreboard objectives add bcrs minecraft.custom:minecraft.damage_resisted");
            run("scoreboard objectives add bcsh minecraft.custom:minecraft.damage_blocked_by_shield");
            run("scoreboard objectives add bcan minecraft.custom:minecraft.interact_with_anvil");
            run("scoreboard objectives add bcrw minecraft.custom:minecraft.raid_win");
            check("stats: objectives on today's statistics", world.getScoreboard().getObjective("bcab") != null
                    && world.getScoreboard().getObjective("bcsh") != null, "");
            net.minecraft.entity.player.EntityPlayerMP p = PoseTests.player((WorldServer) world, "Stats");
            p.setPosition(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
            p.setAbsorptionAmount(4F);
            p.hurtResistantTime = 0;
            p.attackEntityFrom(net.minecraft.util.DamageSource.GENERIC, 3F);
            check("stats: damage_absorbed counts what absorption soaked (tenths)", points(world, p, "bcab") == 30 && p.getAbsorptionAmount() == 1F,
                    points(world, p, "bcab") + ", absorption " + p.getAbsorptionAmount());
            p.setAbsorptionAmount(0F);
            p.setHealth(20F);
            p.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.init.MobEffects.RESISTANCE, 200, 1));
            p.hurtResistantTime = 0;
            p.attackEntityFrom(net.minecraft.util.DamageSource.GENERIC, 5F);
            check("stats: damage_resisted (P166, Resistance II takes 2 of 5)", points(world, p, "bcrs") == 20, points(world, p, "bcrs"));
            try {
                java.lang.reflect.Method shield = net.minecraftforge.fml.relauncher.ReflectionHelper.findMethod(net.minecraft.entity.player.EntityPlayer.class,
                        "damageShield", "func_184590_k", float.class);
                shield.invoke(p, 2.5F);
            } catch (Exception ex) {
                check("stats: damageShield callable", false, ex);
            }
            check("stats: damage_blocked_by_shield (P166)", points(world, p, "bcsh") == 25, points(world, p, "bcsh"));
            net.minecraft.stats.StatBase world0 = net.minecraft.stats.StatList.getOneShotStat("stat.totalWorldTime");
            net.minecraft.stats.StatBase rest = net.minecraft.stats.StatList.getOneShotStat("stat.timeSinceRest");
            int w0 = p.getStatFile().readStat(world0);
            int r0 = p.getStatFile().readStat(rest);
            new com.exiledradio.backportcore.mcfunction.ModernStats.Events().tick(new net.minecraftforge.fml.common.gameevent.TickEvent.PlayerTickEvent(
                    net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END, p));
            check("stats: total_world_time and time_since_rest tick", p.getStatFile().readStat(world0) == w0 + 1
                    && p.getStatFile().readStat(rest) == r0 + 1, p.getStatFile().readStat(world0) - w0);
            BlockPos anvil = at.up(8);
            world.setBlockState(anvil, Blocks.ANVIL.getDefaultState());
            world.setBlockState(anvil.down(), Blocks.STONE.getDefaultState());
            p.interactionManager.processRightClickBlock(p, world, ItemStack.EMPTY, net.minecraft.util.EnumHand.MAIN_HAND, anvil, EnumFacing.UP, 0.5F, 1F, 0.5F);
            check("stats: interact_with_anvil counts the anvil screen opening", points(world, p, "bcan") == 1 && p.openContainer != p.inventoryContainer,
                    points(world, p, "bcan") + ", " + p.openContainer);
            p.closeContainer();
            world.setBlockToAir(anvil);
            world.setBlockToAir(anvil.down());
            com.exiledradio.backportcore.mcfunction.ModernStats.award(p, "minecraft:raid_win", 1);
            check("stats: raid_win through ModernStats.award", points(world, p, "bcrw") == 1, points(world, p, "bcrw"));
            for (String o : new String[] {"bcab", "bcrs", "bcsh", "bcan", "bcrw"}) {
                ScoreObjective old = world.getScoreboard().getObjective(o);
                if (old != null) {
                    world.getScoreboard().removeObjective(old);
                }
            }
        });
        then(1, "functions: cleanup", world -> {
            for (int dx = 0; dx <= 2; dx++) {
                world.setBlockToAir(at.east(dx));
                world.setBlockToAir(at.up().east(dx));
            }
            ScoreObjective o = world.getScoreboard().getObjective(OBJ);
            if (o != null) {
                world.getScoreboard().removeObjective(o);
            }
            com.exiledradio.backportcore.mcfunction.Storage.set(server(), new net.minecraft.util.ResourceLocation(NS, "s"), new net.minecraft.nbt.NBTTagCompound());
            for (String t : new String[] {"bcst_fn_d", "bcst_fn_x", "bcst_fn_sum", "bcst_fn_loc"}) {
                for (Entity e : tagged((WorldServer) world, t)) {
                    e.setDead();
                }
            }
            for (int dx = 0; dx <= 2; dx++) {
                world.setBlockToAir(at.up(6).east(dx));
                world.setBlockToAir(at.up(7).east(dx));
            }
            world.removeTileEntity(at.up(2));
            world.setBlockToAir(at.up(2));
            deleteTree(pack());
            reload();
            check("functions: pack gone after reload", Functions.get() == null || Functions.get().function(Functions.id(NS + ":ret")) == null, "");
        });
    }
}
