package com.exiledradio.backportcore.selftest.mcfunction;

import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.mcfunction.Functions;
import com.exiledradio.backportcore.selftest.entity.PoseTests;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Phase 7 against real function packs from the plan's corpus: VeinMiner 1.3.6, Day Counter (Original) 4 and Armor Stand
 * Arms 2.7.3, each a 26.x pack. Group {@code functionpacks}: put the three zips (from Modrinth; not in git) in
 * {@code eclipse/config/backportcore/datapacks} first.
 */
public final class FunctionPackTests {

    static final String[] NAMESPACES = {"veinminer", "justwilly", "armor_stand_arms"};

    static EntityPlayerMP player;
    static EntityArmorStand stand;
    static EntityArmorStand looked;
    static Entity interaction;
    static BlockPos at;

    private FunctionPackTests() {
    }

    static boolean present() {
        File[] files = PackRepository.globalFolder().listFiles();
        int n = 0;
        if (files != null) {
            for (File f : files) {
                String s = f.getName().toLowerCase();
                if (s.startsWith("veinminer") || s.startsWith("daycounter") || s.startsWith("armor-stand-arms")) {
                    n++;
                }
            }
        }
        return n == 3;
    }

    public static Integer score(Scoreboard b, String holder, String objective) {
        ScoreObjective o = com.exiledradio.backportcore.mcfunction.arg.Objectives.find(b, null, objective);
        if (o == null || !b.entityHasObjective(holder, o)) {
            return null;
        }
        return b.getOrCreateScore(holder, o).getScorePoints();
    }

    public static void schedule() {
        then(1, "functionpacks: present", world -> {
            if (!check("functionpacks: the three zips are in the global packs folder", present(), PackRepository.globalFolder())) {
                return;
            }
            FunctionTests.reload();
        });
        then(3, "functionpacks: loaded", world -> {
            Functions f = Functions.get();
            if (f == null) {
                check("functionpacks: functions on", false, "");
                return;
            }
            for (String ns : NAMESPACES) {
                List<String> failed = new ArrayList<String>();
                for (Map.Entry<ResourceLocation, String> e : f.failed.entrySet()) {
                    if (e.getKey().getNamespace().equals(ns)) {
                        failed.add(e.getKey() + ": " + e.getValue());
                    }
                }
                check("functionpacks: every " + ns + " function parses", failed.isEmpty(), failed);
            }
            Scoreboard b = world.getScoreboard();
            Integer day = score(b, "$day", "daycounter");
            check("day counter: counts days", day != null && day == (int) (world.getWorldTime() / 24000), day + " at time " + world.getWorldTime());
            check("veinminer: set up", Integer.valueOf(1).equals(score(b, "init", "veinminer.settings"))
                    && com.exiledradio.backportcore.mcfunction.arg.Objectives.find(b, null, "veinminer.b.minecraft.coal_ore") != null && com.exiledradio.backportcore.mcfunction.arg.Objectives.find(b, null, "veinminer.t.minecraft.iron_pickaxe") != null, "");
            check("armor stand arms: set up", com.exiledradio.backportcore.mcfunction.arg.Objectives.find(b, null, "armor_stand_arms.placed") != null
                    && "stat.useItem.minecraft.armor_stand".equals(com.exiledradio.backportcore.mcfunction.arg.Objectives.find(b, null, "armor_stand_arms.placed").getCriteria().getName()), "");

            // A player with an iron pickaxe, a three-block coal vein, and a new armor stand.
            // 40 blocks from the functions group's spot, whose cleanup clears its own blocks
            at = new BlockPos(world.getSpawnPoint().getX() + 40, 200, world.getSpawnPoint().getZ() + 40);
            for (int dx = 0; dx < 3; dx++) {
                world.setBlockState(at.east(dx), Blocks.COAL_ORE.getDefaultState());
            }
            player = PoseTests.player((WorldServer) world, "Packs");
            player.setPositionAndRotation(at.getX() - 1.5, at.getY() - 1.1, at.getZ() + 0.5, -90F, 0F);
            player.rotationYawHead = -90F;
            player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            world.getMinecraftServer().getPlayerList().getPlayers().add(player);
            world.playerEntities.add(player);
            stand = new EntityArmorStand(world, at.getX() + 0.5, at.getY() + 3, at.getZ() + 3.5);
            stand.setNoGravity(true);
            world.spawnEntity(stand);
        });
        then(2, "functionpacks: act", world -> {
            Scoreboard b = world.getScoreboard();
            b.getOrCreateScore(player.getName(), com.exiledradio.backportcore.mcfunction.arg.Objectives.find(b, null, "armor_stand_arms.placed")).setScorePoints(1);
            // as a client's dig packet: in the next tick's task queue (VeinMinerTests.digLikeAClient)
            final net.minecraft.server.MinecraftServer server = world.getMinecraftServer();
            Thread t = new Thread(() -> server.addScheduledTask(() -> check("veinminer: the first block breaks",
                    player.interactionManager.tryHarvestBlock(at), player.world.getBlockState(at))), "bcst functionpacks dig");
            t.start();
            t.join();
        });
        then(4, "functionpacks: results", world -> {
            int left = 0;
            for (int dx = 0; dx < 3; dx++) {
                if (world.getBlockState(at.east(dx)).getBlock() == Blocks.COAL_ORE) {
                    left++;
                }
            }
            check("veinminer: mines the whole vein", left == 0, left + " coal ore left");
            check("armor stand arms: a placed stand gets arms", stand.getShowArms(), "");
        });
        then(1, "armor stand arms: look", world -> {
            // sneaking with an empty hand, looking at a stand without arms two blocks south
            BlockPos base = at.up(10);
            player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
            player.setPositionAndRotation(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0F, 0F);
            player.rotationYawHead = 0F;
            player.setSneaking(true);
            looked = new EntityArmorStand(world, base.getX() + 0.5, base.getY(), base.getZ() + 2.5);
            looked.setNoGravity(true);
            world.spawnEntity(looked);
            Scoreboard b = world.getScoreboard();
            b.getOrCreateScore(player.getName(), com.exiledradio.backportcore.mcfunction.arg.Objectives.find(b, null, "armor_stand_arms.raycast_start")).setScorePoints(0);
        });
        then(2, "armor stand arms: right-click", world -> {
            interaction = null;
            for (Entity e : world.loadedEntityList) {
                if (e instanceof com.exiledradio.backportcore.mcfunction.entity.EntityInteraction && e.getDistanceSq(looked.posX, looked.posY, looked.posZ) < 1) {
                    interaction = e;
                }
            }
            Scoreboard b = world.getScoreboard();
            String why = "predicate " + com.exiledradio.backportcore.mcfunction.Engine.get().run(com.exiledradio.backportcore.mcfunction.Source.server(world.getMinecraftServer()),
                    "execute if entity @a[predicate=armor_stand_arms:looking_at_armor_stand]")
                    + ", config " + score(b, "&right_click_arms", "armor_stand_arms.config")
                    + ", raycast_start " + score(b, player.getName(), "armor_stand_arms.raycast_start")
                    + ", hit " + score(b, player.getName(), "armor_stand_arms.raycast_hit")
                    + ", distance " + score(b, player.getName(), "armor_stand_arms.raycast_distance");
            check("armor stand arms: looking at a stand puts an interaction on it", interaction != null, why);
            check("armor stand arms: the stand has no arms yet", !looked.getShowArms(), "");
            if (interaction != null) {
                player.interactOn(interaction, EnumHand.MAIN_HAND);
            }
        });
        then(1, "armor stand arms: right-click result", world -> {
            check("armor stand arms: right-clicking gives the stand arms", looked.getShowArms(), "");
            net.minecraft.advancements.Advancement adv = world.getMinecraftServer().getAdvancementManager()
                    .getAdvancement(new ResourceLocation("armor_stand_arms", "right_click"));
            check("armor stand arms: its reward function revoked the advancement", adv != null && !player.getAdvancements().getProgress(adv).isDone(), "");
            player.setSneaking(false);
            looked.setDead();
            if (interaction != null) {
                interaction.setDead();
            }
        });
        then(1, "functionpacks: cleanup", world -> {
            world.getMinecraftServer().getPlayerList().getPlayers().remove(player);
            world.playerEntities.remove(player);
            stand.setDead();
            for (Entity e : new ArrayList<Entity>(world.loadedEntityList)) {
                if (e instanceof net.minecraft.entity.item.EntityItem && e.getDistanceSq(at) < 100) {
                    e.setDead();
                }
            }
            for (int dx = 0; dx < 3; dx++) {
                world.setBlockToAir(at.east(dx));
            }
        });
    }
}
