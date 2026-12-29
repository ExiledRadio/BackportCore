package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.PanoramaChoice;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * {@code /panorama [size]}, a client command: the six faces of a title-screen panorama from where the camera is, in
 * 1.13's {@code Minecraft.grabPanoramixScreenshot} order (front, right, back, left, up, down), at a FOV of 90 with no
 * HUD, hand or block outline. Unlike vanilla's, each face is the game's own frames: the camera holds that direction
 * while the game draws normally until the terrain has caught up, then the centered square of the window is kept (the
 * FOV is vertical, so that square is exactly 90 by 90). Whatever draws the world (Celeritas, OptiFine, shaders) draws
 * the faces too; a buffer drawn in one frame got only the sky from Celeritas, whose chunk list follows the frames. They are saved as
 * {@code panorama_0.png} to {@code panorama_5.png} in {@code config/backportcore/panorama/}, where the title screen
 * reads the custom panorama from. Since Core 1.5.0.
 */
@SideOnly(Side.CLIENT)
public final class PanoramaCapture {

    public static final int DEFAULT_SIZE = 1024;
    public static final int MIN_SIZE = 16;
    public static final int MAX_SIZE = 4096;

    /** The size asked for, until the next frame takes it; 0 when none is waiting. */
    private static int pending;
    /** True while the six frames are drawn. */
    private static boolean capturing;

    private PanoramaCapture() {
    }

    /** The command. */
    public static final class Command extends CommandBase {

        @Override
        public String getName() {
            return "panorama";
        }

        @Override
        public String getUsage(ICommandSender sender) {
            return "commands.backportcore.panorama.usage";
        }

        @Override
        public int getRequiredPermissionLevel() {
            return 0;
        }

        @Override
        public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
            return true;
        }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            int size = args.length > 0 ? parseInt(args[0], MIN_SIZE, MAX_SIZE) : DEFAULT_SIZE;
            if (Minecraft.getMinecraft().world == null || Minecraft.getMinecraft().getRenderViewEntity() == null) {
                return;
            }
            pending = size;
            sender.sendMessage(new TextComponentTranslation("commands.backportcore.panorama.saving", size, size,
                    folderLink(PanoramaChoice.folder())));
        }

        @Override
        public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos pos) {
            return args.length == 1 ? getListOfStringsMatchingLastWord(args, Arrays.asList("512", "1024", "2048")) : Collections.<String>emptyList();
        }
    }

    /** Takes a waiting capture at the end of a frame, and keeps the hand, outline and FOV out of it. */
    public static final class Events {

        @SubscribeEvent
        public void renderTick(TickEvent.RenderTickEvent event) {
            Minecraft mc = Minecraft.getMinecraft();
            if (session == null) {
                // Started once the chat the command was typed in has closed.
                if (event.phase == TickEvent.Phase.START && pending != 0 && mc.currentScreen == null
                        && mc.world != null && mc.getRenderViewEntity() != null) {
                    session = new Session(mc, pending);
                    pending = 0;
                }
                return;
            }
            try {
                if (mc.world == null || mc.getRenderViewEntity() != session.camera) {
                    throw new IllegalStateException("left the world");
                }
                if (event.phase == TickEvent.Phase.START) {
                    session.aim(mc);
                } else if (session.frame(mc)) {
                    File dir = session.end(mc);
                    session = null;
                    PanoramaRenderer.resetChoice();
                    mc.player.sendMessage(new TextComponentTranslation("commands.backportcore.panorama.saved", folderLink(dir)));
                }
            } catch (Exception e) {
                session.end(mc);
                session = null;
                BackportCore.LOGGER.error("/panorama: the panorama could not be saved", e);
                if (mc.player != null) {
                    TextComponentTranslation failed = new TextComponentTranslation("commands.backportcore.panorama.failed", String.valueOf(e.getMessage()));
                    failed.getStyle().setColor(TextFormatting.RED);
                    mc.player.sendMessage(failed);
                }
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void fov(EntityViewRenderEvent.FOVModifier event) {
            if (capturing) {
                event.setFOV(90.0F);
            }
        }

        /**
         * First person, {@code EntityRenderer.orientCamera} puts the camera 0.05 behind the eye along the view
         * ({@code translate(0, 0, 0.05)}) just before this event, so each face would be taken from a different point:
         * close blocks then jump at the seams (a beam a block or two away by some 15 pixels in 1024). Undone here,
         * before the turns, so all six faces share the eye as their one center.
         */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void eye(EntityViewRenderEvent.CameraSetup event) {
            if (capturing && Minecraft.getMinecraft().gameSettings.thirdPersonView == 0
                    && !(event.getEntity() instanceof EntityLivingBase
                            && ((EntityLivingBase) event.getEntity()).isPlayerSleeping())) {
                GlStateManager.translate(0.0F, 0.0F, -0.05F);
            }
        }

        @SubscribeEvent
        public void hand(RenderHandEvent event) {
            if (capturing) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public void outline(DrawBlockHighlightEvent event) {
            if (capturing) {
                event.setCanceled(true);
            }
        }
    }

    /**
     * Celeritas (and other Sodium ports) draw the terrain with a renderer of their own, whose list of visible chunks is
     * kept from frame to frame and only searched again when it is told to; vanilla's {@code hasNoChunkUpdates} is then
     * always true. Each face asks it to search again ({@code scheduleTerrainUpdate}) and waits for
     * {@code isTerrainRenderComplete}, as Sodium's own panorama support does. By reflection: none of them is needed.
     */
    static final class SodiumRenderer {

        private static final String[] HOLDERS = {"org.taumc.celeritas.impl.render.terrain.CeleritasWorldRenderer"};
        private static boolean looked;
        @Nullable
        private static Method instance;
        @Nullable
        private static Method schedule;
        @Nullable
        private static Method complete;

        @Nullable
        static Object instance() {
            if (!looked) {
                looked = true;
                for (String name : HOLDERS) {
                    try {
                        Class<?> c = Class.forName(name);
                        instance = c.getMethod("instanceNullable");
                        schedule = c.getMethod("scheduleTerrainUpdate");
                        complete = c.getMethod("isTerrainRenderComplete");
                        break;
                    } catch (ReflectiveOperationException | LinkageError e) {
                        instance = null;
                    }
                }
            }
            try {
                return instance == null ? null : instance.invoke(null);
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }

        static void scheduleTerrainUpdate(@Nullable Object renderer) {
            if (renderer != null) {
                try {
                    schedule.invoke(renderer);
                } catch (ReflectiveOperationException e) {
                    // Drawn as it is.
                }
            }
        }

        static boolean isTerrainRenderComplete(Object renderer) {
            try {
                return (Boolean) complete.invoke(renderer);
            } catch (ReflectiveOperationException e) {
                return true;
            }
        }
    }

    /**
     * The folder as vanilla's screenshot message names its file: underlined, opening it on a click. Shown from the game
     * folder ({@code config/backportcore/panorama}), the full path on hover.
     */
    static ITextComponent folderLink(File dir) {
        File game = Minecraft.getMinecraft().gameDir;
        String shown = dir.getAbsolutePath();
        try {
            shown = game.getCanonicalFile().toPath().relativize(dir.getCanonicalFile().toPath()).toString();
        } catch (IOException | IllegalArgumentException e) {
            // A folder outside the game folder keeps its full path.
        }
        ITextComponent link = new TextComponentString(shown);
        link.getStyle().setUnderlined(true)
                .setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE,
                        dir.getAbsolutePath()))
                .setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        new TextComponentString(dir.getAbsolutePath())));
        return link;
    }

    /** @return true while a {@code /panorama} is waiting to start or taking its faces */
    public static boolean busy() {
        return pending != 0 || session != null;
    }

    /** The capture in progress, or null. */
    @Nullable
    private static Session session;

    /**
     * One {@code /panorama}: six faces, each held over the game's own frames until the terrain is drawn (at least 20
     * frames, then 10 in a row with no chunk waiting; at most 600), the camera turned back every frame in case the mouse
     * moved it. Waits while a screen is open (the frames then have the screen in them).
     */
    static final class Session {

        final int size;
        final Entity camera;
        final float yaw;
        final float pitch;
        final float prevYaw;
        final float prevPitch;
        final int view;
        final boolean hideGui;
        final boolean bobbing;
        final File dir;
        @Nullable
        final Object sodium;
        int face;
        int frames;
        int quiet;

        Session(Minecraft mc, int size) {
            this.size = size;
            this.camera = mc.getRenderViewEntity();
            this.yaw = this.camera.rotationYaw;
            this.pitch = this.camera.rotationPitch;
            this.prevYaw = this.camera.prevRotationYaw;
            this.prevPitch = this.camera.prevRotationPitch;
            this.view = mc.gameSettings.thirdPersonView;
            this.hideGui = mc.gameSettings.hideGUI;
            this.bobbing = mc.gameSettings.viewBobbing;
            this.dir = PanoramaChoice.folder();
            this.sodium = SodiumRenderer.instance();
            capturing = true;
            mc.gameSettings.thirdPersonView = 0;
            mc.gameSettings.hideGUI = true;
            mc.gameSettings.viewBobbing = false;
        }

        /** Before the frame: this face's direction. */
        void aim(Minecraft mc) {
            float y;
            float p = 0.0F;
            switch (this.face) {
                case 1:
                    y = this.yaw + 90.0F;
                    break;
                case 2:
                    y = this.yaw + 180.0F;
                    break;
                case 3:
                    y = this.yaw - 90.0F;
                    break;
                case 4:
                    y = this.yaw;
                    p = -90.0F;
                    break;
                case 5:
                    y = this.yaw;
                    p = 90.0F;
                    break;
                default:
                    y = this.yaw;
                    break;
            }
            this.camera.rotationYaw = y % 360.0F;
            this.camera.rotationPitch = p;
            this.camera.prevRotationYaw = this.camera.rotationYaw;
            this.camera.prevRotationPitch = p;
            mc.gameSettings.hideGUI = true;
            SodiumRenderer.scheduleTerrainUpdate(this.sodium);
        }

        /** After the frame: keeps this face once the terrain has caught up. @return true when all six are saved */
        boolean frame(Minecraft mc) throws Exception {
            if (mc.currentScreen != null) {
                this.frames = 0;
                this.quiet = 0;
                return false;
            }
            this.frames++;
            boolean done = this.sodium != null ? SodiumRenderer.isTerrainRenderComplete(this.sodium) : mc.renderGlobal.hasNoChunkUpdates();
            this.quiet = done ? this.quiet + 1 : 0;
            if (this.frames < 600 && (this.frames < 20 || this.quiet < 10)) {
                return false;
            }
            if (!this.dir.isDirectory() && !this.dir.mkdirs()) {
                throw new IllegalStateException("cannot create " + this.dir);
            }
            int w = mc.displayWidth;
            int h = mc.displayHeight;
            BufferedImage window = ScreenShotHelper.createScreenshot(w, h, mc.getFramebuffer());
            int side = Math.min(w, h);
            BufferedImage square = window.getSubimage((w - side) / 2, (h - side) / 2, side, side);
            BufferedImage out = new BufferedImage(this.size, this.size, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(square, 0, 0, this.size, this.size, null);
            g.dispose();
            ImageIO.write(out, "png", new File(this.dir, "panorama_" + this.face + ".png"));
            this.face++;
            this.frames = 0;
            this.quiet = 0;
            return this.face == 6;
        }

        /** Puts the camera and settings back. @return the folder the faces were saved in */
        File end(Minecraft mc) {
            capturing = false;
            this.camera.rotationYaw = this.yaw;
            this.camera.rotationPitch = this.pitch;
            this.camera.prevRotationYaw = this.prevYaw;
            this.camera.prevRotationPitch = this.prevPitch;
            mc.gameSettings.thirdPersonView = this.view;
            mc.gameSettings.hideGUI = this.hideGui;
            mc.gameSettings.viewBobbing = this.bobbing;
            return this.dir;
        }
    }
}
