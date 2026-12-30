package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.command.tick.ServerTickRateManager;
import com.exiledradio.backportcore.command.tick.Ticks;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 1.21.5's {@code GameTestTicker}: ticks every running test once per server tick, after the worlds and players (today's
 * {@code tickChildren} order: the end of the server tick here), and not while {@code /tick freeze} holds the game.
 * Since Core 1.8.0.
 */
public final class GameTestTicker {

    public static final GameTestTicker SINGLETON = new GameTestTicker();

    private final Collection<GameTestInfo> testInfos = new CopyOnWriteArrayList<GameTestInfo>();
    @Nullable
    private GameTestRunner runner;
    private State state = State.IDLE;

    private GameTestTicker() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(SINGLETON);
    }

    public void add(GameTestInfo info) {
        this.testInfos.add(info);
    }

    public void clear() {
        if (this.state != State.IDLE) {
            this.state = State.HALTING;
        } else {
            this.testInfos.clear();
            if (this.runner != null) {
                this.runner.stop();
                this.runner = null;
            }
        }
    }

    void setRunner(GameTestRunner runner) {
        if (this.runner != null) {
            BackportCore.LOGGER.debug("The runner was already set in GameTestTicker");
        }
        this.runner = runner;
    }

    /** @return whether tests are running */
    public boolean running() {
        return !this.testInfos.isEmpty();
    }

    public void tick() {
        if (this.runner == null) {
            return;
        }
        this.state = State.RUNNING;
        for (GameTestInfo info : this.testInfos) {
            info.tick(this.runner);
        }
        this.testInfos.removeIf(GameTestInfo::isDone);
        State was = this.state;
        this.state = State.IDLE;
        if (was == State.HALTING) {
            clear();
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ServerTickRateManager rate = Ticks.server();
        if (rate != null && !rate.runsNormally()) {
            return;
        }
        tick();
    }

    /** Forgets everything when a server stops. */
    public void reset() {
        this.testInfos.clear();
        this.runner = null;
        this.state = State.IDLE;
    }

    enum State {
        IDLE,
        RUNNING,
        HALTING
    }
}
