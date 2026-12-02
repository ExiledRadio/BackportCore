package com.exiledradio.backportcore.attribute.client;

import com.exiledradio.backportcore.attribute.CoreAttributes;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The client half of the attributes: a scaled mob or player drawn at its scale (about its feet, as today's
 * {@code LivingEntityRenderer} scales the pose stack), its name tag kept at today's height and size, and the hooks
 * patches PA9 (entity reach) and PA10 (sneaking speed) call. In an inventory screen's preview a scaled player is
 * drawn at its usual size, as today's inventory divides by the scale.
 */
@SideOnly(Side.CLIENT)
public final class AttributeClient {

    /** One entry per living entity being drawn: its scale and where, or {@link #NONE}. */
    private static final Deque<double[]> DRAWING = new ArrayDeque<double[]>();
    private static final double[] NONE = new double[0];

    private AttributeClient() {
    }

    public static void preInit() {
        MinecraftForge.EVENT_BUS.register(new AttributeClient());
    }

    private static void scaleAbout(double[] d) {
        GlStateManager.translate(d[1], d[2], d[3]);
        GlStateManager.scale(d[0], d[0], d[0]);
        GlStateManager.translate(-d[1], -d[2], -d[3]);
    }

    // Last, and only when nothing cancelled the drawing: Post comes only for a Pre that went through.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void preRender(RenderLivingEvent.Pre<EntityLivingBase> event) {
        float scale = CoreAttributes.scale(event.getEntity());
        if (scale == 1.0F || !Minecraft.getMinecraft().getRenderManager().isRenderShadow()) {
            DRAWING.push(NONE); // inventory previews draw with shadows off
            return;
        }
        double[] d = {scale, event.getX(), event.getY(), event.getZ()};
        DRAWING.push(d);
        GlStateManager.pushMatrix();
        scaleAbout(d);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void postRender(RenderLivingEvent.Post<EntityLivingBase> event) {
        double[] d = DRAWING.poll();
        if (d != null && d != NONE) {
            GlStateManager.popMatrix();
        }
    }

    /** The name tag: 1.12.2 puts it above the box, which is already scaled, so it is drawn unscaled. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void preName(RenderLivingEvent.Specials.Pre<EntityLivingBase> event) {
        double[] d = DRAWING.peek();
        if (d != null && d != NONE) {
            GlStateManager.popMatrix();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void postName(RenderLivingEvent.Specials.Post<EntityLivingBase> event) {
        double[] d = DRAWING.peek();
        if (d != null && d != NONE) {
            GlStateManager.pushMatrix();
            scaleAbout(d);
        }
    }

    // -- patch hooks ---------------------------------------------------------------------------------------------

    /** PA10: the share of movement kept while sneaking, 1.12.2's 0.3 in {@code MovementInputFromOptions}. */
    public static double sneakingSpeed(double vanilla) {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.player == null ? vanilla : CoreAttributes.value(mc.player, CoreAttributes.SNEAKING_SPEED);
    }

    /** PA9: the player's entity reach in {@code EntityRenderer.getMouseOver} (1.12.2's 3, and 6 in creative). */
    public static double entityReach(double vanilla) {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.player == null ? vanilla : CoreAttributes.value(mc.player, CoreAttributes.ENTITY_INTERACTION_RANGE);
    }

    /**
     * PA9: {@code getMouseOver}'s "extended reach" (creative's): also when the entity reach is past the block reach,
     * so entities are looked for that far.
     */
    public static boolean extendedReach(boolean vanilla) {
        Minecraft mc = Minecraft.getMinecraft();
        if (vanilla || mc.player == null || mc.playerController == null) {
            return vanilla;
        }
        return entityReach(3.0D) > mc.playerController.getBlockReachDistance();
    }
}
