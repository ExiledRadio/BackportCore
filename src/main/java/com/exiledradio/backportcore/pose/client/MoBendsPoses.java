package com.exiledradio.backportcore.pose.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.asm.MoBendsPosesTransformer;
import com.exiledradio.backportcore.pose.Pose;
import com.exiledradio.backportcore.pose.Poses;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Patch P437: a player who swims, crawls or spins is drawn by Core with Mo' Bends installed, as without it.
 *
 * <p>Mo' Bends puts its own jointed parts in the player's model and layers. For the one draw they are taken out by its own
 * {@code Mutator.demutate} and put back afterwards as they were. Its {@code EntityBender.deapplyMutation} would throw them
 * away: with a swimmer and a walker in one picture they would be made anew every frame, and their buffers are never freed.
 */
public final class MoBendsPoses {

    private static Boolean works;
    private static Object registry;
    private static Method bender;
    private static Method mutator;
    private static Method demutate;

    private static final Map<Class<?>, Field[]> PARTS = new HashMap<Class<?>, Field[]>();
    /** Mo' Bends' parts that are out of a renderer right now. */
    private static Out out;

    private static final class Out {
        RenderLivingBase<?> renderer;
        ModelBase model;
        Object[] parts;
        List<LayerRenderer<?>> layers;
    }

    private MoBendsPoses() {
    }

    /** @return true if Core draws this player although Mo' Bends is installed: in, or on the way in or out of, a pose Mo' Bends does not know */
    static boolean draws(EntityPlayer player, float partialTicks) {
        if (works == null) {
            String state = Asm.state(MoBendsPosesTransformer.PATCH);
            if (state == null) {
                return false; // Mo' Bends has not loaded its handler yet
            }
            works = "applied".equals(state);
        }
        if (!works || !Poses.active()) {
            return false;
        }
        Pose pose = Poses.get(player);
        return pose == Pose.SWIMMING || pose == Pose.SPIN_ATTACK || Poses.swimAmount(player, partialTicks) > 0.0F;
    }

    /** From Mo' Bends' handler before a mob or player is drawn. @return true if Mo' Bends is to leave this one alone */
    public static boolean takes(RenderLivingEvent.Pre<?> event) {
        putBack();
        if (!(event.getEntity() instanceof EntityPlayer) || !draws((EntityPlayer) event.getEntity(), event.getPartialRenderTick())) {
            return false;
        }
        try {
            takeOut(event.getEntity(), event.getRenderer());
        } catch (ReflectiveOperationException | RuntimeException e) {
            putBack();
            works = false;
            BackportCore.LOGGER.warn("Mo' Bends draws swimmers and crawlers its own way: its player model could not be changed back", e);
            return false;
        }
        GlStateManager.pushMatrix(); // popped by the handler after the draw
        return true;
    }

    private static void takeOut(Object entity, RenderLivingBase<?> renderer) throws ReflectiveOperationException {
        if (registry == null) {
            Class<?> r = Class.forName("goblinbob.mobends.core.bender.EntityBenderRegistry");
            bender = r.getMethod("getForEntity", EntityLivingBase.class);
            mutator = Class.forName("goblinbob.mobends.core.bender.EntityBender").getMethod("getMutator", RenderLivingBase.class);
            demutate = Class.forName("goblinbob.mobends.core.mutators.Mutator").getMethod("demutate", RenderLivingBase.class);
            registry = r.getField("instance").get(null);
        }
        Object b = bender.invoke(registry, entity);
        Object m = b == null ? null : mutator.invoke(b, renderer);
        if (m == null) {
            return; // it has not touched this renderer yet
        }
        Out o = new Out();
        o.renderer = renderer;
        o.model = renderer.getMainModel();
        Field[] fields = parts(o.model.getClass());
        o.parts = new Object[fields.length];
        for (int i = 0; i < fields.length; i++) {
            o.parts[i] = fields[i].get(o.model);
        }
        o.layers = new ArrayList<LayerRenderer<?>>(layers(renderer));
        out = o;
        demutate.invoke(m, renderer);
    }

    /** After the draw, or before the next one when the draw was called off: Mo' Bends' parts as they were. */
    static void putBack() {
        Out o = out;
        if (o == null) {
            return;
        }
        out = null;
        try {
            Field[] fields = parts(o.model.getClass());
            for (int i = 0; i < fields.length; i++) {
                fields[i].set(o.model, o.parts[i]);
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Backport Core: cannot put back Mo' Bends' player model", e);
        }
        List<LayerRenderer<?>> now = layers(o.renderer);
        now.clear();
        now.addAll(o.layers);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<LayerRenderer<?>> layers(RenderLivingBase<?> renderer) {
        return (List<LayerRenderer<?>>) (List) ObfuscationReflectionHelper.getPrivateValue(RenderLivingBase.class, (RenderLivingBase) renderer,
                "field_177097_h");
    }

    private static Field[] parts(Class<?> model) {
        Field[] known = PARTS.get(model);
        if (known == null) {
            List<Field> found = new ArrayList<Field>();
            for (Class<?> c = model; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (f.getType() == ModelRenderer.class && !Modifier.isStatic(f.getModifiers()) && !Modifier.isFinal(f.getModifiers())) {
                        f.setAccessible(true);
                        found.add(f);
                    }
                }
            }
            known = found.toArray(new Field[0]);
            PARTS.put(model, known);
        }
        return known;
    }
}
