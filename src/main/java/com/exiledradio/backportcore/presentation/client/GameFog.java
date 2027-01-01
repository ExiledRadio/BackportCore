package com.exiledradio.backportcore.presentation.client;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;

/**
 * The fixed fog as it is set now, from the game's own notes in {@code GlStateManager}. Asking the graphics driver instead
 * makes the game wait for it: a few such questions a frame cost a tenth of the frame rate with OptiFine.
 */
@SideOnly(Side.CLIENT)
final class GameFog {

    private static final Object STATE = read(ReflectionHelper.findField(GlStateManager.class, "fogState", "field_179155_g"), null);
    private static final Field MODE = field(STATE, "mode", "field_179047_b");
    private static final Field START = field(STATE, "start", "field_179045_d");
    private static final Field END = field(STATE, "end", "field_179046_e");
    private static final Object SWITCH = read(field(STATE, "fog", "field_179049_a"), STATE);
    private static final Field SWITCHED_ON = field(SWITCH, "currentState", "field_179201_b");

    private GameFog() {
    }

    /** @return true while there is fog and it is linear: the open air's */
    static boolean isLinear() {
        try {
            return SWITCHED_ON.getBoolean(SWITCH) && MODE.getInt(STATE) == GL11.GL_LINEAR;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e); // cannot happen: findField opened it
        }
    }

    static float start() {
        return number(START);
    }

    static float end() {
        return number(END);
    }

    private static float number(Field field) {
        try {
            return field.getFloat(STATE);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e); // cannot happen: findField opened it
        }
    }

    private static Field field(Object owner, String... names) {
        return ReflectionHelper.findField(owner.getClass(), names);
    }

    private static Object read(Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e); // cannot happen: findField opened it
        }
    }
}
