package com.exiledradio.backportcore.selftest.waterlog;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.waterlog.fluidlogged.SectionFluidStates;

import git.jbredwards.fluidlogged_api.api.capability.IFluidStateContainer;
import git.jbredwards.fluidlogged_api.api.util.FluidState;
import git.jbredwards.fluidlogged_api.mod.common.capability.FluidStateCapabilityVanilla;

import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fluids.FluidRegistry;

import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Patch P211: one thread reads a chunk's fluids (as chunk building does) while another places and removes the chunk's
 * only waterlogged block. Fluidlogged API's own class, loaded unpatched beside the game's, shows what it did before.
 */
public final class FluidReadTests {

    private static final FluidState WATER = FluidState.of(FluidRegistry.WATER);
    private static final FluidState LAVA = FluidState.of(FluidRegistry.LAVA);
    private static final String STORE = FluidStateCapabilityVanilla.class.getName();

    private FluidReadTests() {
    }

    public static void schedule() {
        then(1, "fluids read while they change", world -> run());
    }

    private static void note(String text) {
        BackportCore.LOGGER.info("SELFTEST note {}", text);
    }

    private static void run() throws Exception {
        check("P211 applied", "applied".equals(Asm.state("P211")), Asm.state("P211"));
        final byte[] bytes = Launch.classLoader.getClassBytes(STORE);
        Class<?> raw = new ClassLoader(FluidReadTests.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.equals(STORE)) {
                    return super.loadClass(name, resolve);
                }
                Class<?> c = this.findLoadedClass(name);
                return c != null ? c : this.defineClass(name, bytes, 0, bytes.length);
            }
        }.loadClass(STORE);

        same((IFluidStateContainer) raw.getConstructor(int.class, int.class).newInstance(3, -2), new FluidStateCapabilityVanilla(3, -2));

        Map<String, Integer> before = race((IFluidStateContainer) raw.getConstructor(int.class, int.class).newInstance(0, 0), 8);
        note("fluids read while they change, Fluidlogged API unpatched: " + before);
        // A race: not asserted, a PC could get through without meeting it.
        Map<String, Integer> after = race(new FluidStateCapabilityVanilla(0, 0), 8);
        note("fluids read while they change, patched: " + after);
        check("fluids read while they change: no failed read", after.isEmpty(), after);
        Map<String, Integer> section = race(new SectionFluidStates(0, 0, -64, 320).getContainer(-56), -56);
        check("fluids read while they change: nor in an extended world's section", section.isEmpty(), section);
    }

    /** The patched store answers as the unpatched one after each of 20,000 changes. */
    private static void same(IFluidStateContainer raw, IFluidStateContainer patched) {
        Random rand = new Random(211);
        int wrong = 0;
        for (int i = 0; i < 20000; i++) {
            // Few positions, so the store empties, shrinks and grows often; now and then all goes.
            char pos = (char) ((rand.nextInt(6) * 51) << 8 | rand.nextInt(3));
            FluidState state = rand.nextInt(3) == 0 ? rand.nextBoolean() ? WATER : LAVA : FluidState.EMPTY;
            if (rand.nextInt(500) == 0) {
                raw.clearFluidStates();
                patched.clearFluidStates();
            } else if (raw.setFluidState(pos, state) != patched.setFluidState(pos, state)) {
                wrong++;
            }
            for (int y = 0; y < 256; y += 17) {
                for (int p = 0; p < 4; p++) {
                    char at = (char) (y << 8 | p);
                    wrong += raw.hasFluidState(at) != patched.hasFluidState(at)
                            || raw.getFluidState(at, null) != patched.getFluidState(at, null)
                            || raw.getFluidState(at, FluidState.EMPTY) != patched.getFluidState(at, FluidState.EMPTY) ? 1 : 0;
                }
            }
        }
        check("fluids: the patched store answers as Fluidlogged API's", wrong == 0, wrong);
    }

    /** @return what failed on the reading threads in two seconds, and how often */
    private static Map<String, Integer> race(final IFluidStateContainer store, int y) throws InterruptedException {
        final char pos = store.serializePos(new net.minecraft.util.math.BlockPos(2, y, 14));
        final char high = store.serializePos(new net.minecraft.util.math.BlockPos(2, y + 4, 14));
        final AtomicBoolean stop = new AtomicBoolean();
        final Map<String, Integer> failed = new TreeMap<String, Integer>();
        Thread[] readers = new Thread[2];
        for (int i = 0; i < readers.length; i++) {
            readers[i] = new Thread(() -> {
                while (!stop.get()) {
                    String what = null;
                    try {
                        FluidState s = store.getFluidState(pos, FluidState.EMPTY);
                        if (s != WATER && s != FluidState.EMPTY) {
                            what = "answered " + s;
                        }
                        store.hasFluidState(high);
                    } catch (RuntimeException e) {
                        what = e.toString();
                    }
                    if (what != null) {
                        synchronized (failed) {
                            failed.merge(what, 1, Integer::sum);
                        }
                    }
                }
            }, "fluid reader " + i);
            readers[i].setDaemon(true);
            readers[i].start();
        }
        long end = System.nanoTime() + 2_000_000_000L;
        for (int i = 0; System.nanoTime() < end; i++) {
            store.setFluidState(pos, WATER);
            if ((i & 3) == 0) {
                store.setFluidState(high, WATER);
                store.setFluidState(high, FluidState.EMPTY);
            }
            store.setFluidState(pos, FluidState.EMPTY);
        }
        stop.set(true);
        for (Thread t : readers) {
            t.join(5000);
        }
        synchronized (failed) {
            return new TreeMap<String, Integer>(failed);
        }
    }
}
