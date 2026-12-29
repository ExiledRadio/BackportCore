package com.exiledradio.backportcore.selftest.mcfunction;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.entity.DoorPath;
import com.exiledradio.backportcore.entity.GolemFight;
import com.exiledradio.backportcore.entity.WaterFloorPath;
import com.exiledradio.backportcore.mcfunction.BiomeNetwork;
import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.presentation.versions.TitleOwner;
import com.exiledradio.backportcore.selftest.TestBlocks;
import com.exiledradio.backportcore.selftest.entity.PoseTests;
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
import net.minecraft.pathfinding.PathNodeType;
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
 * {@code /data}'s wording, biomes sent alone, the last item of a stack (P183), golems in water (P184); on
 * 2026-12-13: when golems fight (P185) and doors as mobs see them (P186, P187). With
 * {@code BCST_ASA} naming an unpacked Armor Stand Arms pack, also that pack played by a fake player. Group
 * {@code playreport}.
 */
public final class PlaySessionTests {

    static BlockPos at;
    static EntityPlayerMP player;
    static final EntityIronGolem[] GOLEMS = new EntityIronGolem[2];
    static final double[] TURNED = new double[2];
    static final float[] YAW = new float[2];
    static final int[] ARRIVED = {-1, -1};

    private PlaySessionTests() {
    }

    static List<String> heard(World world, String line) {
        FunctionFeedbackTests.Recorder r = new FunctionFeedbackTests.Recorder(world.getMinecraftServer(), world);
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
        BiomeNetwork.Biomes b = new BiomeNetwork.Biomes(3, -4, new int[256]);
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

    public static void schedule() {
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
        then(1, "play report: the player's loot table", world -> {
            EntityPlayerMP victim = PoseTests.player((WorldServer) world, "Victim");
            EntityPlayerMP killer = PoseTests.player((WorldServer) world, "Killer");
            victim.setPosition(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
            killer.setPosition(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
            File pack = new File(net.minecraftforge.common.DimensionManager.getCurrentSaveRootDirectory(), "datapacks/bcst_heads");
            FunctionFeedbackTests.Recorder r = new FunctionFeedbackTests.Recorder(world.getMinecraftServer(), world);
            Source asKiller = Source.of(r).withEntity(killer);
            world.spawnEntity(victim);
            Engine.get().run(asKiller, "loot spawn ~ ~ ~ kill " + victim.getUniqueID());
            check("play report: loot kill on a player with no pack gives nothing, and no error", r.heard.toString().contains("0 items"), r.heard);
            r.heard.clear();
            try {
                write(new File(pack, "pack.mcmeta"), "{\"pack\":{\"description\":\"heads\",\"min_format\":[129,0],\"max_format\":[129,0]}}");
                write(new File(pack, "data/minecraft/loot_table/entities/player.json"), "{\"type\":\"minecraft:entity\",\"pools\":[{\"rolls\":1,"
                        + "\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:player_head\",\"modifier\":[{\"type\":\"minecraft:set_name\","
                        + "\"entity\":\"this\"},{\"type\":\"minecraft:fill_player_head\",\"entity\":\"this\"}],\"condition\":{\"type\":"
                        + "\"minecraft:killed_by_player\"}}]}]}");
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
            PackRepository.reload();
            com.exiledradio.backportcore.datapack.WorldPacks.reload(world.getMinecraftServer());
            world.getLootTableManager().reloadLootTables();
            Engine.get().run(asKiller, "loot spawn ~ ~ ~ kill " + victim.getUniqueID());
            check("play report: loot kill on a player gives the pack's head", heads(world, "PoseVictim") == 1, r.heard + " " + heads(world, "PoseVictim"));
            victim.setHealth(0);
            victim.onDeath(net.minecraft.util.DamageSource.OUT_OF_WORLD);
            check("play report: a death no player caused drops no head", heads(world, "PoseVictim") == 0, "");
            victim.setHealth(20);
            world.getGameRules().setOrCreateGameRule("keepInventory", "true");
            net.minecraftforge.fml.common.ObfuscationReflectionHelper.setPrivateValue(EntityPlayerMP.class, victim, 0, "field_147101_bU");
            victim.hurtResistantTime = 0;
            boolean hit = victim.attackEntityFrom(net.minecraft.util.DamageSource.causePlayerDamage(killer), 1000);
            world.getGameRules().setOrCreateGameRule("keepInventory", "false");
            check("play report: a player killed by a player drops the pack's head", hit && heads(world, "PoseVictim") == 1, hit + " health " + victim.getHealth());
            world.removeEntityDangerously(victim);
            FunctionTests.deleteTree(pack);
            PackRepository.reload();
            com.exiledradio.backportcore.datapack.WorldPacks.reload(world.getMinecraftServer());
            world.getLootTableManager().reloadLootTables();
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
        entityTests();
        packNbt();
        String heads = System.getenv("BCST_HEADS");
        if (heads != null) {
            mobHeads(new File(heads));
        }
        golems();
        fights();
        doors();
        then(1, "play report: player gone", world -> {
            world.getMinecraftServer().getPlayerList().getPlayers().remove(player);
            world.playerEntities.remove(player);
        });
    }

    private static void copy(File from, File to) throws java.io.IOException {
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
    }

    private static boolean is(Entity e, String test) {
        return com.exiledradio.backportcore.predicate.ModernPredicates.entity(new JsonParser().parse(test), e, e.getPositionVector(), null);
    }

    /** What Mine Treasure's chests hang on: number types, raw components in commands, and a summoned stand's boots and rider. */
    static void packNbt() {
        then(1, "play report: pack NBT", world -> {
            net.minecraft.nbt.NBTTagCompound n = com.exiledradio.backportcore.datapack.component.Components.nbt(new JsonParser().parse(
                    "{\"a\":1,\"b\":300,\"c\":70000,\"d\":0.5,\"e\":[1,300],\"f\":0.1}"));
            check("play report: a file's numbers take the smallest NBT type", n.getTag("a").getId() == 1 && n.getTag("b").getId() == 2
                    && n.getTag("c").getId() == 3 && n.getTag("d").getId() == 5 && n.getTagList("e", 2).tagCount() == 2 && n.getTag("f").getId() == 6, n.toString());
            net.minecraft.nbt.NBTTagCompound modern = com.exiledradio.backportcore.datapack.component.Components.nbt(new com.google.gson.JsonPrimitive(
                    "{equipment:{feet:{id:\"minecraft:acacia_button\",count:1,components:{\"minecraft:custom_data\":{name:\"Drv\"}}}},Passengers:[{id:\"minecraft:item_display\"}]}"));
            net.minecraft.nbt.NBTTagCompound old = com.exiledradio.backportcore.mcfunction.nbt.EntityNbt.toLegacy(modern);
            ItemStack feet = new ItemStack(old.getTagList("ArmorItems", 10).getCompoundTagAt(0));
            check("play report: a wood 1.12.2 lacks gives the oak button, with its data", feet.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.WOODEN_BUTTON)
                    && feet.hasTagCompound() && "Drv".equals(feet.getTagCompound().getString("name")), old.toString());
            check("play report: a rider's id is the entity here", "backportcore:item_display".equals(old.getTagList("Passengers", 10).getCompoundTagAt(0).getString("id")), old.toString());
            net.minecraft.nbt.NBTTagCompound view = com.exiledradio.backportcore.mcfunction.nbt.EntityNbt.itemView(feet).getCompoundTag("components");
            check("play report: commands walk into custom_data", "Drv".equals(view.getCompoundTag("minecraft:custom_data").getString("name")), view.toString());
            String here = com.exiledradio.backportcore.advancement.AdventuringTime.standingIn(world, at);
            check("play report: a location's biome is the one the player stands in",
                    com.exiledradio.backportcore.predicate.ModernPredicates.biomeIs(here, world, at)
                            && !com.exiledradio.backportcore.predicate.ModernPredicates.biomeIs("#minecraft:is_nether", world, at), here);
        });
    }

    /** 26.x's entity tests, each key with and without its namespace. */
    static void entityTests() {
        then(1, "play report: 26.x's entity tests", world -> {
            net.minecraft.entity.monster.EntityZombie z = new net.minecraft.entity.monster.EntityZombie(world);
            z.setPosition(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
            z.addTag("a");
            z.addTag("b");
            z.ticksExisted = 40;
            z.motionX = 0.1;
            z.motionY = z.motionZ = 0;
            z.fallDistance = 5;
            z.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            EntityCow cow = new EntityCow(world);
            net.minecraft.entity.passive.EntitySheep sheep = new net.minecraft.entity.passive.EntitySheep(world);
            sheep.setFleeceColor(net.minecraft.item.EnumDyeColor.SILVER);
            sheep.setSheared(true);
            net.minecraft.entity.monster.EntitySlime slime = new net.minecraft.entity.monster.EntitySlime(world);
            Object[][] tests = {
                    {z, "entity_type", "'minecraft:zombie'", true}, {z, "entity_type", "'minecraft:cow'", false}, {z, "flags", "{is_baby:false}", true},
                    {z, "flags", "{is_in_water:true}", false}, {z, "entity_tags", "{any_of:['a','x']}", true}, {z, "entity_tags", "{all_of:['a','x']}", false},
                    {z, "entity_tags", "{none_of:['x']}", true}, {z, "entity_tags", "{none_of:['b']}", false}, {z, "periodic_tick", "20", true},
                    {z, "periodic_tick", "3", false}, {z, "movement", "{horizontal_speed:{min:1.9,max:2.1}}", true}, {z, "movement", "{speed:{min:3}}", false},
                    {z, "movement", "{fall_distance:{min:4}}", true}, {z, "slots", "{'weapon.mainhand':{items:'minecraft:iron_sword'}}", true},
                    {z, "slots", "{'weapon.offhand':{items:'minecraft:iron_sword'}}", false}, {sheep, "components", "{'minecraft:sheep/color':'light_gray'}", true},
                    {sheep, "components", "{'minecraft:sheep/color':'red'}", false}, {sheep, "type_specific/sheep", "{sheared:true}", true},
                    {sheep, "type_specific/sheep", "{sheared:false}", false}, {cow, "components", "{'minecraft:cow/variant':'minecraft:temperate'}", true},
                    {cow, "components", "{'minecraft:cow/variant':'minecraft:warm'}", false}, {sheep, "components", "{'minecraft:cow/variant':'minecraft:temperate'}", false},
                    {slime, "type_specific/cube_mob", "{size:{min:1,max:4}}", true}, {cow, "type_specific/cube_mob", "{size:{min:0}}", false},
                    {cow, "type_specific/raider", "{has_raid:false}", false}, {z, "movement_affected_by", "{dimension:'minecraft:overworld'}", true}};
            for (Object[] t : tests) {
                boolean bare = is((Entity) t[0], "{'" + t[1] + "':" + t[2] + "}");
                boolean full = is((Entity) t[0], "{'minecraft:" + t[1] + "':" + t[2] + "}");
                check("play report: entity test " + t[1] + " " + t[2] + " is " + t[3], bare == (Boolean) t[3] && full == bare, bare + " " + full);
            }
            z.setChild(true);
            check("play report: a baby zombie is a baby", is(z, "{'minecraft:flags':{is_baby:true}}"), "");
        });
    }

    /** The real Mob Heads with its library (5555ff lib), unpacked as {@code a_lib} and {@code b_heads} under this folder. */
    static void mobHeads(File from) {
        File lib = new File(PackRepository.globalFolder(), "bcst_heads_a_lib");
        File heads = new File(PackRepository.globalFolder(), "bcst_heads_b_heads");
        then(1, "play report: Mob Heads, loaded", world -> {
            copy(new File(from, "a_lib"), lib);
            copy(new File(from, "b_heads"), heads);
            FunctionTests.reload();
            world.getMinecraftServer().reload();
        });
        then(20, "play report: Mob Heads, all rates 100%", world ->
                System.out.println("[play report] set_1: " + heard(world, "function mob_heads:config/update/set_1")));
        then(2, "play report: Mob Heads, kills", world -> {
            EntityPlayerMP killer = PoseTests.player((WorldServer) world, "Hunter");
            killer.setPosition(at.getX() + 1.5, at.getY() + 1, at.getZ() + 0.5);
            for (String mob : new String[] {"zombie", "skeleton", "creeper", "cow", "sheep", "spider", "enderman"}) {
                net.minecraft.entity.EntityLiving e = (net.minecraft.entity.EntityLiving) net.minecraft.entity.EntityList.createEntityByIDFromName(
                        new net.minecraft.util.ResourceLocation(mob), world);
                e.setPosition(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
                e.setNoAI(true);
                world.spawnEntity(e);
                e.attackEntityFrom(net.minecraft.util.DamageSource.causePlayerDamage(killer), 1000);
                List<String> got = new java.util.ArrayList<String>();
                boolean head = false;
                for (Entity d : new java.util.ArrayList<Entity>(world.loadedEntityList)) {
                    if (d instanceof net.minecraft.entity.item.EntityItem && !d.isDead) {
                        ItemStack s = ((net.minecraft.entity.item.EntityItem) d).getItem();
                        got.add(s.getCount() + " " + s.getDisplayName());
                        head |= s.getItem() == Items.SKULL;
                        d.setDead();
                    }
                }
                check("Mob Heads: a " + mob + " a player killed drops its head", head && !got.toString().contains("mob_heads."), got);
            }
            FunctionTests.deleteTree(lib);
            FunctionTests.deleteTree(heads);
            FunctionTests.reload();
            world.getMinecraftServer().reload();
        });
    }

    static void armorStandArms(File from) {
        File to = new File(PackRepository.globalFolder(), "bcst_asa");
        then(1, "play report: Armor Stand Arms, loaded", world -> {
            copy(from, to);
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

    private static void write(File f, String text) throws java.io.IOException {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** Takes away the dropped heads of this player, and counts them. */
    private static int heads(World world, String owner) {
        int n = 0;
        for (Entity e : new java.util.ArrayList<Entity>(world.loadedEntityList)) {
            if (e instanceof net.minecraft.entity.item.EntityItem && !e.isDead) {
                ItemStack s = ((net.minecraft.entity.item.EntityItem) e).getItem();
                if (s.getItem() == Items.SKULL && s.getMetadata() == 3) {
                    if (s.hasTagCompound() && s.getTagCompound().toString().contains(owner)) {
                        n++;
                    }
                    e.setDead();
                }
            }
        }
        return n;
    }

    /** Vanilla's melee task with its count to the next blow in reach. */
    private static final class Melee extends net.minecraft.entity.ai.EntityAIAttackMelee {
        Melee(EntityIronGolem golem) {
            super(golem, 1.0, true);
        }

        int after(int ticks) {
            this.attacker.ticksExisted = 100;
            this.attackTick = 20;
            resetTask();
            this.attacker.ticksExisted = 100 + ticks;
            startExecuting();
            return this.attackTick;
        }
    }

    /** @return whether a golem takes the player who hit it for its target within three AI ticks */
    private static boolean fightsBack(World world, EntityPlayerMP hitter, boolean today, boolean far, boolean wall) {
        GolemFight.on = today;
        EntityIronGolem g = new EntityIronGolem(world);
        g.setPosition(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
        hitter.setPosition(at.getX() + 3.5, at.getY() + 1, at.getZ() + 0.5);
        floor(world, at.add(2, 1, -1), at.add(2, 4, 1), (wall ? Blocks.STONE : Blocks.AIR).getDefaultState());
        if (far) {
            g.setHomePosAndDistance(at.west(40), 19);
        }
        g.ticksExisted = 50;
        g.setRevengeTarget(hitter);
        for (int i = 0; i < 3; i++) {
            g.getEntitySenses().clearSensingCache();
            g.targetTasks.onUpdateTasks();
        }
        GolemFight.on = true;
        floor(world, at.add(2, 1, -1), at.add(2, 4, 1), Blocks.AIR.getDefaultState());
        return g.getAttackTarget() == hitter;
    }

    private static int searchChance(EntityIronGolem golem, Class<?> target) {
        for (net.minecraft.entity.ai.EntityAITasks.EntityAITaskEntry e : golem.targetTasks.taskEntries) {
            if (e.action instanceof net.minecraft.entity.ai.EntityAINearestAttackableTarget
                    && net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(net.minecraft.entity.ai.EntityAINearestAttackableTarget.class,
                            (net.minecraft.entity.ai.EntityAINearestAttackableTarget<?>) e.action, "targetClass", "field_75307_b") == target) {
                return net.minecraftforge.fml.relauncher.ReflectionHelper.<Integer, net.minecraft.entity.ai.EntityAINearestAttackableTarget>getPrivateValue(
                        net.minecraft.entity.ai.EntityAINearestAttackableTarget.class, (net.minecraft.entity.ai.EntityAINearestAttackableTarget<?>) e.action,
                        "targetChance", "field_75308_c");
            }
        }
        return -1;
    }

    static void fights() {
        then(1, "play report: golems fight back (P185)", world -> {
            check("P185 applied", "applied".equals(Asm.state("P185")), Asm.state("P185"));
            EntityPlayerMP hitter = PoseTests.player((WorldServer) world, "Hitter");
            check("play report: a golem fights who hits it", fightsBack(world, hitter, true, false, false), "");
            check("play report: also outside its village's middle, which 1.12.2's does not",
                    fightsBack(world, hitter, true, true, false) && !fightsBack(world, hitter, false, true, false), "");
            check("play report: also with a wall between, which 1.12.2's does not",
                    fightsBack(world, hitter, true, false, true) && !fightsBack(world, hitter, false, false, true), "");
            EntityIronGolem g = new EntityIronGolem(world);
            Melee melee = new Melee(g);
            check("play report: the second between blows goes on between fights", melee.after(15) == 5 && melee.after(40) == 0, melee.after(15));
            GolemFight.on = false;
            check("play report: 1.12.2's stands still between fights", melee.after(40) == 20, "");
            GolemFight.on = true;

            g.setPosition(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
            g.targetTasks.addTask(5, new net.minecraft.entity.ai.EntityAINearestAttackableTarget<EntityCow>(g, EntityCow.class, 10, false, true, null));
            world.spawnEntity(g);
            check("play report: golems look for monsters as often as today's", searchChance(g, net.minecraft.entity.EntityLiving.class) == 2,
                    searchChance(g, net.minecraft.entity.EntityLiving.class));
            check("play report: a target task another mod gave a golem stays as it is", searchChance(g, EntityCow.class) == 10, searchChance(g, EntityCow.class));
            g.setDead();
        });
    }

    static void doors() {
        then(1, "play report: open doors on a path (P186)", world -> {
            check("P186 applied", "applied".equals(Asm.state("P186")), Asm.state("P186"));
            BlockPos door = at.add(0, 1, 0);
            floor(world, at.add(-1, 0, -1), at.add(1, 0, 1), Blocks.STONE.getDefaultState());
            net.minecraft.item.ItemDoor.placeDoor(world, door, EnumFacing.EAST, Blocks.OAK_DOOR, false);
            net.minecraft.pathfinding.WalkNodeProcessor nodes = new net.minecraft.pathfinding.WalkNodeProcessor();
            check("play report: a closed door is closed on a path", type(nodes, world, door) == PathNodeType.DOOR_WOOD_CLOSED
                    && type(nodes, world, door.up()) == PathNodeType.DOOR_WOOD_CLOSED, type(nodes, world, door.up()));
            world.setBlockState(door, world.getBlockState(door).withProperty(net.minecraft.block.BlockDoor.OPEN, true), 2);
            check("play report: both halves of an open door are open on a path", type(nodes, world, door) == PathNodeType.DOOR_OPEN
                    && type(nodes, world, door.up()) == PathNodeType.DOOR_OPEN, type(nodes, world, door.up()));
            DoorPath.on = false;
            check("play report: 1.12.2 took the upper half for closed", type(nodes, world, door.up()) == PathNodeType.DOOR_WOOD_CLOSED, "");
            DoorPath.on = true;
            floor(world, door, door.up(), Blocks.AIR.getDefaultState());
        });
        then(1, "play report: doors that open by hand (P187)", world -> {
            check("P187 applied", "applied".equals(Asm.state("P187")), Asm.state("P187"));
            BlockPos door = at.add(0, 1, 0);
            net.minecraft.pathfinding.WalkNodeProcessor nodes = new net.minecraft.pathfinding.WalkNodeProcessor();
            net.minecraft.entity.monster.EntityZombie zombie = new net.minecraft.entity.monster.EntityZombie(world);
            net.minecraft.entity.ai.EntityAIBreakDoor task = new net.minecraft.entity.ai.EntityAIBreakDoor(zombie);
            net.minecraft.block.Block[] doors = {Blocks.OAK_DOOR, TestBlocks.handDoor, Blocks.IRON_DOOR};
            for (int i = 0; i < 3; i++) {
                net.minecraft.item.ItemDoor.placeDoor(world, door, EnumFacing.EAST, doors[i], false);
                String name = String.valueOf(doors[i].getRegistryName());
                check("play report: " + name + (i < 2 ? " is one mobs open and break" : " stays shut to mobs"), (breakable(task, door.up()) == doors[i]) == (i < 2)
                        && type(nodes, world, door) == (i < 2 ? PathNodeType.DOOR_WOOD_CLOSED : PathNodeType.DOOR_IRON_CLOSED)
                        && DoorPath.opensByHand(world.getBlockState(door)) == (i < 2), type(nodes, world, door));
                if (i == 1) {
                    DoorPath.on = false;
                    check("play report: 1.12.2 took it for iron", breakable(task, door.up()) == null && type(nodes, world, door) == PathNodeType.DOOR_IRON_CLOSED, "");
                    DoorPath.on = true;
                }
                floor(world, door, door.up(), Blocks.AIR.getDefaultState());
            }
        });
    }

    /** @return the door a zombie's task would break here, or null */
    private static Object breakable(net.minecraft.entity.ai.EntityAIDoorInteract task, BlockPos at) {
        try {
            return net.minecraftforge.fml.relauncher.ReflectionHelper.findMethod(net.minecraft.entity.ai.EntityAIDoorInteract.class, "getBlockDoor",
                    "func_179506_a", BlockPos.class).invoke(task, at);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PathNodeType type(net.minecraft.pathfinding.WalkNodeProcessor nodes, World world, BlockPos at) {
        return nodes.getPathNodeType(world, at.getX(), at.getY(), at.getZ());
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
