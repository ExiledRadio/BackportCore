package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.VanillaRevisions;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.IntBuffer;

/**
 * The player in the survival and creative inventories as 1.20.2 draws it ({@link VanillaRevisions#inventoryPreviewClipped},
 * 26.3's {@code InventoryScreen.extractEntityInInventoryFollowsMouse}): in a box, centered on the box by half its
 * bounding box plus 0.0625, looking toward the cursor from the box's center, and clipped to the box. An elytra, a
 * swim or a ride no longer spreads the model over the armor slots and the hotbar. Before 1.20.2 it is 1.12.2's
 * {@code drawEntityOnScreen}, unchanged.
 *
 * <p>Patch P78 sends both screens' {@code GuiInventory.drawEntityOnScreen} calls here with their arguments. The screen's
 * left and top and the mouse come back out of them: the survival inventory passes {@code (i + 51, j + 75, 30,
 * i + 51 - mouseX, j + 25 - mouseY)}, the creative Inventory tab {@code (i + 88, j + 45, 20, i + 88 - mouseX,
 * j + 15 - mouseY)}. Other mods' calls of {@code drawEntityOnScreen} are not patched.
 *
 * <p>Both screens, at any look: off with {@code lookAndFeel.inventoryPlayer}. When drawing the player throws (another
 * mod's {@code RenderPlayerEvent} handler, such as Star Tech 1.1.1's {@code onRenderPlayerPost} with a layer whose model
 * is null), the matrix stack, the entity's rotations and the lighting are put back, the error is logged once and the
 * preview stays off until restart, instead of the game crashing on every inventory frame.
 */
@SideOnly(Side.CLIENT)
public final class InventoryPreview {

    /** 26.3's {@code InventoryScreen.extractBackground}: the box, from the screen's left and top. */
    static final int[] SURVIVAL_BOX = {26, 8, 75, 78};
    /** 26.3's {@code CreativeModeInventoryScreen.extractBackground}, the Inventory tab. */
    static final int[] CREATIVE_BOX = {73, 6, 105, 49};
    /** 1.20.2's {@code yOffset} below half the bounding box. */
    static final float Y_OFFSET = 0.0625F;

    /** For the client self-test: previews drawn by Core's 1.20.2 path. */
    private static volatile int drawn;
    /** For the client self-test: the last box (GUI x0, y0, x1, y1) and its scissor (window pixels x, y, w, h). */
    private static volatile int[] lastBox = new int[0];
    private static volatile int[] lastScissor = new int[0];
    /** For the client self-test: whether the scissor test was on while the model was drawn, and the model's feet (GUI y). */
    private static volatile boolean lastClipped;
    private static volatile float lastFeetY;
    private static volatile float lastHeight;

    private static final IntBuffer BOX = BufferUtils.createIntBuffer(16);

    private InventoryPreview() {
    }

    /** P78, the survival inventory. */
    public static void survival(int posX, int posY, int scale, float mouseX, float mouseY, EntityLivingBase entity) {
        if (!shown()) {
            return;
        }
        Saved saved = new Saved(entity);
        try {
            survivalUnguarded(posX, posY, scale, mouseX, mouseY, entity);
        } catch (RuntimeException | LinkageError e) {
            failed(saved, e);
        }
    }

    /** P78, the creative Inventory tab. */
    public static void creative(int posX, int posY, int scale, float mouseX, float mouseY, EntityLivingBase entity) {
        if (!shown()) {
            return;
        }
        Saved saved = new Saved(entity);
        try {
            creativeUnguarded(posX, posY, scale, mouseX, mouseY, entity);
        } catch (RuntimeException | LinkageError e) {
            failed(saved, e);
        }
    }

    /** Whether the player is drawn in the inventories: the setting on, and no draw has thrown this run. */
    public static boolean shown() {
        return CoreConfig.lookAndFeel.inventoryPlayer && failure == null;
    }

    /** The first error drawing the preview threw this run (the preview is off after it), or null. */
    private static volatile Throwable failure;

    /** For the client self-test: forget a failure, so the preview draws again. */
    public static void clearFailure() {
        failure = null;
    }

    /** What {@code drawEntityOnScreen} changes on the entity and puts back only when it returns. */
    private static final class Saved {
        final EntityLivingBase entity;
        final float yawOffset;
        final float yaw;
        final float pitch;
        final float prevHeadYaw;
        final float headYaw;
        final double motionX;
        final double motionZ;
        final int depth;

        Saved(EntityLivingBase entity) {
            this.entity = entity;
            yawOffset = entity.renderYawOffset;
            yaw = entity.rotationYaw;
            pitch = entity.rotationPitch;
            prevHeadYaw = entity.prevRotationYawHead;
            headYaw = entity.rotationYawHead;
            motionX = entity.motionX;
            motionZ = entity.motionZ;
            depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        }
    }

    /** Puts back what the thrown draw left (its matrices, drawEntityOnScreen's tail, the entity), logs once, stops the preview. */
    private static void failed(Saved saved, Throwable e) {
        EntityLivingBase entity = saved.entity;
        entity.renderYawOffset = saved.yawOffset;
        entity.rotationYaw = saved.yaw;
        entity.rotationPitch = saved.pitch;
        entity.prevRotationYawHead = saved.prevHeadYaw;
        entity.rotationYawHead = saved.headYaw;
        entity.motionX = saved.motionX;
        entity.motionZ = saved.motionZ;
        for (int i = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH); i > saved.depth; i--) {
            GlStateManager.popMatrix();
        }
        Minecraft.getMinecraft().getRenderManager().setRenderShadow(true);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        failure = e;
        BackportCore.LOGGER.error("Drawing the player in the inventory threw at {}. The inventory player preview is off until the game"
                + " restarts. This is usually another mod's player render handler; report it to that mod. To keep it off, turn off"
                + " Look and Feel > Player in Inventory (lookAndFeel.inventoryPlayer).", origin(e), e);
    }

    /** The first stack frame of the innermost cause: where the draw threw. */
    static String origin(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        StackTraceElement[] trace = root.getStackTrace();
        return root.getClass().getName() + (trace.length > 0 ? " in " + trace[0] : "");
    }

    private static void survivalUnguarded(int posX, int posY, int scale, float mouseX, float mouseY, EntityLivingBase entity) {
        if (!VanillaRevisions.inventoryPreviewClipped()) {
            GuiInventory.drawEntityOnScreen(posX, posY, scale, mouseX, mouseY, entity);
            return;
        }
        int left = posX - 51;
        int top = posY - 75;
        draw(left, top, SURVIVAL_BOX, scale, posX - mouseX, posY - 50 - mouseY, entity);
    }

    private static void creativeUnguarded(int posX, int posY, int scale, float mouseX, float mouseY, EntityLivingBase entity) {
        if (!VanillaRevisions.inventoryPreviewClipped()) {
            GuiInventory.drawEntityOnScreen(posX, posY, scale, mouseX, mouseY, entity);
            return;
        }
        int left = posX - 88;
        int top = posY - 45;
        draw(left, top, CREATIVE_BOX, scale, posX - mouseX, posY - 30 - mouseY, entity);
    }

    /** 1.20.2's {@code renderEntityInInventoryFollowsMouse}, with 1.12.2's own drawing of the entity. */
    static void draw(int left, int top, int[] box, int scale, float mouseX, float mouseY, EntityLivingBase entity) {
        int x0 = left + box[0];
        int y0 = top + box[1];
        int x1 = left + box[2];
        int y1 = top + box[3];
        float centerX = (x0 + x1) / 2.0F;
        float centerY = (y0 + y1) / 2.0F;
        float feetY = centerY + (entity.height / 2.0F + Y_OFFSET) * scale;

        Minecraft mc = Minecraft.getMinecraft();
        int factor = new ScaledResolution(mc).getScaleFactor();
        boolean outer = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] restore = null;
        int sx = x0 * factor;
        int sy = mc.displayHeight - y1 * factor;
        int sw = (x1 - x0) * factor;
        int sh = (y1 - y0) * factor;
        if (outer) {
            // GuiGraphics.enableScissor intersects with the scissor already set: a screen that clips keeps clipping.
            BOX.clear();
            GL11.glGetInteger(GL11.GL_SCISSOR_BOX, BOX);
            restore = new int[] {BOX.get(0), BOX.get(1), BOX.get(2), BOX.get(3)};
            int ax = Math.max(sx, restore[0]);
            int ay = Math.max(sy, restore[1]);
            int bx = Math.min(sx + sw, restore[0] + restore[2]);
            int by = Math.min(sy + sh, restore[1] + restore[3]);
            sx = ax;
            sy = ay;
            sw = Math.max(0, bx - ax);
            sh = Math.max(0, by - ay);
        } else {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
        }
        GL11.glScissor(sx, sy, sw, sh);
        lastBox = new int[] {x0, y0, x1, y1};
        lastScissor = new int[] {sx, sy, sw, sh};
        lastClipped = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        lastFeetY = feetY;
        lastHeight = entity.height;
        try {
            GlStateManager.pushMatrix();
            GlStateManager.translate(centerX, feetY, 0.0F);
            // The look follows the cursor from the box's center (1.12.2: from the eyes of a standing player).
            drawFacing(scale, centerX - mouseX, centerY - mouseY, entity);
            GlStateManager.popMatrix();
        } finally {
            if (outer) {
                GL11.glScissor(restore[0], restore[1], restore[2], restore[3]);
            } else {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }
        }
        drawn++;
    }

    /**
     * {@code drawEntityOnScreen} at the origin. A gliding player's roll is the angle between its look and its motion
     * ({@code RenderPlayer.applyRotations}); the preview turns the look to face the screen but not the motion, so the
     * roll followed the way the player faced in the world. The horizontal motion is turned by the same angle for the
     * drawing, so the preview banks as the player does.
     */
    static void drawFacing(int scale, float mouseX, float mouseY, EntityLivingBase entity) {
        double motionX = entity.motionX;
        double motionZ = entity.motionZ;
        if (entity.isElytraFlying()) {
            // drawEntityOnScreen's own yaw for the entity.
            float previewYaw = (float) Math.atan(mouseX / 40.0F) * 40.0F;
            double turn = Math.toRadians(previewYaw - entity.rotationYaw);
            double cos = Math.cos(turn);
            double sin = Math.sin(turn);
            entity.motionX = motionX * cos - motionZ * sin;
            entity.motionZ = motionX * sin + motionZ * cos;
        }
        try {
            GuiInventory.drawEntityOnScreen(0, 0, scale, mouseX, mouseY, entity);
        } finally {
            entity.motionX = motionX;
            entity.motionZ = motionZ;
        }
    }

    /** For Core's self-tests: {@link #drawn}. */
    public static int drawnForTests() {
        return drawn;
    }

    /** For Core's self-tests: {@link #lastBox}. */
    public static int[] lastBoxForTests() {
        return lastBox;
    }

    /** For Core's self-tests: {@link #lastScissor}. */
    public static int[] lastScissorForTests() {
        return lastScissor;
    }

    /** For Core's self-tests: {@link #lastClipped}. */
    public static boolean lastClippedForTests() {
        return lastClipped;
    }

    /** For Core's self-tests: {@link #lastFeetY}. */
    public static float lastFeetYForTests() {
        return lastFeetY;
    }

    /** For Core's self-tests: {@link #lastHeight}. */
    public static float lastHeightForTests() {
        return lastHeight;
    }

    /** For Core's self-tests: {@link #failure}. */
    public static Throwable failureForTests() {
        return failure;
    }
}
