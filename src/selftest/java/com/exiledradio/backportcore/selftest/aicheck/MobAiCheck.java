package com.exiledradio.backportcore.selftest.aicheck;

import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAILookAtVillager;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.monster.EntityHusk;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.monster.EntityZombieVillager;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemDoor;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.Village;
import net.minecraft.village.VillageDoorInfo;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Times how iron golems fight and whether zombies break doors, on a real flat-world server with or without the family's
 * mods (it uses vanilla classes only). {@code gradlew mobAiCheckJar reobfMobAiCheckJar -Pselftest=all} builds its jar;
 * {@code -Dbackportcore.aicheck=golem,retarget,doors,villagers,chance,cost} runs it, {@code -Dbackportcore.aicheck.n=50} sets the
 * trials per scenario. Writes {@code aicheck-raw.csv} and {@code aicheck-summary.txt} and stops the server.
 */
@Mod(modid = "backportcore_aicheck", name = "Backport Core mob AI check", version = "1", dependencies = "after:*", acceptableRemoteVersions = "*")
public final class MobAiCheck {

    private static final int SPACING = 40;
    private static final int Y = 4;

    private WorldServer world;
    private final Random rand = new Random(20261213L);
    private final Deque<Trial> queue = new ArrayDeque<>();
    private final Trial[] slots = new Trial[25];
    private final Map<String, Map<String, List<Integer>>> stats = new LinkedHashMap<>();
    private PrintWriter raw;
    private boolean village;
    private EntityPlayerMP anchor;
    private int tick;
    private long tickNanos;

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) throws Exception {
        String plan = System.getProperty("backportcore.aicheck");
        if (plan == null) {
            return;
        }
        int n = Integer.getInteger("backportcore.aicheck.n", 50);
        this.world = DimensionManager.getWorld(0);
        this.raw = new PrintWriter(Files.newBufferedWriter(Paths.get("aicheck-raw.csv"), StandardCharsets.UTF_8));
        this.world.setSpawnPoint(new BlockPos(0, Y, 0));
        this.world.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        this.world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        this.world.getGameRules().setOrCreateGameRule("doWeatherCycle", "false");
        this.world.getGameRules().setOrCreateGameRule("randomTickSpeed", "0");
        this.world.setWorldTime(18000L);
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                this.world.getChunkProvider().provideChunk(x, z);
            }
        }
        for (Entity e : new ArrayList<>(this.world.loadedEntityList)) {
            e.setDead();
        }
        // The spawn chunks may not stay loaded (Tricky Trials' noSpawnChunks): a spectator over the middle keeps the arenas
        // in its view distance, as a real player would.
        this.anchor = fake(new BlockPos(0, 120, 0));
        this.anchor.setGameType(GameType.SPECTATOR);
        this.world.getMinecraftServer().getPlayerList().getPlayers().add(this.anchor);
        this.world.getPlayerChunkMap().addPlayer(this.anchor);
        this.world.spawnEntity(this.anchor);
        for (String p : plan.split(",")) {
            if (p.equals("chance")) {
                chance();
            } else if (p.equals("retarget")) {
                for (int i = 0; i < n; i++) {
                    this.queue.add(new Retarget("retarget, zombies walking", true, false));
                    this.queue.add(new Retarget("retarget, zombies standing", false, false));
                    this.queue.add(new Retarget("retarget, zombies standing, one sealed below", false, true));
                }
            } else if (p.equals("golem") || p.startsWith("golem:")) {
                for (Hit h : p.equals("golem") ? Hit.values() : new Hit[]{Hit.valueOf(p.substring(6))}) {
                    for (int i = 0; i < n; i++) {
                        this.queue.add(new GolemHit(h));
                    }
                }
            } else if (p.equals("doors")) {
                doors();
            } else if (p.equals("villagers")) {
                villagers();
            } else if (p.equals("cost")) {
                cost();
            }
        }
        MinecraftForge.EVENT_BUS.register(this);
        System.out.println("[aicheck] " + this.queue.size() + " trials, plan " + plan + ", Core " + Loader.isModLoaded("backportcore"));
    }

    // --- The clock --------------------------------------------------------------------------------

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) throws Exception {
        if (event.phase == TickEvent.Phase.START) {
            for (int i = 0; i < this.slots.length; i++) {
                if (this.slots[i] == null && !this.queue.isEmpty()) {
                    Trial t = this.queue.peek();
                    // A golem takes the village within 64 blocks for its own: those trials keep apart, and to themselves.
                    if (t.village != this.village) {
                        if (busy()) {
                            break;
                        }
                        this.village = t.village;
                    }
                    if (t.village && (i % 5 % 2 != 0 || i / 5 % 2 != 0)) {
                        continue;
                    }
                    // Difficulty is the world's: wait until no trial of another one runs.
                    if (t.difficulty != this.world.getDifficulty()) {
                        if (busy()) {
                            break;
                        }
                        this.world.getMinecraftServer().setDifficultyForAllWorlds(t.difficulty);
                    }
                    this.queue.poll();
                    t.base = new BlockPos((i % 5 - 2) * SPACING, Y, (i / 5 - 2) * SPACING);
                    clear(t.base);
                    t.setup();
                    this.slots[i] = t;
                }
            }
            for (Trial t : this.slots) {
                if (t != null) {
                    for (EntityPlayerMP p : t.players) {
                        p.onUpdateEntity();
                    }
                    t.before(t.age);
                }
            }
            this.tickNanos -= System.nanoTime();
            return;
        }
        this.tickNanos += System.nanoTime();
        for (int i = 0; i < this.slots.length; i++) {
            Trial t = this.slots[i];
            if (t != null && t.after(t.age++)) {
                t.report();
                clear(t.base);
                this.slots[i] = null;
            }
        }
        if (++this.tick % 2000 == 0) {
            System.out.println("[aicheck] tick " + this.tick + ", left " + this.queue.size());
            this.raw.flush();
        }
        // The server catches up on the tick it thinks it lost: as many a second as it can instead of 20.
        Field clock = ReflectionHelper.findField(MinecraftServer.class, "currentTime", "field_175591_ab");
        clock.setLong(this.world.getMinecraftServer(), clock.getLong(this.world.getMinecraftServer()) - 50L);
        if (this.queue.isEmpty() && !busy()) {
            finish();
        }
    }

    private boolean busy() {
        for (Trial t : this.slots) {
            if (t != null) {
                return true;
            }
        }
        return false;
    }

    private void finish() throws Exception {
        MinecraftForge.EVENT_BUS.unregister(this);
        this.raw.close();
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Paths.get("aicheck-summary.txt"), StandardCharsets.UTF_8))) {
            for (Map.Entry<String, Map<String, List<Integer>>> s : this.stats.entrySet()) {
                out.println(s.getKey());
                for (Map.Entry<String, List<Integer>> c : s.getValue().entrySet()) {
                    List<Integer> v = new ArrayList<>();
                    double sum = 0;
                    for (int i : c.getValue()) {
                        if (i >= 0) {
                            v.add(i);
                            sum += i;
                        }
                    }
                    Collections.sort(v);
                    out.println(String.format("    %-20s %4d of %4d", c.getKey(), v.size(), c.getValue().size()) + (v.isEmpty() ? "" : String.format(
                            "  mean %6.1f  median %4d  p90 %4d  max %4d", sum / v.size(), v.get(v.size() / 2), v.get(v.size() * 9 / 10), v.get(v.size() - 1))));
                }
            }
            out.println("server tick mean us: " + this.tickNanos / 1000L / Math.max(1, this.tick) + " over " + this.tick);
            out.println("DONE");
        }
        System.out.println("[aicheck] DONE");
        FMLCommonHandler.instance().getMinecraftServerInstance().initiateShutdown();
    }

    private void clear(BlockPos base) {
        for (Entity e : new ArrayList<>(this.world.loadedEntityList)) {
            if (e != this.anchor && Math.abs(e.posX - base.getX()) <= SPACING / 2.0 && Math.abs(e.posZ - base.getZ()) <= SPACING / 2.0) {
                if (e instanceof EntityPlayerMP) {
                    this.world.removeEntityDangerously(e);
                } else {
                    e.setDead();
                }
            }
        }
        this.world.getVillageCollection().getVillageList().removeIf(v -> v.getCenter().distanceSq(base) < 400);
        for (BlockPos p : BlockPos.getAllInBox(base.add(-16, -4, -16), base.add(16, 6, 16))) {
            IBlockState want = p.getY() >= Y ? Blocks.AIR.getDefaultState() : p.getY() == 0 ? Blocks.BEDROCK.getDefaultState()
                    : p.getY() == Y - 1 ? Blocks.GRASS.getDefaultState() : Blocks.DIRT.getDefaultState();
            if (this.world.getBlockState(p) != want) {
                this.world.setBlockState(p, want, 2);
            }
        }
    }

    private abstract class Trial {
        final String name;
        EnumDifficulty difficulty = EnumDifficulty.HARD;
        boolean village;
        BlockPos base;
        int age;
        final List<EntityPlayerMP> players = new ArrayList<>();
        final Map<String, Integer> result = new LinkedHashMap<>();

        Trial(String name) {
            this.name = name;
        }

        abstract void setup();

        void before(int t) {
        }

        /** @return true once over */
        abstract boolean after(int t);

        void report() {
            StringBuilder line = new StringBuilder(this.name);
            for (Map.Entry<String, Integer> e : this.result.entrySet()) {
                line.append(';').append(e.getKey()).append('=').append(e.getValue());
                add(this.name, column(e.getKey()), e.getValue());
            }
            raw.println(line);
        }

        String column(String key) {
            return key;
        }

        void mark(String what, int t) {
            if (this.result.getOrDefault(what, -1) < 0) {
                this.result.put(what, t);
            }
        }

        void set(int x, int y, int z, Block block) {
            world.setBlockState(this.base.add(x, y, z), block.getDefaultState(), 2);
        }

        <T extends EntityLiving> T spawn(T mob, double x, double y, double z) {
            mob.setLocationAndAngles(this.base.getX() + x, this.base.getY() + y, this.base.getZ() + z, rand.nextFloat() * 360.0F, 0.0F);
            mob.enablePersistence();
            world.spawnEntity(mob);
            return mob;
        }

        EntityPlayerMP player(double x, double y, double z) {
            EntityPlayerMP p = fake(this.base);
            p.interactionManager.setGameType(GameType.SURVIVAL);
            p.setPosition(this.base.getX() + x, this.base.getY() + y, this.base.getZ() + z);
            p.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            world.spawnEntity(p);
            this.players.add(p);
            return p;
        }
    }

    /** A player with a connection that goes nowhere; the same place gives the same player (its UUID). */
    private EntityPlayerMP fake(BlockPos at) {
        EntityPlayerMP p = new EntityPlayerMP(this.world.getMinecraftServer(), this.world, new GameProfile(
                UUID.nameUUIDFromBytes(("aicheck" + at).getBytes(StandardCharsets.UTF_8)), "AiCheck"), new PlayerInteractionManager(this.world));
        NetworkManager manager = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(manager);
        p.connection = new NetHandlerPlayServer(this.world.getMinecraftServer(), manager, p);
        p.setPosition(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return p;
    }

    private void add(String name, String column, int value) {
        this.stats.computeIfAbsent(name, k -> new LinkedHashMap<>()).computeIfAbsent(column, k -> new ArrayList<>()).add(value);
    }

    // --- Golems hit by a player -------------------------------------------------------------------

    private enum Hit {
        IDLE, WANDERING, REACH_EDGE, VILLAGE_CENTER, VILLAGE_EDGE, VILLAGE_OUTSIDE, FLOWER, FIGHTING, AFTER_KILL, KILL_TICK, LATE_AFTER_KILL,
        CREATIVE_HIT_THEN_SURVIVAL, OUT_OF_CREATIVE, RESPAWNED, SLABS, STAIRS, WATER_1, WATER_3, DOORWAY, ON_PILLAR, PLAYER_MADE, CREATIVE
    }

    private final class GolemHit extends Trial {
        final Hit how;
        EntityIronGolem golem;
        EntityPlayerMP player;
        EntityZombie zombie;
        int hitAt;
        int killed = -1;

        GolemHit(Hit how) {
            super("golem " + how);
            this.how = how;
            this.village = how == Hit.VILLAGE_CENTER || how == Hit.VILLAGE_EDGE || how == Hit.VILLAGE_OUTSIDE;
        }

        @Override
        void setup() {
            this.hitAt = 40 + rand.nextInt(30);
            double x = 0.5;
            double y = 0.0;
            switch (this.how) {
                case VILLAGE_CENTER: case VILLAGE_EDGE: case VILLAGE_OUTSIDE: {
                    // One door, 15 blocks west: 1.12.2 makes the radius 32 at least, and golems keep to 0.6 of it (19).
                    BlockPos door = this.base.add(-15, 0, 0);
                    ItemDoor.placeDoor(world, door, EnumFacing.EAST, Blocks.OAK_DOOR, false);
                    Village v = new Village(world);
                    v.addVillageDoorInfo(new VillageDoorInfo(door, 1, 0, (int) world.getTotalWorldTime()));
                    world.getVillageCollection().getVillageList().add(v);
                    x += this.how == Hit.VILLAGE_CENTER ? -8 : this.how == Hit.VILLAGE_EDGE ? 3 : 10;
                    break;
                }
                case SLABS:
                    for (BlockPos p : BlockPos.getAllInBox(-6, 0, -6, 6, 0, 6)) {
                        if ((p.getX() + p.getZ() & 1) == 0) {
                            set(p.getX(), 0, p.getZ(), Blocks.STONE_SLAB);
                        }
                    }
                    y = 0.5;
                    break;
                case STAIRS:
                    for (int i = 0; i < 4; i++) {
                        for (int z = -4; z <= 4; z++) {
                            for (int k = 0; k < i; k++) {
                                set(i + 1, k, z, Blocks.STONE);
                            }
                            world.setBlockState(this.base.add(i + 1, i, z), Blocks.STONE_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.EAST), 2);
                            for (int far = 5; far < 10 && i == 3; far++) {
                                set(far, 3, z, Blocks.STONE);
                            }
                        }
                    }
                    x = -0.5;
                    break;
                case WATER_1: case WATER_3: {
                    int deep = this.how == Hit.WATER_1 ? 1 : 3;
                    for (BlockPos p : BlockPos.getAllInBox(-8, -deep, -8, 8, -1, 8)) {
                        set(p.getX(), p.getY(), p.getZ(), Blocks.WATER);
                    }
                    y = -deep;
                    break;
                }
                case DOORWAY:
                    // The player in a house's doorway, the golem outside: the wall over the door is between their eyes.
                    for (BlockPos p : BlockPos.getAllInBox(2, 0, -2, 6, 3, 2)) {
                        boolean wall = p.getX() == 2 || p.getX() == 6 || p.getY() == 3 || p.getY() == 2 || Math.abs(p.getZ()) == 2;
                        if (wall && !(p.getX() == 2 && p.getZ() == 0 && p.getY() < 2)) {
                            set(p.getX(), p.getY(), p.getZ(), Blocks.PLANKS);
                        }
                    }
                    break;
                default:
            }
            this.golem = new EntityIronGolem(world);
            this.golem.setPlayerCreated(this.how == Hit.PLAYER_MADE);
            spawn(this.golem, x, y, 0.5);
            if (this.how != Hit.WANDERING && this.how != Hit.FLOWER) {
                // Stands where it was put until the hit: each trial is the case it says.
                this.golem.tasks.taskEntries.removeIf(e -> e.priority == 3 || e.priority == 4 || e.priority == 6);
            }
            if (this.how == Hit.FLOWER) {
                spawn(new EntityVillager(world), -3.5, 0, 0.5).setNoAI(true);
            }
            if (this.how == Hit.FIGHTING || this.how == Hit.AFTER_KILL || this.how == Hit.KILL_TICK || this.how == Hit.LATE_AFTER_KILL) {
                this.zombie = spawn(new EntityZombie(world), -3.5, 0, 0.5);
                this.zombie.setChild(false);
                this.zombie.setNoAI(true);
                if (this.how == Hit.FIGHTING) {
                    this.zombie.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(1000.0D);
                    this.zombie.setHealth(1000.0F);
                    this.hitAt += 100;
                } else {
                    this.zombie.setHealth(1.0F);
                    this.hitAt = Integer.MAX_VALUE;
                }
            }
            if (this.how == Hit.CREATIVE_HIT_THEN_SURVIVAL || this.how == Hit.OUT_OF_CREATIVE || this.how == Hit.CREATIVE) {
                place().setGameType(GameType.CREATIVE);
            } else if (this.how == Hit.RESPAWNED) {
                this.hitAt = 120 + rand.nextInt(20);
            }
            for (String c : new String[]{"hit", "revenge", "target", "path", "swing", "lostTarget"}) {
                this.result.put(c, -1);
            }
        }

        /** Puts the player beside the golem, in reach of a hit. */
        private EntityPlayerMP place() {
            double bx = this.golem.posX - this.base.getX();
            double by = this.golem.posY - this.base.getY();
            double bz = this.golem.posZ - this.base.getZ();
            double d = this.how == Hit.REACH_EDGE ? 3.5 + rand.nextDouble() * 0.2 : 1.6 + rand.nextDouble() * 2.0;
            double a = rand.nextDouble() * Math.PI * 2.0;
            if (this.how == Hit.VILLAGE_EDGE || this.how == Hit.VILLAGE_OUTSIDE) {
                a = (rand.nextDouble() - 0.5) * 2.0;
            }
            if (this.how == Hit.DOORWAY || this.how == Hit.STAIRS || this.how == Hit.ON_PILLAR) {
                a = 0.0;
                d = this.how == Hit.DOORWAY ? 2.2 + rand.nextDouble() * 1.6 : this.how == Hit.STAIRS ? 3.5 : 2.5;
                bz = 0.5;
            }
            double px = bx + Math.cos(a) * d;
            double pz = bz + Math.sin(a) * d;
            if (this.how == Hit.ON_PILLAR) {
                for (int h = 0; h < 3; h++) {
                    world.setBlockState(new BlockPos(this.base.getX() + px, Y + h, this.base.getZ() + pz), Blocks.STONE.getDefaultState(), 2);
                }
                by = 3.0;
            } else if (this.how == Hit.STAIRS) {
                by = 3.0;
            } else if (this.how == Hit.SLABS) {
                by = 0.5;
            }
            if (this.player != null) {
                this.players.clear();
                world.removeEntityDangerously(this.player);
            }
            this.player = player(px, by, pz);
            // Outlives the golem's hit: a death would calm the golem in the same tick.
            this.player.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(1000.0D);
            this.player.setHealth(1000.0F);
            return this.player;
        }

        private void hit() {
            float before = this.golem.getHealth();
            this.player.attackTargetEntityWithCurrentItem(this.golem);
            if (this.golem.getHealth() < before) {
                mark("hit", 0);
            }
        }

        @Override
        void before(int t) {
            if (this.how == Hit.FLOWER && t == this.hitAt - 10) {
                offerFlower(this.golem);
            }
            if (this.how == Hit.RESPAWNED) {
                if (t == 40) {
                    place();
                    this.player.attackTargetEntityWithCurrentItem(this.golem);
                } else if (t == 70) {
                    this.player.hurtResistantTime = 0;
                    ReflectionHelper.setPrivateValue(EntityPlayerMP.class, this.player, 0, "respawnInvulnerabilityTicks", "field_147101_bU");
                    this.player.attackEntityFrom(DamageSource.causeMobDamage(this.golem), 10000.0F);
                } else if (t == 90) {
                    this.players.clear();
                    world.removeEntityDangerously(this.player);
                    this.player = null;
                }
            }
            if (t == this.hitAt - 12 && this.how == Hit.CREATIVE_HIT_THEN_SURVIVAL) {
                this.player.attackTargetEntityWithCurrentItem(this.golem);
            }
            if (t == this.hitAt) {
                if (this.how == Hit.CREATIVE_HIT_THEN_SURVIVAL || this.how == Hit.OUT_OF_CREATIVE) {
                    this.player.setGameType(GameType.SURVIVAL);
                    this.golem.hurtResistantTime = 0;
                } else if (this.how != Hit.CREATIVE) {
                    place();
                }
                hit();
            }
        }

        @Override
        boolean after(int t) {
            if (Boolean.getBoolean("backportcore.aicheck.trace") && t >= this.hitAt && t - this.hitAt < 30) {
                System.out.println("[aicheck] " + this.name + " " + this.base + " +" + (t - this.hitAt) + " golem " + this.golem.getPositionVector() + " player "
                        + this.player.getPositionVector() + " hp " + this.player.getHealth() + " dead " + this.player.isDead + " target "
                        + (this.golem.getAttackTarget() == null ? "none" : this.golem.getAttackTarget().getName()) + " swing " + this.golem.isSwingInProgress
                        + " d " + this.golem.getDistance(this.player) + " running " + running(this.golem));
            }
            if (this.zombie != null && this.killed < 0 && this.zombie.getHealth() <= 0.0F) {
                this.killed = t;
                if (this.how != Hit.FIGHTING) {
                    this.hitAt = this.how == Hit.KILL_TICK ? t + 1 : this.how == Hit.AFTER_KILL ? t + 2 + rand.nextInt(20) : t + 100 + rand.nextInt(40);
                }
            }
            if (t >= this.hitAt) {
                int d = t - this.hitAt;
                if (this.golem.getRevengeTarget() == this.player) {
                    mark("revenge", d);
                }
                boolean at = this.golem.getAttackTarget() == this.player;
                if (at) {
                    mark("target", d);
                    if (this.golem.getNavigator().getPath() != null) {
                        mark("path", d);
                    }
                } else if (this.result.get("target") >= 0) {
                    mark("lostTarget", d);
                }
                if (this.golem.isSwingInProgress && at) {
                    mark("swing", d);
                }
            }
            this.golem.isSwingInProgress = false;
            return this.result.get("swing") >= 0 || t - (long) this.hitAt > 200 || t > 1500;
        }
    }

    /** With {@code -Dbackportcore.aicheck.trace=true}: who takes a golem's target away. */
    @SubscribeEvent
    public void onTarget(net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent event) {
        if (Boolean.getBoolean("backportcore.aicheck.trace") && event.getTarget() == null && event.getEntity() instanceof EntityIronGolem
                && ((EntityIronGolem) event.getEntity()).getRevengeTarget() != null && this.traces++ < 12) {
            new Throwable("[aicheck] target taken").printStackTrace();
        }
    }

    private int traces;

    private static String running(EntityIronGolem golem) {
        StringBuilder sb = new StringBuilder();
        for (EntityAITasks.EntityAITaskEntry e : golem.targetTasks.taskEntries) {
            sb.append(e.using ? e.action.getClass().getSimpleName() + " " : "");
        }
        sb.append("| ");
        for (EntityAITasks.EntityAITaskEntry e : golem.tasks.taskEntries) {
            sb.append(e.using ? e.action.getClass().getSimpleName() + " " : "");
        }
        return sb.toString();
    }

    /** Starts 1.12.2's flower offer (by day, a 1 in 8000 chance a pass) as its task list would. */
    private static void offerFlower(EntityIronGolem golem) {
        for (EntityAITasks.EntityAITaskEntry e : golem.tasks.taskEntries) {
            if (e.action instanceof EntityAILookAtVillager && !e.using) {
                Entity v = golem.world.findNearestEntityWithinAABB(EntityVillager.class, golem.getEntityBoundingBox().grow(16), (Entity) golem);
                for (Field f : EntityAILookAtVillager.class.getDeclaredFields()) {
                    if (f.getType() == EntityVillager.class) {
                        f.setAccessible(true);
                        try {
                            f.set(e.action, v);
                        } catch (IllegalAccessException x) {
                            throw new IllegalStateException(x);
                        }
                    }
                }
                for (EntityAITasks.EntityAITaskEntry o : golem.tasks.taskEntries) {
                    if (o.using) {
                        o.using = false;
                        o.action.resetTask();
                    }
                }
                Set<EntityAITasks.EntityAITaskEntry> running = ReflectionHelper.getPrivateValue(EntityAITasks.class, golem.tasks, "executingTaskEntries", "field_75780_b");
                running.clear();
                e.using = true;
                e.action.startExecuting();
                running.add(e);
            }
        }
    }

    // --- Golems between kills ---------------------------------------------------------------------

    private final class Retarget extends Trial {
        final boolean walking;
        final boolean sealed;
        final List<EntityZombie> zombies = new ArrayList<>();
        EntityZombie below;
        EntityIronGolem golem;
        int kill = -1;
        int alive;

        Retarget(String name, boolean walking, boolean sealed) {
            super(name);
            this.walking = walking;
            this.sealed = sealed;
        }

        @Override
        void setup() {
            this.golem = spawn(new EntityIronGolem(world), 0.5, 0, 0.5);
            int n = 8;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2.0 * i / n + rand.nextDouble() * 0.4;
                double d = 4.0 + rand.nextDouble() * 7.0;
                EntityZombie z = spawn(new EntityZombie(world), 0.5 + Math.cos(a) * d, 0, 0.5 + Math.sin(a) * d);
                z.setChild(false);
                z.setHealth(1.0F);
                z.setNoAI(!this.walking);
                this.zombies.add(z);
            }
            if (this.sealed) {
                world.setBlockToAir(this.base.down(3));
                world.setBlockToAir(this.base.down(2));
                this.below = spawn(new EntityZombie(world), 0.5, -3, 0.5);
                this.below.setChild(false);
                this.below.setNoAI(true);
            }
            this.alive = n;
            for (String c : new String[]{"firstTarget", "firstSwing", "allDead"}) {
                this.result.put(c, -1);
            }
        }

        @Override
        boolean after(int t) {
            EntityLivingBase target = this.golem.getAttackTarget();
            boolean swung = this.golem.isSwingInProgress;
            this.golem.isSwingInProgress = false;
            boolean has = target != null && target.getHealth() > 0.0F && target != this.below;
            if (has) {
                mark("firstTarget", t);
            }
            if (swung) {
                mark("firstSwing", t);
            }
            int left = 0;
            for (EntityZombie z : this.zombies) {
                if (z.getHealth() > 0.0F) {
                    left++;
                }
            }
            if (this.kill >= 0 && left > 0) {
                if (has) {
                    mark("next#" + this.alive, t - this.kill);
                }
                if (swung) {
                    mark("swing#" + this.alive, t - this.kill);
                }
            }
            if (left < this.alive) {
                this.alive = left;
                this.kill = t;
            }
            if (left == 0) {
                mark("allDead", t);
            }
            return left == 0 || t > 1500;
        }

        @Override
        String column(String k) {
            return k.startsWith("next#") ? "kill to next target" : k.startsWith("swing#") ? "kill to next swing" : k;
        }
    }

    // --- Zombies and doors ------------------------------------------------------------------------

    private void doors() {
        List<BlockDoor> doors = new ArrayList<>();
        for (Block b : ForgeRegistries.BLOCKS) {
            if (b instanceof BlockDoor) {
                doors.add((BlockDoor) b);
            }
        }
        for (EnumDifficulty d : new EnumDifficulty[]{EnumDifficulty.EASY, EnumDifficulty.NORMAL, EnumDifficulty.HARD}) {
            for (BlockDoor b : doors) {
                if (d != EnumDifficulty.HARD && b != Blocks.OAK_DOOR && !b.getRegistryName().getPath().equals("copper_door")) {
                    continue;
                }
                for (int i = 0; i < 8; i++) {
                    Material m = b.getDefaultState().getMaterial();
                    this.queue.add(new DoorTrial("doors " + d + " " + b.getRegistryName() + " (" + (m == Material.WOOD ? "wood" : m == Material.IRON ? "iron" : "other")
                            + "), villager inside", d, b, i, false, "zombie", "villager", true));
                }
            }
            for (String kind : new String[]{"husk", "zombie_villager", "baby"}) {
                for (int i = 0; i < 8; i++) {
                    this.queue.add(new DoorTrial("doors " + d + " oak, " + kind, d, Blocks.OAK_DOOR, i, false, kind, "villager", true));
                }
            }
            for (int i = 0; i < 16; i++) {
                this.queue.add(new DoorTrial("doors " + d + " oak, player inside, seen", d, Blocks.OAK_DOOR, i, false, "zombie", "player", true));
                this.queue.add(new DoorTrial("doors " + d + " oak, cannot break", d, Blocks.OAK_DOOR, i, false, "zombie", "villager", false));
                this.queue.add(new DoorTrial("doors " + d + " oak, cannot break, door open", d, Blocks.OAK_DOOR, i, true, "zombie", "villager", false));
                this.queue.add(new DoorTrial("doors " + d + " oak, breaker, door open", d, Blocks.OAK_DOOR, i, true, "zombie", "villager", true));
            }
        }
    }

    /** Whether a villager sent into a closed room opens its door: wood and copper, not iron. */
    private void villagers() {
        for (Block b : ForgeRegistries.BLOCKS) {
            if (b instanceof BlockDoor) {
                for (int i = 0; i < 8; i++) {
                    this.queue.add(new VillagerTrial("villager through " + b.getRegistryName(), (BlockDoor) b, i));
                }
            }
        }
    }

    private final class VillagerTrial extends Trial {
        final BlockDoor door;
        final int way;
        EntityVillager villager;

        VillagerTrial(String name, BlockDoor door, int way) {
            super(name);
            this.difficulty = EnumDifficulty.NORMAL;
            this.door = door;
            this.way = way;
        }

        @Override
        void setup() {
            room(this.base, this.door, this.way);
            this.villager = spawn(new EntityVillager(world), 6.5, 0, 0.5);
            // Only the task that opens doors: strolls and the walk home would lead it away.
            this.villager.tasks.taskEntries.removeIf(e -> !e.action.getClass().getSimpleName().contains("Door") || e.action.getClass().getSimpleName().contains("Restrict"));
            this.result.put("inside", -1);
        }

        @Override
        boolean after(int t) {
            if (this.villager.getNavigator().noPath()) {
                this.villager.getNavigator().tryMoveToXYZ(this.base.getX() + 0.5, this.base.getY(), this.base.getZ() + 0.5, 0.6);
            }
            if (Math.abs(this.villager.posX - this.base.getX() - 0.5) < 1.5 && Math.abs(this.villager.posZ - this.base.getZ() - 0.5) < 1.5) {
                mark("inside", t);
                return true;
            }
            return t > 400;
        }
    }

    /** A closed 3 x 3 room with its doorway toward +x; the leaf at the near or far edge, hinged left or right. */
    private void room(BlockPos base, BlockDoor door, int way) {
        for (BlockPos p : BlockPos.getAllInBox(-2, 0, -2, 2, 3, 2)) {
            if (Math.abs(p.getX()) == 2 || Math.abs(p.getZ()) == 2 || p.getY() == 3 || p.getY() == 2) {
                this.world.setBlockState(base.add(p), Blocks.COBBLESTONE.getDefaultState(), 2);
            }
        }
        BlockPos at = base.add(2, 0, 0);
        this.world.setBlockToAir(at);
        this.world.setBlockToAir(at.up());
        ItemDoor.placeDoor(this.world, at, (way & 1) == 0 ? EnumFacing.EAST : EnumFacing.WEST, door, (way & 2) != 0);
    }

    private final class DoorTrial extends Trial {
        final BlockDoor door;
        final int way;
        final boolean open;
        final String kind;
        final String target;
        final boolean breaks;
        EntityZombie zombie;
        EntityLivingBase inside;

        DoorTrial(String name, EnumDifficulty d, BlockDoor door, int way, boolean open, String kind, String target, boolean breaks) {
            super(name);
            this.difficulty = d;
            this.door = door;
            this.way = way;
            this.open = open;
            this.kind = kind;
            this.target = target;
            this.breaks = breaks;
        }

        @Override
        void setup() {
            room(this.base, this.door, this.way);
            BlockPos at = this.base.add(2, 0, 0);
            if (this.open) {
                world.setBlockState(at, world.getBlockState(at).withProperty(BlockDoor.OPEN, true), 2);
            }
            if (this.target.equals("player")) {
                // A gap at eye height beside the door, so the zombie sees the player.
                world.setBlockToAir(this.base.add(2, 1, 1));
                EntityPlayerMP p = player(-0.5, 0, 0.5);
                p.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(1000.0D);
                p.setHealth(1000.0F);
                this.inside = p;
            } else {
                EntityVillager v = spawn(new EntityVillager(world), -0.5, 0, 0.5);
                v.setNoAI(true);
                v.getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(1000.0D);
                v.setHealth(1000.0F);
                this.inside = v;
            }
            EntityZombie z = this.kind.equals("husk") ? new EntityHusk(world) : this.kind.equals("zombie_villager") ? new EntityZombieVillager(world) : new EntityZombie(world);
            z.setChild(this.kind.equals("baby"));
            z.setBreakDoorsAItask(this.breaks);
            this.zombie = spawn(z, 6.5, 0, 0.5);
            this.result.put("broken", -1);
            this.result.put("inside", -1);
            this.result.put("openedByMob", -1);
        }

        @Override
        boolean after(int t) {
            IBlockState s = world.getBlockState(this.base.add(2, 0, 0));
            if (s.getBlock() != this.door) {
                mark("broken", t);
            } else if (!this.open && s.getValue(BlockDoor.OPEN)) {
                mark("openedByMob", t);
            }
            if (Math.abs(this.zombie.posX - this.base.getX() - 0.5) < 1.5 && Math.abs(this.zombie.posZ - this.base.getZ() - 0.5) < 1.5 || this.kind.equals("baby") && this.inside.getHealth() < this.inside.getMaxHealth()) {
                mark("inside", t);
                return true;
            }
            return t > 700;
        }
    }

    /** What idle mobs' target search costs a tick: 200 of them on 80 x 80 blocks, at chances of 1 in 10, 3 and 2. */
    private void cost() {
        for (Class<? extends EntityLiving> kind : java.util.Arrays.<Class<? extends EntityLiving>>asList(EntityIronGolem.class, EntityZombie.class)) {
            List<EntityLiving> mobs = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                EntityLiving mob = kind == EntityZombie.class ? new EntityZombie(this.world) : new EntityIronGolem(this.world);
                mob.setPosition(this.rand.nextInt(80) - 39.5, Y, this.rand.nextInt(80) - 39.5);
                mob.enablePersistence();
                this.world.spawnEntity(mob);
                mobs.add(mob);
            }
            for (int round = 0; round < 4; round++) {
                for (int chance : new int[]{10, 3, 2}) {
                    for (EntityLiving mob : mobs) {
                        for (EntityAITasks.EntityAITaskEntry e : mob.targetTasks.taskEntries) {
                            if (e.action instanceof net.minecraft.entity.ai.EntityAINearestAttackableTarget) {
                                ReflectionHelper.setPrivateValue(net.minecraft.entity.ai.EntityAINearestAttackableTarget.class,
                                        (net.minecraft.entity.ai.EntityAINearestAttackableTarget) e.action, chance, "targetChance", "field_75308_c");
                            }
                        }
                    }
                    long nanos = System.nanoTime();
                    for (int t = 0; t < 600; t++) {
                        for (EntityLiving mob : mobs) {
                            mob.ticksExisted++;
                            mob.targetTasks.onUpdateTasks();
                        }
                    }
                    nanos = System.nanoTime() - nanos;
                    if (round > 0) {
                        add("cost, 200 " + kind.getSimpleName(), "1 in " + chance + ", us a tick", (int) (nanos / 600000L));
                    }
                }
            }
            for (EntityLiving mob : mobs) {
                mob.setDead();
            }
            this.world.loadedEntityList.removeAll(mobs);
            for (EntityLiving mob : mobs) {
                this.world.getChunk(mob.chunkCoordX, mob.chunkCoordZ).removeEntity(mob);
            }
        }
    }

    /** How many zombies may break doors when they spawn at the hardest local difficulty, and in a young world. */
    private void chance() {
        for (EnumDifficulty d : new EnumDifficulty[]{EnumDifficulty.NORMAL, EnumDifficulty.HARD}) {
            for (long days : new long[]{3, 100}) {
                DifficultyInstance here = new DifficultyInstance(d, days * 24000L, days > 50 ? 3600000L : 0L, 1.0F);
                int n = 5000;
                int yes = 0;
                for (int i = 0; i < n; i++) {
                    EntityZombie z = new EntityZombie(this.world);
                    z.setPosition(0.5, Y, 0.5);
                    z.onInitialSpawn(here, null);
                    if (z.isBreakDoorsTaskSet()) {
                        yes++;
                    }
                }
                for (Entity e : new ArrayList<>(this.world.loadedEntityList)) {
                    e.setDead();
                }
                add("chance " + d + " day " + days + ", local difficulty " + here.getAdditionalDifficulty(), "may break of " + n, yes);
            }
        }
    }
}
