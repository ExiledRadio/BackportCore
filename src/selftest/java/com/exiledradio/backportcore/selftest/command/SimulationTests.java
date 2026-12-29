package com.exiledradio.backportcore.selftest.command;


import com.exiledradio.backportcore.selftest.entity.PoseTests;
import com.exiledradio.backportcore.simulation.SimulationDistance;

import net.minecraft.block.BlockButton;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.util.ArrayList;
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * 1.18's Simulation Distance (patch P46, {@code SimulationDistance}) on the test server, which has no players: only
 * the spawn chunks (and chunks a mod keeps loaded) tick while a distance is set. A pig, a burning furnace and a pressed
 * button (a scheduled tick) at the spawn and the same far away; the distance's square edges with a stand-in player;
 * natural spawning; server.properties. The distance is 0 again after the last step.
 */
public final class SimulationTests {

    private static final int FAR = 3000;
    private static EntityPig nearPig;
    private static EntityPig farPig;
    private static int nearTicks;
    private static int farTicks;
    private static BlockPos nearFurnace;
    private static BlockPos farFurnace;
    private static BlockPos nearButton;
    private static BlockPos farButton;
    private static final int CROWD = 100_000;
    private static BlockPos nearWater;
    private static BlockPos farWater;
    private static BlockPos crowdButton;
    private static BlockPos waitButton;
    private static int crowdStart;
    private static FakePlayer simPlayer;
    private static long heldReleased;
    /** Random ticks: a player 6,000 blocks east of the spawn, cacti 6 and 10 chunks further east. */
    private static final int RANDOM_FAR = 6000;
    private static net.minecraft.entity.player.EntityPlayerMP tickPlayer;
    private static int tickPlayerChunkX;
    private static int tickPlayerChunkZ;
    private static BlockPos cactus6;
    private static BlockPos cactus10;
    private static String tickSpeed;
    private static int fartherStart;

    private SimulationTests() {
    }

    private static boolean savingWas;

    public static void schedule() {
        then(1, "simulation distance: set up", world -> {
            // The far chunks have no player: 1.12.2's autosave (every 900 ticks) queues every such chunk to unload,
            // which took the far button, water and waiting ticks away when it fell inside a test. No saving until the end.
            savingWas = world.disableLevelSaving;
            world.disableLevelSaving = true;
            world.resetUpdateEntityTick();
            BlockPos spawn = world.getTopSolidOrLiquidBlock(world.getSpawnPoint()).up(6);
            BlockPos far = new BlockPos(spawn.getX() + FAR, spawn.getY(), spawn.getZ());
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    world.getChunk((far.getX() >> 4) + dx, (far.getZ() >> 4) + dz);
                }
            }
            check("simulation: the far place is not a spawn chunk", !world.isSpawnChunk(far.getX() >> 4, far.getZ() >> 4), far);
            nearPig = pig(world, spawn);
            farPig = pig(world, far);
            nearFurnace = spawn.up(3);
            farFurnace = far.up(3);
            nearButton = spawn.up(5);
            farButton = far.up(5);
            for (BlockPos p : new BlockPos[] {nearFurnace, farFurnace, nearButton.down(), farButton.down()}) {
                world.setBlockState(p, p.equals(nearFurnace) || p.equals(farFurnace) ? Blocks.FURNACE.getDefaultState()
                        : Blocks.STONE.getDefaultState(), 2);
            }
            ((TileEntityFurnace) world.getTileEntity(nearFurnace)).setField(0, 1000);
            ((TileEntityFurnace) world.getTileEntity(farFurnace)).setField(0, 1000);
            SimulationDistance.set(3);
            press(world, nearButton);
            press(world, farButton);
            record();
        });
        then(30, "simulation distance 3: only the spawn chunks tick", world -> {
            try {
                world.resetUpdateEntityTick();
                check("simulation: the pig at the spawn ticks", nearPig.ticksExisted > nearTicks, nearPig.ticksExisted - nearTicks);
                check("simulation: the far pig holds still", farPig.ticksExisted == farTicks, farPig.ticksExisted - farTicks);
                check("simulation: the furnace at the spawn burns", burn(world, nearFurnace) < 1000, burn(world, nearFurnace));
                check("simulation: the far furnace holds", burn(world, farFurnace) == 1000, burn(world, farFurnace));
                check("simulation: the button at the spawn pops out (its scheduled tick ran)", !pressed(world, nearButton), "");
                check("simulation: the far button stays in (its scheduled tick waits)", pressed(world, farButton), SimulationDistance.deferredTicks());
                check("simulation: counters (entities, block entities, scheduled ticks)", SimulationDistance.skippedEntities() > 0
                        && SimulationDistance.skippedTiles() > 0 && SimulationDistance.deferredTicks() > 0,
                        SimulationDistance.skippedEntities() + "/" + SimulationDistance.skippedTiles() + "/" + SimulationDistance.deferredTicks());
            } finally {
                SimulationDistance.set(0);
            }
            record();
        });
        then(30, "simulation distance off: everything loaded ticks again", world -> {
            world.resetUpdateEntityTick();
            check("simulation off: the far pig ticks", farPig.ticksExisted > farTicks, farPig.ticksExisted - farTicks);
            check("simulation off: the far furnace burns", burn(world, farFurnace) < 1000, burn(world, farFurnace));
            check("simulation off: the far button pops out", !pressed(world, farButton), "");
            farPig.setDead();
            nearPig.setDead();
        });
        then(1, "simulation distance: water, saves and a crowd of waiting ticks (set up)", world -> {
            BlockPos spawn = world.getTopSolidOrLiquidBlock(world.getSpawnPoint()).up(14);
            BlockPos far = new BlockPos(spawn.getX() + FAR, spawn.getY(), spawn.getZ());
            nearWater = spawn;
            farWater = far;
            for (BlockPos w : new BlockPos[] {nearWater, farWater}) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        world.setBlockState(w.add(dx, -1, dz), Blocks.STONE.getDefaultState(), 2);
                        world.setBlockToAir(w.add(dx, 0, dz));
                    }
                }
            }
            SimulationDistance.set(3);
            for (BlockPos w : new BlockPos[] {nearWater, farWater}) {
                world.setBlockState(w, Blocks.FLOWING_WATER.getDefaultState(), 3);
            }
            // A crowd: 100,000 ticks waiting out of range (more than the 65,536 1.12.2 takes in one tick), over air.
            crowdStart = SimulationDistance.deferredTicks();
            int n = 0;
            for (int x = 0; x < 64 && n < CROWD; x++) {
                for (int z = 0; z < 64 && n < CROWD; z++) {
                    for (int y = 100; y < 125 && n < CROWD; y++, n++) {
                        world.scheduleUpdate(new BlockPos(far.getX() - 32 + x, y + 60, far.getZ() - 32 + z), Blocks.STONE_BUTTON, 1);
                    }
                }
            }
            crowdButton = spawn.up(4);
            world.setBlockState(crowdButton.down(), Blocks.STONE.getDefaultState(), 2);
            press(world, crowdButton);
            waitButton = far.add(6, 4, 0);
            world.setBlockState(waitButton.down(), Blocks.STONE.getDefaultState(), 2);
            press(world, waitButton);
        });
        then(30, "simulation distance 3: water and the crowd", world -> {
            check("water: at the spawn it flows", world.getBlockState(nearWater.east()).getMaterial() == net.minecraft.block.material.Material.WATER, "");
            check("water: far away it waits", world.getBlockState(farWater.east()).getMaterial() != net.minecraft.block.material.Material.WATER, "");
            check("crowd: 100,000 waiting far ticks don't hold back the spawn's (its button pops)", !pressed(world, crowdButton),
                    SimulationDistance.deferredTicks() - crowdStart);
            check("crowd: the far button still waits", pressed(world, waitButton), "");
            check("P91: the waiting ticks wait in their chunks, off the world's queue", com.exiledradio.backportcore.simulation.HeldTicks.held() >= CROWD / 2,
                    com.exiledradio.backportcore.simulation.HeldTicks.held());
            heldReleased = com.exiledradio.backportcore.simulation.HeldTicks.released();
            java.util.List<net.minecraft.world.NextTickListEntry> saved = world.getPendingBlockUpdates(world.getChunk(waitButton), false);
            boolean found = false;
            if (saved != null) {
                for (net.minecraft.world.NextTickListEntry e : saved) {
                    found |= e.position.equals(waitButton) && e.getBlock() == Blocks.STONE_BUTTON;
                }
            }
            check("saves: a waiting tick is in what its chunk saves", found, saved == null ? "none" : saved.size());
            simPlayer = new FakePlayer(world, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "[SelfTestSimNear]"));
            simPlayer.setPosition(farWater.getX() + 0.5, farWater.getY() + 20, farWater.getZ() + 0.5);
            simPlayer.chunkCoordX = farWater.getX() >> 4;
            simPlayer.chunkCoordZ = farWater.getZ() >> 4;
            world.playerEntities.add(simPlayer);
        });
        then(60, "simulation distance 3: a player comes near", world -> {
            try {
                check("near again: the far water flows", world.getBlockState(farWater.east()).getMaterial() == net.minecraft.block.material.Material.WATER, "");
                check("near again: the far button pops out (its waiting tick ran)", !pressed(world, waitButton), "");
                check("P91: the near chunk's waiting ticks went back on the queue", com.exiledradio.backportcore.simulation.HeldTicks.released() > heldReleased,
                        com.exiledradio.backportcore.simulation.HeldTicks.released() - heldReleased);
            } finally {
                world.playerEntities.remove(simPlayer);
                SimulationDistance.set(0);
                for (BlockPos w : new BlockPos[] {nearWater, farWater}) {
                    for (int dx = -8; dx <= 8; dx++) {
                        for (int dz = -8; dz <= 8; dz++) {
                            for (int dy = -1; dy <= 1; dy++) {
                                world.setBlockToAir(w.add(dx, dy, dz));
                            }
                        }
                    }
                }
            }
        });
        then(1, "P135: ticks taken out while block ticks run", world -> {
            check("P135: applied", "applied".equals(com.exiledradio.backportcore.asm.Asm.state("P135")),
                    com.exiledradio.backportcore.asm.Asm.state("P135"));
            // What tickUpdates does: walk this tick's list, taking each entry off; a block tick in between generates a
            // chunk whose decoration takes its ticks out with remove (Trails & Tales Backport's archaeology does).
            java.util.List<net.minecraft.world.NextTickListEntry> thisTick = net.minecraftforge.fml.common.ObfuscationReflectionHelper
                    .getPrivateValue(net.minecraft.world.WorldServer.class, world, "field_94579_S");
            BlockPos a = new BlockPos(world.getSpawnPoint().getX() + 20, 200, world.getSpawnPoint().getZ() + 20);
            world.getChunk(a);
            BlockPos b = a.east();
            BlockPos queued = a.south();
            thisTick.add(new net.minecraft.world.NextTickListEntry(a, Blocks.STONE_BUTTON));
            thisTick.add(new net.minecraft.world.NextTickListEntry(b, Blocks.STONE_BUTTON));
            world.scheduleUpdate(queued, Blocks.STONE_BUTTON, 50);
            String error = "none";
            int walked = 0;
            boolean queuedTaken = false;
            boolean thisTickHandedOver = false;
            try {
                java.util.Iterator<net.minecraft.world.NextTickListEntry> it = thisTick.iterator();
                while (it.hasNext()) {
                    it.next();
                    it.remove();
                    walked++;
                    if (walked == 1) {
                        java.util.List<net.minecraft.world.NextTickListEntry> taken = world.getPendingBlockUpdates(
                                new net.minecraft.world.gen.structure.StructureBoundingBox(a.getX() - 2, 0, a.getZ() - 2, a.getX() + 3, 255, a.getZ() + 3), true);
                        if (taken != null) {
                            for (net.minecraft.world.NextTickListEntry e : taken) {
                                queuedTaken |= e.position.equals(queued);
                                thisTickHandedOver |= e.position.equals(b);
                            }
                        }
                    }
                }
            } catch (RuntimeException e) {
                error = e.toString();
            } finally {
                thisTick.clear();
            }
            check("P135: no ConcurrentModificationException, the walk reaches the second entry", "none".equals(error) && walked == 2,
                    error + ", walked " + walked);
            check("P135: the queued tick is still taken out", queuedTaken, "");
            check("P135: this tick's entry stays to run (not handed over)", !thisTickHandedOver, "");
        });
        then(1, "simulation distance: the square edges (26.3's chunk levels)", world -> {
            FakePlayer p = new FakePlayer(world, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "[SelfTestSim]"));
            p.chunkCoordX = 1000;
            p.chunkCoordZ = 1000;
            world.playerEntities.add(p);
            SimulationDistance.set(4);
            try {
                check("edges: entities tick 4 chunks away, diagonally too", SimulationDistance.entityTicking(world, chunk(1004, 996))
                        && SimulationDistance.entityTicking(world, chunk(996, 1004)), "");
                check("edges: entities stop 5 chunks away", !SimulationDistance.entityTicking(world, chunk(1005, 1000)), "");
                check("edges: block entities and random ticks reach one chunk further (5)", SimulationDistance.blockTicking(world, 1005, 995)
                        && !SimulationDistance.blockTicking(world, 1006, 1000), "");
                WorldEvent.PotentialSpawns near = spawns(world, chunk(1003, 1003));
                WorldEvent.PotentialSpawns far = spawns(world, chunk(1005, 1000));
                check("spawning: inside the distance mobs may spawn", !near.isCanceled(), "");
                check("spawning: outside it nothing is found to spawn", far.isCanceled(), SimulationDistance.deniedSpawns());
                SimulationDistance.set(0);
                check("off: everything ticks", SimulationDistance.entityTicking(world, chunk(5000, 5000))
                        && SimulationDistance.blockTicking(world, 5000, 5000) && !spawns(world, chunk(5000, 5000)).isCanceled(), "");
            } finally {
                world.playerEntities.remove(p);
                SimulationDistance.set(0);
            }
        });
        then(1, "simulation distance: random ticks past 128 blocks (set up)", world -> {
            BlockPos spawn = world.getSpawnPoint();
            tickPlayerChunkX = (spawn.getX() + RANDOM_FAR) >> 4;
            tickPlayerChunkZ = spawn.getZ() >> 4;
            cactus6 = cactus(world, tickPlayerChunkX + 6, tickPlayerChunkZ);
            cactus10 = cactus(world, tickPlayerChunkX + 10, tickPlayerChunkZ);
            tickPlayer = PoseTests.player(world, "SimTicks");
            tickPlayer.setPosition(tickPlayerChunkX * 16 + 8.5, 120, tickPlayerChunkZ * 16 + 8.5);
            tickPlayer.chunkCoordX = tickPlayerChunkX;
            tickPlayer.chunkCoordZ = tickPlayerChunkZ;
            world.getPlayerChunkMap().addPlayer(tickPlayer);
            world.playerEntities.add(tickPlayer);
            tickSpeed = world.getGameRules().getString("randomTickSpeed");
            world.getGameRules().setOrCreateGameRule("randomTickSpeed", "1024");
            SimulationDistance.set(4);
        });
        then(200, "simulation distance 4: no random ticks 6 chunks out", world -> {
            try {
                check("random ticks: P46 hooked the lightning check", System.getProperty(SimulationDistance.LIGHTNING_HOOKED) != null, "");
                check("random ticks at 4: the cactus 6 chunks out (inside 128 blocks) stays short", !grew(world, cactus6), "");
                check("random ticks at 4: its chunk is not in the random-tick list", !inRandomTickList(world, tickPlayerChunkX + 6, tickPlayerChunkZ), "");
            } catch (RuntimeException e) {
                endRandomTicks(world);
                throw e;
            }
            fartherStart = SimulationDistance.fartherChunks();
            SimulationDistance.set(12);
        });
        then(200, "simulation distance 12: random ticks 10 chunks out", world -> {
            try {
                check("random ticks at 12: the chunk 10 out (160 blocks) is in the random-tick list", inRandomTickList(world, tickPlayerChunkX + 10, tickPlayerChunkZ), "");
                check("random ticks at 12: the cactus 10 chunks out grows", grew(world, cactus10), "");
                check("random ticks at 12: chunks past 128 blocks were ticked", SimulationDistance.fartherChunks() > fartherStart,
                        SimulationDistance.fartherChunks() - fartherStart);
                check("random ticks at 12: the chunk 14 out (past 12 + 1) is not", !inRandomTickList(world, tickPlayerChunkX + 14, tickPlayerChunkZ)
                        || !SimulationDistance.blockTicking(world, tickPlayerChunkX + 14, tickPlayerChunkZ), "");
            } finally {
                endRandomTicks(world);
            }
        });
        then(1, "simulation distance: server.properties", world -> {
            world.disableLevelSaving = savingWas;
            SimulationDistance.serverAboutToStart(FMLCommonHandler.instance().getMinecraftServerInstance());
            int d = SimulationDistance.distance();
            SimulationDistance.set(0);
            java.util.Properties props = new java.util.Properties();
            try (java.io.Reader r = new java.io.InputStreamReader(new java.io.FileInputStream("server.properties"), java.nio.charset.StandardCharsets.UTF_8)) {
                props.load(r);
            }
            boolean modern = com.exiledradio.backportcore.presentation.Presentation.newest().isAtLeast("1.18");
            check("server.properties: simulation-distance is there once a 1.18 or later version is installed, and applies",
                    !modern || props.getProperty(SimulationDistance.PROPERTY) != null && d == Math.max(2, Integer.parseInt(props.getProperty(SimulationDistance.PROPERTY))),
                    modern + " " + props.getProperty(SimulationDistance.PROPERTY) + " -> " + d);
        });
    }

    /** A cactus on sand on stone at the chunk's middle, high in the air: grows only by random ticks. */
    private static BlockPos cactus(WorldServer world, int cx, int cz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                world.getChunk(cx + dx, cz + dz);
            }
        }
        BlockPos pos = new BlockPos(cx * 16 + 8, 200, cz * 16 + 8);
        world.setBlockState(pos.down(2), Blocks.STONE.getDefaultState(), 2);
        world.setBlockState(pos.down(), Blocks.SAND.getDefaultState(), 2);
        world.setBlockState(pos, Blocks.CACTUS.getDefaultState(), 2);
        world.setBlockToAir(pos.up());
        return pos;
    }

    private static boolean grew(WorldServer world, BlockPos cactus) {
        return world.getBlockState(cactus.up()).getBlock() == Blocks.CACTUS
                || world.getBlockState(cactus).getValue(net.minecraft.block.BlockCactus.AGE) > 0;
    }

    /** Whether P46's list for {@code updateBlocks} (built as the patched method builds it) has the chunk. */
    private static boolean inRandomTickList(WorldServer world, int cx, int cz) {
        java.util.Iterator<net.minecraft.world.chunk.Chunk> it = SimulationDistance.randomTickChunks(world, world.getPlayerChunkMap().getChunkIterator());
        while (it.hasNext()) {
            net.minecraft.world.chunk.Chunk c = it.next();
            if (c.x == cx && c.z == cz) {
                return true;
            }
        }
        return false;
    }

    private static void endRandomTicks(WorldServer world) {
        SimulationDistance.set(0);
        if (tickSpeed != null) {
            world.getGameRules().setOrCreateGameRule("randomTickSpeed", tickSpeed);
            tickSpeed = null;
        }
        if (tickPlayer != null) {
            world.playerEntities.remove(tickPlayer);
            world.getPlayerChunkMap().removePlayer(tickPlayer);
            tickPlayer = null;
        }
        for (BlockPos c : new BlockPos[] {cactus6, cactus10}) {
            for (int dy = -2; dy <= 3; dy++) {
                world.setBlockState(c.up(dy), Blocks.AIR.getDefaultState(), 2);
            }
        }
    }

    private static EntityPig pig(WorldServer world, BlockPos at) {
        EntityPig pig = new EntityPig(world);
        pig.setPosition(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        pig.setNoAI(true);
        pig.setNoGravity(true);
        pig.enablePersistence();
        world.spawnEntity(pig);
        return pig;
    }

    private static void press(WorldServer world, BlockPos pos) {
        world.setBlockState(pos, Blocks.STONE_BUTTON.getDefaultState().withProperty(BlockButton.FACING, net.minecraft.util.EnumFacing.UP)
                .withProperty(BlockButton.POWERED, true), 2);
        world.scheduleUpdate(pos, Blocks.STONE_BUTTON, 2);
    }

    private static boolean pressed(WorldServer world, BlockPos pos) {
        return world.getBlockState(pos).getBlock() == Blocks.STONE_BUTTON && world.getBlockState(pos).getValue(BlockButton.POWERED);
    }

    private static int burn(WorldServer world, BlockPos pos) {
        return ((TileEntityFurnace) world.getTileEntity(pos)).getField(0);
    }

    private static void record() {
        nearTicks = nearPig.ticksExisted;
        farTicks = farPig.ticksExisted;
    }

    private static BlockPos chunk(int cx, int cz) {
        return new BlockPos(cx * 16 + 8, 64, cz * 16 + 8);
    }

    private static WorldEvent.PotentialSpawns spawns(WorldServer world, BlockPos pos) {
        WorldEvent.PotentialSpawns e = new WorldEvent.PotentialSpawns(world, EnumCreatureType.MONSTER, pos, new ArrayList<>());
        MinecraftForge.EVENT_BUS.post(e);
        return e;
    }
}
