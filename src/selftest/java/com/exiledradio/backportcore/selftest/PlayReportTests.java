package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.entity.WaterFloorPath;
import com.exiledradio.backportcore.mcfunction.BiomeNetwork;
import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.presentation.versions.TitleOwner;
import com.exiledradio.backportcore.structure.ModernItems;

import com.google.gson.JsonParser;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * What the DP Test 1 play-test reported on 2026-12-12: who hears a command run {@code as} an entity, objective names,
 * {@code /data}'s wording, biomes sent alone, the last item of a stack (P183) and golems in water (P184). With
 * {@code BCST_ASA} naming an unpacked Armor Stand Arms pack, also that pack played by a fake player. Group
 * {@code playreport}.
 */
final class PlayReportTests {

    static BlockPos at;
    static EntityPlayerMP player;
    static final EntityIronGolem[] GOLEMS = new EntityIronGolem[2];
    static final double[] TURNED = new double[2];
    static final float[] YAW = new float[2];
    static final int[] ARRIVED = {-1, -1};

    private PlayReportTests() {
    }

    static List<String> heard(World world, String line) {
        PlaytestChatTests.Recorder r = new PlaytestChatTests.Recorder(world.getMinecraftServer(), world);
        Engine.get().run(Source.of(r), line);
        return r.heard;
    }

    static void chat(World world) {
        EntityCow cow = new EntityCow(world);
        cow.setPosition(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
        cow.addTag("bcst_report");
        cow.setNoAI(true);
        world.spawnEntity(cow);
        List<String> h = heard(world, "execute as @e[tag=bcst_report] at @s run data get entity @s Health");
        check("play report: execute as a cow answers the runner, as the runner", h.size() == 1 && h.get(0).equals("Cow has the following entity data: 10.0f"), h);
        h = heard(world, "data get entity @e[tag=bcst_report,limit=1] Health");
        check("play report: data get's wording", h.size() == 1 && h.get(0).equals("Cow has the following entity data: 10.0f"), h);
        h = heard(world, "data get entity @e[tag=bcst_report,limit=1] Health 2");
        check("play report: data get's scaled wording", h.size() == 1 && h.get(0).equals("Health on Cow after scale factor of 2.00 is 20"), h);
        h = heard(world, "data merge entity @e[tag=bcst_report,limit=1] {Health:5f}");
        check("play report: data merge's wording", h.size() == 1 && h.get(0).equals("Modified entity data of Cow"), h);
        h = heard(world, "data merge storage bcst:x {a:1}");
        check("play report: storage wording", h.size() == 1 && h.get(0).equals("Modified storage bcst:x"), h);
        h = heard(world, "data get storage bcst:x");
        check("play report: storage contents", h.size() == 1 && h.get(0).startsWith("Storage bcst:x has the following contents: {"), h);
        cow.setDead();
        heard(world, "scoreboard objectives add bcst_a_really_long_objective_name dummy {\"text\":\"Long one\",\"color\":\"red\"}");
        h = heard(world, "scoreboard objectives list");
        check("play report: objectives list", h.size() == 1 && h.get(0).contains("[§cLong one§r]"), h);
        heard(world, "scoreboard objectives remove bcst_a_really_long_objective_name");
        h = heard(world, "bossbar add bcst:bar \"Hello\"");
        check("play report: a plain boss bar name", h.size() == 1 && h.get(0).equals("Created custom bossbar [Hello]"), h);
        heard(world, "bossbar remove bcst:bar");
        String d = Texts.build(new JsonParser().parse("[{\"text\":\"A\"},\"\\n\",{\"translate\":\"jodek.version\",\"fallback\":\"Version\"},{\"text\":\" \"},"
                + "{\"text\":\"2.7.3\",\"color\":\"#55ff55\"}]")).getFormattedText();
        check("play report: a pack's description keeps fallbacks and hex colors", d.contains("Version") && d.contains("§a2.7.3"), d);
        BiomeNetwork.Biomes b = new BiomeNetwork.Biomes(3, -4, new byte[256]);
        b.biomes[17] = 9;
        io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        b.toBytes(buf);
        BiomeNetwork.Biomes c = new BiomeNetwork.Biomes();
        c.fromBytes(buf);
        check("play report: the biome packet reads back", c.x == 3 && c.z == -4 && java.util.Arrays.equals(b.biomes, c.biomes), c.x + " " + c.z);
    }

    static void floor(World world, BlockPos from, BlockPos to, net.minecraft.block.state.IBlockState s) {
        for (BlockPos p : BlockPos.getAllInBox(from, to)) {
            world.setBlockState(p, s, 2);
        }
    }

    /** The armor stand under the crosshair of the fake player, or an interaction in front of it, as a client picks it. */
    static Entity pick(World world) {
        Vec3d eye = new Vec3d(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        Vec3d end = eye.add(player.getLookVec().scale(4.5));
        Entity best = null;
        double near = Double.MAX_VALUE;
        for (Entity e : world.getEntitiesWithinAABBExcludingEntity(player, new AxisAlignedBB(eye.x, eye.y, eye.z, end.x, end.y, end.z).grow(1))) {
            if (e.canBeCollidedWith()) {
                RayTraceResult r = e.getEntityBoundingBox().grow(e.getCollisionBorderSize()).calculateIntercept(eye, end);
                if (r != null && eye.distanceTo(r.hitVec) < near) {
                    near = eye.distanceTo(r.hitVec);
                    best = e;
                }
            }
        }
        return best;
    }

    static EntityArmorStand stand(World world) {
        List<EntityArmorStand> l = world.getEntitiesWithinAABB(EntityArmorStand.class, new AxisAlignedBB(at).grow(5));
        return l.size() == 1 ? l.get(0) : null;
    }

    static void use() {
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.ARMOR_STAND, 1));
        player.interactionManager.processRightClickBlock(player, player.world, player.getHeldItemMainhand(), EnumHand.MAIN_HAND,
                at.add(2, 0, 0), EnumFacing.UP, 0.5F, 1F, 0.5F);
    }

    static void schedule() {
        then(1, "play report: chat", world -> {
            at = new BlockPos(world.getSpawnPoint().getX() + 40, 200, world.getSpawnPoint().getZ() + 40);
            chat(world);
        });
        then(1, "play report: spawn eggs by today's names", world -> {
            String[][] eggs = {{"cow", "cow"}, {"magma_cube", "magma_cube"}, {"zombified_piglin", "zombie_pigman"}, {"vindicator", "vindication_illager"}};
            for (String[] e : eggs) {
                ItemStack s = ModernItems.stack("minecraft:" + e[0] + "_spawn_egg");
                check("play report: " + e[0] + "_spawn_egg", s.getItem() == Items.SPAWN_EGG
                        && ("minecraft:" + e[1]).equals(String.valueOf(net.minecraft.item.ItemMonsterPlacer.getNamedIdFrom(s))), s.getTagCompound());
            }
            check("play report: no egg of a mob that is not here", ModernItems.stack("minecraft:bcst_nobody_spawn_egg").isEmpty(), "");
            ItemStack cow = ModernItems.stack("minecraft:cow_spawn_egg");
            check("play report: a cow egg test takes only cow eggs", com.exiledradio.backportcore.mcfunction.arg.Things.isItem("minecraft:cow_spawn_egg").test(cow)
                    && !com.exiledradio.backportcore.mcfunction.arg.Things.isItem("minecraft:cow_spawn_egg").test(ModernItems.stack("minecraft:pig_spawn_egg")), "");
            ItemStack icon = com.exiledradio.backportcore.datapack.component.Components.stack(new JsonParser().parse("{\"id\":\"minecraft:cow_spawn_egg\"}"), null);
            check("play report: an advancement icon's egg keeps its mob", ItemStack.areItemStacksEqual(cow, icon), icon.getTagCompound());
        });
        then(1, "play report: window title", world -> {
            TitleOwner t = new TitleOwner();
            t.start("Minecraft 1.12.2", false);
            check("play report: Core names the window", t.set("Minecraft 1.12.2", "A") && !t.set("A", "A") && t.set("A", "B"), "");
            check("play report: a title another mod sets later stays", !t.set("My Pack", "C") && !t.set("C", "D"), "");
            t = new TitleOwner();
            t.start("Minecraft 1.12.2", false);
            check("play report: a title set in another mod's pre-init stays", !t.set("My Pack", "A") && !t.set("My Pack", "B"), "");
            t = new TitleOwner();
            t.start("Minecraft 1.12.2", true);
            check("play report: Custom Window Title's own default stays", !t.set("Minecraft 1.12.2", "A"), "");
            t = new TitleOwner();
            t.start(null, false);
            check("play report: an unreadable title is still set once per change", t.set(null, "A") && !t.set(null, "A"), "");
        });
        then(1, "play report: the last armor stand of a stack (P183)", world -> {
            check("P183 applied", "applied".equals(Asm.state("P183")), Asm.state("P183"));
            floor(world, at.add(-3, 0, -3), at.add(5, 0, 3), Blocks.STONE.getDefaultState());
            player = PoseTests.player((WorldServer) world, "Report");
            player.setPositionAndRotation(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, -90F, 15F);
            player.rotationYawHead = -90F;
            world.getMinecraftServer().getPlayerList().getPlayers().add(player);
            world.playerEntities.add(player);
        });
        for (GameType mode : new GameType[] {GameType.SURVIVAL, GameType.CREATIVE}) {
            then(2, "play report: the only armor stand, " + mode.getName(), world -> {
                player.interactionManager.setGameType(mode);
                int before = player.getStatFile().readStat(StatList.getObjectUseStats(Items.ARMOR_STAND));
                use();
                int after = player.getStatFile().readStat(StatList.getObjectUseStats(Items.ARMOR_STAND));
                check("play report: placing the only armor stand counts (" + mode.getName() + ")", after == before + 1 && stand(world) != null, before + " -> " + after);
                for (EntityArmorStand s : world.getEntitiesWithinAABB(EntityArmorStand.class, new AxisAlignedBB(at).grow(5))) {
                    s.setDead();
                }
            });
        }
        then(2, "play report: armor stands gone", world -> {
            player.inventory.clear();
        });
        String asa = System.getenv("BCST_ASA");
        if (asa != null && !asa.isEmpty()) {
            armorStandArms(new File(asa));
        }
        golems();
        then(1, "play report: player gone", world -> {
            world.getMinecraftServer().getPlayerList().getPlayers().remove(player);
            world.playerEntities.remove(player);
        });
    }

    static void armorStandArms(File from) {
        File to = new File(PackRepository.globalFolder(), "bcst_asa");
        then(1, "play report: Armor Stand Arms, loaded", world -> {
            Path src = from.toPath();
            try (Stream<Path> walk = Files.walk(src)) {
                for (Path p : walk.collect(Collectors.toList())) {
                    Path out = to.toPath().resolve(src.relativize(p).toString());
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(out);
                    } else {
                        Files.copy(p, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            FunctionTests.reload();
            world.getMinecraftServer().reload();
        });
        then(5, "play report: Armor Stand Arms, a stand placed", world -> use());
        then(4, "play report: Armor Stand Arms, arms", world -> {
            EntityArmorStand s = stand(world);
            check("Armor Stand Arms: a placed stand gets arms", s != null && s.getShowArms(), s);
            player.inventory.clear();
            player.setSneaking(true);
        });
        then(6, "play report: Armor Stand Arms, shift and right-click", world -> {
            Entity e = pick(world);
            check("Armor Stand Arms: sneaking and looking puts its interaction in front", e instanceof com.exiledradio.backportcore.mcfunction.entity.EntityInteraction,
                    e + " " + player.isSneaking());
            if (e != null) {
                player.interactOn(e, EnumHand.MAIN_HAND);
            }
        });
        then(4, "play report: Armor Stand Arms, result", world -> {
            EntityArmorStand s = stand(world);
            check("Armor Stand Arms: the click takes the arms off", s != null && !s.getShowArms(), s);
            Entity e = pick(world);
            if (e != null) {
                player.interactOn(e, EnumHand.MAIN_HAND);
            }
        });
        then(4, "play report: Armor Stand Arms, again", world -> {
            EntityArmorStand s = stand(world);
            check("Armor Stand Arms: the next click puts them back", s != null && s.getShowArms(), s);
            player.setSneaking(false);
        });
        then(4, "play report: Armor Stand Arms, done", world -> {
            check("Armor Stand Arms: standing up removes the interaction", !(pick(world) instanceof com.exiledradio.backportcore.mcfunction.entity.EntityInteraction), pick(world));
            EntityArmorStand s = stand(world);
            if (s != null) {
                s.setDead();
            }
            FunctionTests.deleteTree(to);
            FunctionTests.reload();
        });
    }

    /** Two pools 4 deep with stairs up at the far side: golem 0 with 1.12.2's path, golem 1 with P184's. */
    static BlockPos pool(int i) {
        return at.add(0, 10, 20 + i * 14);
    }

    static void golems() {
        then(1, "play report: golems in water (P184)", world -> {
            check("P184 applied", "applied".equals(Asm.state("P184")), Asm.state("P184"));
            for (int i = 0; i < 2; i++) {
                BlockPos p = pool(i);
                floor(world, p.add(-4, 0, -4), p.add(20, 5, 4), Blocks.STONE.getDefaultState());
                floor(world, p.add(-4, 6, -4), p.add(20, 10, 4), Blocks.AIR.getDefaultState());
                for (int z = -4; z <= 4; z += 8) {
                    floor(world, p.add(-4, 6, z), p.add(20, 9, z), Blocks.STONE.getDefaultState());
                }
                for (int x = 1; x <= 13; x++) {
                    int low = x <= 10 ? 2 : x - 8;
                    floor(world, p.add(x, low, -3), p.add(x, 5, 3), Blocks.WATER.getDefaultState());
                }
                EntityIronGolem g = new EntityIronGolem(world);
                g.setPosition(p.getX() - 1.5, p.getY() + 6, p.getZ() + 0.5);
                g.tasks.taskEntries.clear();
                g.targetTasks.taskEntries.clear();
                world.spawnEntity(g);
                GOLEMS[i] = g;
            }
        });
        for (int t = 0; t < 120; t++) {
            final int now = t * 5;
            then(5, "play report: golems walking", world -> {
                for (int i = 0; i < 2; i++) {
                    EntityIronGolem g = GOLEMS[i];
                    BlockPos p = pool(i);
                    if (ARRIVED[i] >= 0) {
                        continue;
                    }
                    TURNED[i] += Math.abs(MathHelper.wrapDegrees(g.rotationYaw - YAW[i]));
                    YAW[i] = g.rotationYaw;
                    if (g.posX > p.getX() + 16 && !g.isInWater()) {
                        ARRIVED[i] = now;
                        continue;
                    }
                    WaterFloorPath.on = i == 1;
                    if (g.getNavigator().noPath()) {
                        g.getNavigator().tryMoveToXYZ(Math.min(g.posX + 12, p.getX() + 18.5), p.getY() + 6, p.getZ() + 0.5, 1.0);
                    }
                    WaterFloorPath.on = true;
                }
            });
        }
        then(1, "play report: golems across", world -> {
            for (int i = 0; i < 2; i++) {
                System.out.println("[play report] golem " + (i == 0 ? "1.12.2" : "P184") + ": arrived " + ARRIVED[i] + ", ticked " + GOLEMS[i].ticksExisted + ", turned " + (int) TURNED[i]
                        + ", at " + GOLEMS[i].getPositionVector().subtract(new Vec3d(pool(i))));
            }
            check("play report: a golem crosses deep water along its floor", ARRIVED[1] >= 0 && TURNED[1] < 720, ARRIVED[0] + " " + ARRIVED[1]);
            for (int i = 0; i < 2; i++) {
                GOLEMS[i].setDead();
                floor(world, pool(i).add(-4, 0, -4), pool(i).add(20, 10, 4), Blocks.AIR.getDefaultState());
            }
            floor(world, at.add(-3, 0, -3), at.add(5, 0, 3), Blocks.AIR.getDefaultState());
        });
    }
}
