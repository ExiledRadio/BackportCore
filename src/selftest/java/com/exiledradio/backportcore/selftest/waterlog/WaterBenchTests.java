package com.exiledradio.backportcore.selftest.waterlog;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.selftest.TestBlocks;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.backportcore.waterlog.builtin.ChunkWater;
import com.exiledradio.backportcore.waterlog.builtin.WaterHooks;
import com.exiledradio.backportcore.waterlog.builtin.WaterNetwork;
import com.exiledradio.backportcore.waterlog.builtin.WaterStore;

import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Budgets for the built-in waterlogging (waterlogging-plan.md): the cost of the hooks where no water is kept, memory per
 * section, a change packet's size and the tick cost of 1,000 live kept-water ticks. Logs "WATERBENCH ..." lines; a
 * check fails only when a number is far (3x) over its budget, since a shared machine's timings vary.
 * {@code gradlew runServer -x getAssets -Pselftest -PselftestOnly=waterbench -PnoFluidlogged}.
 */
public final class WaterBenchTests {

    private static BlockPos base;
    private static double baselineMs;

    private WaterBenchTests() {
    }

    private static void log(String line) {
        BackportCore.LOGGER.info("WATERBENCH {}", line);
    }

    private static double averageTickMs(MinecraftServer server, int ticks) {
        long sum = 0;
        int n = 0;
        int now = server.getTickCounter();
        for (int i = 1; i <= ticks; i++) {
            sum += server.tickTimeArray[(now - i + 100 * 100) % 100];
            n++;
        }
        return sum / (double) n / 1.0E6D;
    }

    private static double maxTickMs(MinecraftServer server, int ticks) {
        long max = 0;
        int now = server.getTickCounter();
        for (int i = 1; i <= ticks; i++) {
            max = Math.max(max, server.tickTimeArray[(now - i + 100 * 100) % 100]);
        }
        return max / 1.0E6D;
    }

    public static void schedule() {
        then(1, "water bench setup", world -> {
            check("bench: built-in waterlogging runs", Waterlogging.isBuiltIn());
            BlockPos spawn = world.getSpawnPoint();
            base = new BlockPos(spawn.getX() - 96, 150, spawn.getZ() - 96);

            // 1. setBlockState where no water is kept (the P107 hook's fast path)
            int n = 200000;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int warm = 0; warm < 2; warm++) {
                long t0 = System.nanoTime();
                for (int i = 0; i < n; i++) {
                    p.setPos(base.getX() + (i & 31), base.getY() + ((i >> 5) & 7), base.getZ() + ((i >> 8) & 31));
                    world.setBlockState(p, (i & 1) == 0 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
                }
                long t = System.nanoTime() - t0;
                if (warm == 1) {
                    log(String.format("setBlockState, no water kept: %.0f ns each (%d calls)", t / (double) n, n));
                }
            }

            // 2. the fluid view where no water is kept (P106 reads in liquid code, P108 entity reads)
            n = 2000000;
            long t0 = System.nanoTime();
            int sink = 0;
            for (int i = 0; i < n; i++) {
                p.setPos(base.getX() + (i & 31), base.getY() + ((i >> 5) & 7), base.getZ() + ((i >> 8) & 31));
                sink += WaterHooks.view(world, p) == null ? 1 : 0;
            }
            long tView = System.nanoTime() - t0;
            t0 = System.nanoTime();
            for (int i = 0; i < n; i++) {
                p.setPos(base.getX() + (i & 31), base.getY() + ((i >> 5) & 7), base.getZ() + ((i >> 8) & 31));
                sink += world.getBlockState(p) == null ? 1 : 0;
            }
            long tRaw = System.nanoTime() - t0;
            double over = (tView - tRaw) / (double) n;
            log(String.format("fluid view: %.1f ns each vs getBlockState %.1f ns (+%.1f ns) %d", tView / (double) n, tRaw / (double) n, over, sink));
            check("bench: the fluid view adds under 150 ns where no water is kept (budget 50)", over < 150, over);

            // 3. memory and packets
            ChunkWater one = new ChunkWater(0, 0);
            one.set(new BlockPos(1, 70, 1), true);
            log("memory: " + one.sectionCount() + " section, 512 bytes of bits for 4,096 positions");
            int packet = WaterNetwork.changeSize();
            log("change packet: " + packet + " bytes (budget 16)");
            check("bench: a change packet is at most 16 bytes", packet <= 16, packet);

            // 4. baseline tick time, then 1,000 kept-water ticks (a 10x10x10 cube of holders in a glass shell)
            world.setBlockState(base, Blocks.AIR.getDefaultState(), 2);
        });
        then(20, "water bench: warm-up cube", world -> {
            BlockPos warm = base.add(70, 0, 0);
            for (BlockPos q : BlockPos.getAllInBox(warm.add(-1, -1, -1), warm.add(10, 10, 10))) {
                world.setBlockState(q, Blocks.GLASS.getDefaultState(), 2);
            }
            for (BlockPos q : BlockPos.getAllInBox(warm, warm.add(9, 9, 9))) {
                Waterlogging.placeWithWater(world, q, TestBlocks.optional.getDefaultState(), 3);
            }
        });
        for (int round = 0; round < 8; round++) {
            then(8, "water bench: warm-up round " + round, world -> {
                BlockPos warm = base.add(70, 0, 0);
                for (BlockPos q : BlockPos.getAllInBox(warm, warm.add(9, 9, 9))) {
                    Waterlogging.setWater(world, q, false, 2);
                    Waterlogging.setWater(world, q, true, 3);
                }
            });
        }
        then(20, "water bench: baseline", world -> {
            baselineMs = averageTickMs(world.getMinecraftServer(), 30);
            log(String.format("baseline tick: %.2f ms", baselineMs));
            BlockPos cube = base.add(40, 0, 0);
            for (BlockPos q : BlockPos.getAllInBox(cube.add(-1, -1, -1), cube.add(10, 10, 10))) {
                world.setBlockState(q, Blocks.GLASS.getDefaultState(), 2);
            }
            com.exiledradio.backportcore.waterlog.builtin.WaterTicks.resetTiming();
            long t0 = System.nanoTime();
            int placed = 0;
            for (BlockPos q : BlockPos.getAllInBox(cube, cube.add(9, 9, 9))) {
                if (Waterlogging.placeWithWater(world, q, TestBlocks.optional.getDefaultState(), 3)) {
                    placed++;
                }
            }
            double placeMs = (System.nanoTime() - t0) / 1.0E6D;
            log(String.format("placed %d waterlogged blocks (flag 3, live water): %.2f ms, %.1f us each", placed, placeMs, placeMs * 1000 / placed));
            check("bench: 1,000 waterlogged blocks placed", placed == 1000, placed);
            ChunkWater store = WaterStore.of(world, cube);
            log("sections holding water in that chunk: " + (store == null ? 0 : store.sectionCount()));
        });
        then(15, "water bench: 1,000 live ticks", world -> {
            MinecraftServer server = world.getMinecraftServer();
            double max = maxTickMs(server, 12);
            double spent = com.exiledradio.backportcore.waterlog.builtin.WaterTicks.maxTickNanos() / 1.0E6D;
            log(String.format("1,000 kept-water ticks in one world tick: %.3f ms spent on them (budget 0.5 ms); whole tick max %.2f ms, baseline %.2f ms",
                    spent, max, baselineMs));
            check("bench: 1,000 kept-water ticks cost under 1.5 ms (budget 0.5)", spent < 1.5, spent);
        });
    }
}
