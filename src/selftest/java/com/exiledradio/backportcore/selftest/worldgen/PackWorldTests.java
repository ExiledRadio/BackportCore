package com.exiledradio.backportcore.selftest.worldgen;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.selftest.client.Samples;
import com.exiledradio.backportcore.selftest.command.CommandTests;
import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.worldgen.pack.host.PackDimension;
import com.exiledradio.backportcore.worldgen.pack.host.PackGenerator;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorldCheck;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The world's data packs' dimensions ({@code -PselftestOnly=packworlds}, with packs in {@code eclipse/world/datapacks}):
 * each is made by its packs, its chunks hold the engine's blocks, populate and tick, and come back from the save.
 */
public final class PackWorldTests {
    private static final int SIDE = Integer.getInteger("backportcore.selftest.packworlds.side", 6);

    private PackWorldTests() {
    }

    public static void schedule() {
        final List<PackDimension> all = new ArrayList<PackDimension>();
        SelfTestRunner.then(20, "packworlds list", world -> {
            all.addAll(PackWorlds.dimensions());
            SelfTestRunner.check("packworlds: the packs make dimensions", !all.isEmpty(), all);
            // -Dbackportcore.selftest.packworlds.sites=<a file>: only these places, against the real worlds.
            final String sites = System.getProperty("backportcore.selftest.packworlds.sites", "");
            if (!sites.isEmpty()) {
                sites(new java.io.File(sites), all);
                return;
            }
            for (final PackDimension d : all) {
                one(d);
            }
            // -Dbackportcore.selftest.packworlds.commands=<a file>: what each of its commands answers.
            final String commands = System.getProperty("backportcore.selftest.packworlds.commands", "");
            if (!commands.isEmpty()) {
                SelfTestRunner.then(5, "packworlds commands", overworld -> commands(new java.io.File(commands)));
            }
        });
        // The steps of each dimension come after this one, as they are added while it runs.
    }

    /** Each line: a dimension, a chunk's x and z, chunks a side, and what stands there. Its blocks against 26.4's. */
    private static void sites(java.io.File file, List<PackDimension> all) {
        final java.io.File out = new java.io.File("packworlds-sites.txt");
        out.delete();
        List<String> lines;
        try {
            lines = java.nio.file.Files.readAllLines(file.toPath());
        } catch (java.io.IOException e) {
            SelfTestRunner.check("packworlds: sites", false, e);
            return;
        }
        for (final String line : lines) {
            final String[] w = line.split(" ");
            SelfTestRunner.then(1, "packworlds site " + line, overworld -> {
                WorldServer world = null;
                for (PackDimension d : all) {
                    if (d.id.equals(w[0])) {
                        world = open(d);
                    }
                }
                List<java.io.File> regions = new ArrayList<java.io.File>();
                for (String one : System.getProperty("backportcore.selftest.packworlds.real", "").split(",")) {
                    java.io.File region = new java.io.File(one, "dimensions/" + w[0].replace(':', '/') + "/region");
                    if (region.isDirectory()) {
                        regions.add(region);
                    }
                }
                int x = Integer.parseInt(w[1]);
                int z = Integer.parseInt(w[2]);
                int side = Integer.parseInt(w[3]);
                for (int cx = x - 1; cx <= x + side; cx++) {
                    for (int cz = z - 1; cz <= z + side; cz++) {
                        world.getChunkProvider().provideChunk(cx, cz);
                    }
                }
                try {
                    String said = "SITE " + line + ": " + PackWorldCheck.real(world, regions, x, z, side) + "\n";
                    java.nio.file.Files.write(out.toPath(), said.getBytes(java.nio.charset.StandardCharsets.UTF_8), java.nio.file.StandardOpenOption.CREATE,
                            java.nio.file.StandardOpenOption.APPEND);
                    BackportCore.LOGGER.info("SELFTEST packworlds {}", said.substring(0, said.indexOf('\n')));
                } catch (Exception e) {
                    SelfTestRunner.check("packworlds: site " + line, false, e);
                }
                world.getChunkProvider().queueUnloadAll();
            });
        }
    }

    private static void commands(java.io.File file) {
        try {
            CommandTests.Recorder r = new CommandTests.Recorder(FMLCommonHandler.instance().getMinecraftServerInstance(), 4, null);
            List<String> out = new ArrayList<String>();
            for (String dim : new String[] {"overworld", "the_nether", "the_end"}) {
                r.run("execute in minecraft:" + dim + " run forceload add 0 0 170 170");
            }
            long t = System.nanoTime();
            for (String command : java.nio.file.Files.readAllLines(file.toPath())) {
                out.add("CMD " + command);
                r.run(command);
                StringBuilder all = new StringBuilder();
                for (net.minecraft.util.text.ITextComponent line : r.lines) {
                    all.append(line.getUnformattedText()).append(" | ");
                }
                out.add(all.toString());
            }
            java.nio.file.Files.write(java.nio.file.Paths.get("packworlds-commands.txt"), out);
            BackportCore.LOGGER.info("SELFTEST packworlds: {} commands in {} ms", out.size() / 2, (System.nanoTime() - t) / 1000000L);
        } catch (java.io.IOException e) {
            SelfTestRunner.check("packworlds: commands", false, e);
        }
    }

    private static WorldServer open(PackDimension d) {
        if (DimensionManager.getWorld(d.number) == null) {
            DimensionManager.initDimension(d.number);
        }
        return DimensionManager.getWorld(d.number);
    }

    private static void one(final PackDimension d) {
        SelfTestRunner.then(5, "packworlds " + d.id + " blocks", overworld -> {
            WorldServer world = open(d);
            PackGenerator g = world == null ? null : PackWorlds.generator(world);
            if (!SelfTestRunner.check("packworlds: " + d.id + " has its packs' generator", g != null, world)) {
                return;
            }
            SelfTestRunner.check("packworlds: " + d.id + " heights", WorldHeights.minY(world) <= Math.max(0, d.minY), WorldHeights.minY(world) + ".."
                    + WorldHeights.maxYExclusive(world) + " for " + d.minY + ".." + (d.minY + d.height));
            // Elsewhere in a world that is kept for a second run: what reaches into a chunk is spent when it is taken.
            int from = 60 + 8 * (int) (world.getTotalWorldTime() / 20L % 10000L);
            String wrong = PackWorldCheck.compare(g, from, -40, 3);
            SelfTestRunner.check("packworlds: " + d.id + " chunks hold the engine's blocks", wrong == null, wrong);
            StringBuilder said = new StringBuilder();
            wrong = PackWorldCheck.otherMobs(g, said);
            SelfTestRunner.check("packworlds: " + d.id + " other mods' sea mobs are in its oceans", wrong == null, wrong);
            BackportCore.LOGGER.info("SELFTEST packworlds {} other mods' mobs: {}", d.id, said);
            DimensionManager.keepDimensionLoaded(d.number, true);
            try {
                long t = System.nanoTime();
                int n = PackWorldCheck.starts(g, 150, new java.io.File("packworlds-starts-" + d.id.substring(d.id.indexOf(':') + 1) + ".txt"));
                BackportCore.LOGGER.info("SELFTEST packworlds {}: {} structures start within 150 chunks, found in {} ms", d.id, n, (System.nanoTime() - t) / 1000000L);
            } catch (java.io.IOException e) {
                SelfTestRunner.check("packworlds: " + d.id + " starts", false, e);
            }
        });
        SelfTestRunner.then(5, "packworlds " + d.id + " load", overworld -> {
            WorldServer world = DimensionManager.getWorld(d.number);
            PackGenerator g = world == null ? null : PackWorlds.generator(world);
            if (g == null) {
                return;
            }
            long chunks = g.chunks;
            long nanos = g.nanos;
            Samples server = new Samples("Server thread");
            Samples workers = new Samples("Pack terrain");
            long t = System.nanoTime();
            for (int x = 0; x < SIDE; x++) {
                for (int z = 0; z < SIDE; z++) {
                    world.getChunkProvider().provideChunk(x + 100, z + 100);
                }
            }
            double ms = (System.nanoTime() - t) / 1.0E6D;
            BackportCore.LOGGER.info("SELFTEST packworlds {} server thread: {}", d.id, server.stop());
            BackportCore.LOGGER.info("SELFTEST packworlds {} workers: {}", d.id, workers.stop());
            BackportCore.LOGGER.info("SELFTEST packworlds {}: {} chunks loaded in {} ms, {} ms each on the server thread for the generator's {}", d.id, SIDE * SIDE,
                    Math.round(ms), Math.round((g.nanos - nanos) / 1.0E5D / Math.max(1L, g.chunks - chunks)) / 10.0D, g.chunks - chunks);
        });
        // -Dbackportcore.selftest.packworlds.real=<26.4 worlds' folders>: the finished chunks against its own.
        final String real = System.getProperty("backportcore.selftest.packworlds.real", "");
        if (!real.isEmpty()) {
            SelfTestRunner.then(1, "packworlds " + d.id + " real", overworld -> {
                WorldServer world = DimensionManager.getWorld(d.number);
                List<java.io.File> regions = new ArrayList<java.io.File>();
                for (String one : real.split(",")) {
                    java.io.File region = new java.io.File(one, "dimensions/" + d.id.replace(':', '/') + "/region");
                    if (region.isDirectory()) {
                        regions.add(region);
                    }
                }
                if (world == null || regions.isEmpty()) {
                    return;
                }
                // Everything in one tick: no fluid flows and nothing grows before it is compared.
                // The order shows where two chunks' features meet, as it does between two runs of 26.4: another one, another world.
                String way = System.getProperty("backportcore.selftest.packworlds.order", "x");
                int last = SIDE + 2;
                for (int i = 0; i < last * last; i++) {
                    int n = way.startsWith("-") ? last * last - 1 - i : i;
                    boolean across = way.endsWith("z");
                    world.getChunkProvider().provideChunk((across ? n % last : n / last) - 1, (across ? n / last : n % last) - 1);
                }
                try {
                    BackportCore.LOGGER.info("SELFTEST packworlds {} against 26.4: {}", d.id, PackWorldCheck.real(world, regions, 0, 0, SIDE));
                    String biomes = PackWorldCheck.biomes(world, regions.get(regions.size() - 1), 0, 0, SIDE);
                    SelfTestRunner.check("packworlds: every block of " + d.id + " has 26.4's biome", biomes.startsWith("0 of "), biomes);
                } catch (Exception e) {
                    SelfTestRunner.check("packworlds: " + d.id + " against 26.4", false, e);
                }
            });
        }
        SelfTestRunner.then(60, "packworlds " + d.id + " look", overworld -> {
            WorldServer world = DimensionManager.getWorld(d.number);
            if (world == null || PackWorlds.generator(world) == null) {
                return;
            }
            Map<String, Integer> blocks = new TreeMap<String, Integer>();
            Map<String, Integer> biomes = new TreeMap<String, Integer>();
            int low = WorldHeights.minY(world);
            int high = WorldHeights.maxYExclusive(world);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int populated = 0;
            // A chunk populates once its neighbors are there: all of them first, then the count.
            for (int i = 0; i < SIDE * SIDE; i++) {
                world.getChunkProvider().provideChunk(i / SIDE, i % SIDE);
            }
            for (int cx = 0; cx < SIDE; cx++) {
                for (int cz = 0; cz < SIDE; cz++) {
                    Chunk c = world.getChunkProvider().provideChunk(cx, cz);
                    populated += c.isTerrainPopulated() ? 1 : 0;
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            for (int y = low; y < high; y++) {
                                IBlockState s = c.getBlockState(pos.setPos(cx << 4 | x, y, cz << 4 | z));
                                blocks.merge(String.valueOf(s.getBlock().getRegistryName()), 1, Integer::sum);
                            }
                            Biome b = world.getBiome(pos.setPos(cx << 4 | x, 64, cz << 4 | z));
                            biomes.merge(String.valueOf(b.getRegistryName()), 1, Integer::sum);
                        }
                    }
                }
            }
            SelfTestRunner.check("packworlds: " + d.id + " populates", populated >= (SIDE - 1) * (SIDE - 1), populated);
            SelfTestRunner.check("packworlds: " + d.id + " has more than air", blocks.size() > 2, blocks);
            SelfTestRunner.check("packworlds: " + d.id + " has biomes", !biomes.isEmpty(), biomes);
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            server.saveAllWorlds(true);
            BackportCore.LOGGER.info("SELFTEST packworlds {}: {} chunks wait unfinished", d.id, PackWorlds.generator(world).pipeline().waiting());
        });
    }
}
