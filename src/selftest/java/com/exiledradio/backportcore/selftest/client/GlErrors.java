package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.KHRDebug;
import org.lwjgl.opengl.KHRDebugCallback;

import java.util.HashSet;
import java.util.Set;

/** The driver's own word on each OpenGL error, with where it came from (Forge's LWJGL 2 only; {@code BACKPORTCORE_PACKFX_DEBUG}). */
public final class GlErrors {

    private static final Set<String> SEEN = new HashSet<String>();

    private GlErrors() {
    }

    static void watch() {
        GL11.glEnable(KHRDebug.GL_DEBUG_OUTPUT);
        GL11.glEnable(KHRDebug.GL_DEBUG_OUTPUT_SYNCHRONOUS);
        GL43.glDebugMessageCallback(new KHRDebugCallback((source, type, id, severity, message) -> {
            if (type != KHRDebug.GL_DEBUG_TYPE_ERROR) {
                return;
            }
            StringBuilder at = new StringBuilder();
            for (StackTraceElement e : new Throwable().getStackTrace()) {
                if (!e.getClassName().startsWith("org.lwjgl") && !e.getClassName().contains("GlErrors") && at.length() < 900) {
                    at.append("\n    ").append(e);
                }
            }
            if (SEEN.add(message + at)) {
                BackportCore.LOGGER.error("PACKFX GLERROR {}{}", message, at);
            }
        }));
    }
}
