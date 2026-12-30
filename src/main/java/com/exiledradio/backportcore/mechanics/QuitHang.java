package com.exiledradio.backportcore.mechanics;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;

import com.exiledradio.backportcore.BackportCore;

import java.util.concurrent.FutureTask;

/**
 * 1.12.2's freeze on Save and Quit to Title, gone in later versions: the client hands the local game's server a task
 * and waits for it ({@code IntegratedServer.initiateShutdown}), but the server, told by the player's lost connection,
 * may stop in that very tick and never look at its tasks again. A long last tick makes it likely. The stopped server
 * does what is left in its queue, so the client goes on.
 *
 * @since 1.9.0
 */
public final class QuitHang {

    /** For the self-test: tasks done after the server stopped. */
    private static volatile int late;

    private QuitHang() {
    }

    /** On the server's thread, once the server has stopped running. */
    public static void serverStopped(MinecraftServer server) {
        if (server == null || server.isDedicatedServer()) {
            return;
        }
        synchronized (server.futureTaskQueue) {
            FutureTask<?> task;
            while ((task = server.futureTaskQueue.poll()) != null) {
                late++;
                Util.runTask(task, BackportCore.LOGGER);
            }
        }
    }

    public static int late() {
        return late;
    }
}
