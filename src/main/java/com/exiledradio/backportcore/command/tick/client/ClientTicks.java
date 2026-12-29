package com.exiledradio.backportcore.command.tick.client;

import com.exiledradio.backportcore.command.tick.TickHooks;
import com.exiledradio.backportcore.command.tick.TickRateManager;
import com.exiledradio.backportcore.command.tick.Ticks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.crash.CrashReport;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ReportedException;
import net.minecraft.util.Timer;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

import java.lang.reflect.Field;

/**
 * {@code /tick} on the client, as 26.3's client follows the server: the client's {@link TickRateManager} ticks
 * with every unpaused client tick, the game's timer runs at the server's rate when it is slower than 20 per second
 * ({@code Minecraft.getTickTargetMillis}), and while frozen, what 26.3 holds still holds still: entities and block
 * entities (P39, shared with the server), particles, ambient particles, the clock and the day (P40), and each
 * frozen entity and every block entity draws at the end of its last tick ({@code DeltaTracker}'s partial tick
 * of 1 for them, P40), so nothing jitters between ticks.
 *
 * <p>26.3 asks for the tick length every frame ({@code DeltaTracker.Timer.advanceGameTime}), so with no world (the
 * title screen and its menus) the game is back at 20 per second on the very next frame; this does the same at the
 * start of every frame. And 26.3 gives a screen its mouse and keys every frame (GLFW callbacks), where 1.12.2 does
 * it once a tick ({@code GuiScreen.handleInput} in {@code runTick}): while the client ticks slower than 20 per
 * second, an open screen also gets its input every frame, so menus answer as fast as ever.
 */
public final class ClientTicks {

    private static final float DEFAULT_TICK_MILLIS = 50.0F;
    private static Field tickLength;
    private static Timer timer;
    /** The tick length this class set last; the game's own timer starts at 50 ms. */
    private static float setMillis = DEFAULT_TICK_MILLIS;

    private ClientTicks() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new ClientTicks.Events());
        TickHooks.paused = () -> Minecraft.getMinecraft().isGamePaused();
    }

    /** A packet's work, on the client thread. */
    public static void schedule(Runnable task) {
        Minecraft.getMinecraft().addScheduledTask(task);
    }

    /** 26.3's {@code Minecraft.getTickTargetMillis(50)}: never faster than 20 per second, and 50 ms while frozen. */
    public static float tickTargetMillis(boolean inWorld, TickRateManager manager) {
        if (inWorld && manager.runsNormally()) {
            return Math.max(DEFAULT_TICK_MILLIS, manager.millisecondsPerTick());
        }
        return DEFAULT_TICK_MILLIS;
    }

    /** The game timer's tick length now (for the client self-test). */
    public static float timerTickLength() {
        try {
            return tickLength().getFloat(timer());
        } catch (ReflectiveOperationException e) {
            return Float.NaN;
        }
    }

    private static Timer timer() {
        if (timer == null) {
            timer = ObfuscationReflectionHelper.getPrivateValue(Minecraft.class, Minecraft.getMinecraft(), "field_71428_T");
        }
        return timer;
    }

    private static Field tickLength() {
        if (tickLength == null) {
            tickLength = ObfuscationReflectionHelper.findField(Timer.class, "field_194149_e");
        }
        return tickLength;
    }

    /** Whether an open screen gets its input every frame: only while the client ticks slower than 20 per second. */
    public static boolean screenInputEachFrame(boolean inWorld, boolean screenOpen, TickRateManager manager) {
        return screenOpen && tickTargetMillis(inWorld, manager) > DEFAULT_TICK_MILLIS;
    }

    /**
     * The start of every frame: the timer's tick length for the state now, and while the client ticks slower than
     * 20 per second, the open screen's mouse and keys ({@code runTick}'s {@code handleInput}, with its crash report).
     */
    static void frame() {
        syncTimer();
        Minecraft mc = Minecraft.getMinecraft();
        GuiScreen screen = mc.currentScreen;
        if (screenInputEachFrame(mc.world != null, screen != null, Ticks.client())) {
            try {
                screen.handleInput();
            } catch (Throwable t) {
                CrashReport report = CrashReport.makeCrashReport(t, "Updating screen events");
                report.makeCategory("Affected screen").addCrashSection("Screen name", screen.getClass().getCanonicalName());
                throw new ReportedException(report);
            }
            // A screen closed, or a world left, by that input: the tick length for the new state.
            syncTimer();
        }
    }

    /**
     * Sets the timer when the server's tick rate changes it, and only then: at the same rate the tick length may be
     * another mod's. ReplayMod pauses a replay with an endless tick and plays it faster or slower with another one.
     */
    static void syncTimer() {
        Minecraft mc = Minecraft.getMinecraft();
        float target = tickTargetMillis(mc.world != null, Ticks.client());
        if (target == setMillis) {
            return;
        }
        setMillis = target;
        try {
            tickLength().setFloat(timer(), target);
        } catch (ReflectiveOperationException ignored) {
            // A timer this mod cannot reach keeps vanilla's 20 per second.
        }
    }

    // ---- P40 hooks ---------------------------------------------------------------------------------------------

    private static boolean frozen() {
        return !Ticks.client().runsNormally();
    }

    /** {@code effectRenderer.updateEffects()} in {@code Minecraft.runTick}: particles wait while frozen. */
    public static void updateParticles(ParticleManager particles) {
        if (!frozen()) {
            particles.updateEffects();
        } else {
            settle(particles);
        }
    }

    private static Field fxLayers;
    private static Field[] settleFields;
    private static boolean settleBroken;

    /**
     * 26.3 draws a frozen game's particles where they stopped. 1.12.2 draws each between its last two places by the
     * frame's partial tick, so a particle moving when the game froze went back and forth over the same few frames
     * (Dynamic Trees' potion sparkles, falling leaves). Each particle's last place becomes where it is now: it holds
     * still, and the camera, which still moves, keeps its own partial tick.
     */
    @SuppressWarnings("unchecked")
    private static void settle(ParticleManager particles) {
        if (settleBroken) {
            return;
        }
        try {
            if (fxLayers == null) {
                fxLayers = ObfuscationReflectionHelper.findField(ParticleManager.class, "field_78876_b");
                String[][] pairs = {{"field_187123_c", "field_187126_f"}, {"field_187124_d", "field_187127_g"},
                        {"field_187125_e", "field_187128_h"}, {"field_190015_G", "field_190014_F"}};
                settleFields = new Field[pairs.length * 2];
                for (int i = 0; i < pairs.length; i++) {
                    settleFields[i * 2] = ObfuscationReflectionHelper.findField(net.minecraft.client.particle.Particle.class, pairs[i][0]);
                    settleFields[i * 2 + 1] = ObfuscationReflectionHelper.findField(net.minecraft.client.particle.Particle.class, pairs[i][1]);
                }
            }
            java.util.ArrayDeque<net.minecraft.client.particle.Particle>[][] layers =
                    (java.util.ArrayDeque<net.minecraft.client.particle.Particle>[][]) fxLayers.get(particles);
            for (java.util.ArrayDeque<net.minecraft.client.particle.Particle>[] layer : layers) {
                for (java.util.ArrayDeque<net.minecraft.client.particle.Particle> queue : layer) {
                    for (net.minecraft.client.particle.Particle p : queue) {
                        settleFields[0].setDouble(p, settleFields[1].getDouble(p));
                        settleFields[2].setDouble(p, settleFields[3].getDouble(p));
                        settleFields[4].setDouble(p, settleFields[5].getDouble(p));
                        settleFields[6].setFloat(p, settleFields[7].getFloat(p));
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            settleBroken = true;
            com.exiledradio.backportcore.BackportCore.LOGGER.warn("Frozen particles keep 1.12.2's drawing between ticks", e);
        }
    }

    /** {@code world.doVoidFogParticles(x, y, z)} (26.3's {@code animateTick}): ambient particles wait while frozen. */
    public static void animateTick(WorldClient world, int x, int y, int z) {
        if (!frozen()) {
            world.doVoidFogParticles(x, y, z);
        }
    }

    /** {@code setTotalWorldTime} in {@code WorldClient.tick}: the clock waits while frozen (26.3's {@code tickTime}). */
    public static void setTotalWorldTime(World world, long time) {
        if (!frozen()) {
            world.setTotalWorldTime(time);
        }
    }

    /** {@code setWorldTime} in {@code WorldClient.tick}. */
    public static void setWorldTime(World world, long time) {
        if (!frozen()) {
            world.setWorldTime(time);
        }
    }

    /** The head of {@code RenderManager.renderEntityStatic}: a frozen entity draws where its last tick left it. */
    public static float entityPartialTicks(Entity entity, float partialTicks) {
        return Ticks.client().isEntityFrozen(entity) ? 1.0F : partialTicks;
    }

    /** The head of {@code TileEntityRendererDispatcher.render(te, partialTicks, destroyStage)}. */
    public static float tilePartialTicks(TileEntity tile, float partialTicks) {
        return frozen() ? 1.0F : partialTicks;
    }

    public static final class Events {

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.START) {
                return;
            }
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world == null) {
                // No level, no level's manager (26.3 makes a new one with each ClientLevel).
                if (Ticks.client().tickrate() != 20.0F || Ticks.client().isFrozen() || !Ticks.client().runsNormally()) {
                    Ticks.client().reset();
                }
            } else if (!mc.isGamePaused()) {
                Ticks.client().tick();
            }
            syncTimer();
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onRenderTick(TickEvent.RenderTickEvent event) {
            if (event.phase == TickEvent.Phase.START) {
                frame();
            }
        }

        @SubscribeEvent
        public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
            schedule(() -> {
                Ticks.client().reset();
                syncTimer();
            });
        }
    }
}
