package com.exiledradio.backportcore.light.client;

import com.exiledradio.backportcore.light.LightEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * The client half of Core's light engine ({@link LightEngine}, {@code lighting.client}): the client's world gets its
 * own engine, worked a little each frame and each tick on the client thread. A burst of block changes (a large fill,
 * an explosion) spreads its light work over several frames, {@link #FRAME_NANOS} at most each, instead of stalling one
 * frame (Alfheim #20); nothing runs while the game is paused. Light changes reach the renderer through {@code
 * notifyLightSet}, which redraws the render chunks on both sides of the block, so light carries across render-chunk
 * boundaries (Alfheim #40).
 */
public final class LightEngineClient {

    /** The most light work a frame does once it has done one batch. */
    static final long FRAME_NANOS = 4_000_000L;

    private LightEngineClient() {
    }

    public static void init() {
        if (LightEngine.active()) {
            MinecraftForge.EVENT_BUS.register(new LightEngineClient());
        }
    }

    /**
     * Joining from the menu: the world is built before the game holds it. A world built while the game already has one
     * (another dimension, or a mod's preview world) waits for {@link #tick} to see it in the game.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void worldLoad(WorldEvent.Load event) {
        if (event.getWorld() instanceof WorldClient && Minecraft.getMinecraft().world == null) {
            LightEngine.clientWorld(event.getWorld());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void worldUnload(WorldEvent.Unload event) {
        if (event.getWorld() == Minecraft.getMinecraft().world) {
            LightEngine.clientWorld(null);
        }
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            this.work();
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        LightShapes.forget();
        if (event.phase == TickEvent.Phase.START) {
            WorldClient world = Minecraft.getMinecraft().world;
            if (world != this.seen) {
                this.seen = world;
                LightEngine.clientWorld(world);
            }
        } else {
            this.work();
        }
    }

    private WorldClient seen;

    private void work() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.isGamePaused()) {
            return;
        }
        LightEngine.clientFrame(FRAME_NANOS);
    }
}
