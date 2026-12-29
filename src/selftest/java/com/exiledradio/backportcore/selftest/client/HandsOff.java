package com.exiledradio.backportcore.selftest.client;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.InputImplementation;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * A test client runs on the desktop of someone who is at work there: it never holds the mouse, never moves it and never
 * hears it. Everything of the game, Forge and the mods goes through LWJGL's one input implementation, which this stands
 * before. A client where that fails does not go on.
 */
public final class HandsOff {

    private static Field field;
    private static int kept;

    private HandsOff() {
    }

    public static void start() {
        try {
            field = Mouse.class.getDeclaredField("implementation");
            field.setAccessible(true);
            put();
            if (!(Proxy.isProxyClass(field.get(null).getClass()))) {
                throw new IllegalStateException("not in place");
            }
            System.out.println("SCRIPT the mouse is left alone");
        } catch (Throwable t) {
            System.out.println("SCRIPT the mouse can not be left alone, so this client ends: " + t);
            Runtime.getRuntime().halt(3);
        }
        FMLCommonHandler.instance().bus().register(new HandsOff());
    }

    /** A window made anew has a new implementation. */
    private static void put() throws IllegalAccessException {
        final Object real = field.get(null);
        if (real == null || Proxy.isProxyClass(real.getClass())) {
            return;
        }
        ((InputImplementation) real).grabMouse(false);
        field.set(null, Proxy.newProxyInstance(HandsOff.class.getClassLoader(), new Class<?>[] {InputImplementation.class}, (p, m, a) -> {
            String n = m.getName();
            if (n.equals("grabMouse") || n.equals("setCursorPosition")) {
                if (kept++ % 500 == 0) {
                    System.out.println("SCRIPT the mouse was to be held or moved, and was not: " + kept);
                }
                return null;
            }
            if (n.equals("readMouse")) {
                return null;
            }
            if (n.equals("pollMouse")) {
                IntBuffer at = (IntBuffer) a[0];
                for (int i = at.position(); i < at.limit(); i++) {
                    at.put(i, 0);
                }
                ByteBuffer buttons = (ByteBuffer) a[1];
                for (int i = buttons.position(); i < buttons.limit(); i++) {
                    buttons.put(i, (byte) 0);
                }
                return null;
            }
            try {
                return m.invoke(real, a);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }));
    }

    @SubscribeEvent
    public void tick(TickEvent.RenderTickEvent e) throws IllegalAccessException {
        put();
    }
}
