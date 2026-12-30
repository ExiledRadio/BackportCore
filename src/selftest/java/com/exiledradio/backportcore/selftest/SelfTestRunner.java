package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Runs the steps tick by tick, then stops the server. */
public final class SelfTestRunner {

    public static int pass;
    public static int fail;

    private static final List<Scheduled> STEPS = new ArrayList<Scheduled>();
    private int tick;
    private int next;
    private int lastRun;
    private boolean done;

    public interface Step {
        void run(WorldServer world) throws Exception;
    }

    private static final class Scheduled {
        final int delay;
        final String name;
        final Step body;

        Scheduled(int delay, String name, Step body) {
            this.delay = delay;
            this.name = name;
            this.body = body;
        }
    }

    private static boolean again;

    /** Called in a step: it runs once more next tick, before the steps after it. */
    public static void again() {
        again = true;
    }

    /** Adds a step that runs {@code delay} ticks after the one before it. */
    public static void then(int delay, String name, Step step) {
        STEPS.add(new Scheduled(delay, name, step));
    }

    public static boolean check(String name, boolean ok, Object detail) {
        if (ok) {
            pass++;
            BackportCore.LOGGER.info("SELFTEST PASS {} ({})", name, detail);
        } else {
            fail(name, detail);
        }
        return ok;
    }

    public static boolean check(String name, boolean ok) {
        return check(name, ok, "");
    }

    public static void fail(String name, Object detail) {
        fail++;
        BackportCore.LOGGER.error("SELFTEST FAIL {} ({})", name, detail);
    }

    SelfTestRunner() {
        STEPS.clear();
        wanted().forEach(SelfTest::schedule);
    }

    /** The tests of the groups in {@code -Dbackportcore.selftest.only}, or all that run by default. */
    private static List<SelfTest> wanted() {
        String only = System.getProperty("backportcore.selftest.only", "");
        if (only.isEmpty()) {
            return SelfTestGroups.byDefault();
        }
        List<SelfTest> wanted = new ArrayList<SelfTest>();
        for (String group : only.split(",")) {
            List<SelfTest> tests = SelfTestGroups.tests(group.trim());
            if (tests == null) {
                fail("unknown self-test group", group);
            } else {
                wanted.addAll(tests);
            }
        }
        // It reads the packs again in an open world, which no other test may run after.
        if (wanted.removeAll(Collections.singleton(SelfTest.DATA_STRUCTURE_AUTHORS))) {
            wanted.add(SelfTest.DATA_STRUCTURE_AUTHORS);
        }
        return wanted;
    }

    private boolean repeating;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.done) {
            return;
        }
        this.tick++;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        while (this.next < STEPS.size() && this.tick >= this.lastRun + (this.repeating ? 1 : STEPS.get(this.next).delay)) {
            Scheduled step = STEPS.get(this.next++);
            this.lastRun = this.tick;
            again = false;
            try {
                step.body.run(world);
            } catch (Throwable t) {
                again = false;
                fail("step " + step.name + " threw", t.toString());
                BackportCore.LOGGER.error("SELFTEST step {} threw", step.name, t);
            }
            this.repeating = again;
            if (again) {
                this.next--;
                break;
            }
        }
        if (this.next >= STEPS.size()) {
            this.done = true;
            BackportCore.LOGGER.info("SELFTEST DONE pass={} fail={}", pass, fail);
            server.initiateShutdown();
        }
    }
}
