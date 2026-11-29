package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.PanoramaChoice;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * {@code /panorama [size]}, a client command: the six faces of a title-screen panorama from where the camera is, as
 * 1.13's {@code Minecraft.grabPanoramixScreenshot} takes them (the camera held, the view turned per face, one frame
 * each, at a FOV of 90 into a square buffer), with no HUD, hand or block outline. They are saved as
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
            if (event.phase != TickEvent.Phase.END || pending == 0) {
                return;
            }
            int size = pending;
            pending = 0;
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world == null || mc.player == null) {
                return;
            }
            try {
                File dir = capture(mc, size);
                PanoramaRenderer.resetChoice();
                mc.player.sendMessage(new TextComponentTranslation("commands.backportcore.panorama.saved", folderLink(dir)));
            } catch (Exception e) {
                BackportCore.LOGGER.error("/panorama: the panorama could not be saved", e);
                TextComponentTranslation failed = new TextComponentTranslation("commands.backportcore.panorama.failed", String.valueOf(e.getMessage()));
                failed.getStyle().setColor(TextFormatting.RED);
                mc.player.sendMessage(failed);
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void fov(EntityViewRenderEvent.FOVModifier event) {
            if (capturing) {
                event.setFOV(90.0F);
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
        private static java.lang.reflect.Method instance;
        @Nullable
        private static java.lang.reflect.Method schedule;
        @Nullable
        private static java.lang.reflect.Method complete;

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
    static net.minecraft.util.text.ITextComponent folderLink(File dir) {
        File game = Minecraft.getMinecraft().gameDir;
        String shown = dir.getAbsolutePath();
        try {
            shown = game.getCanonicalFile().toPath().relativize(dir.getCanonicalFile().toPath()).toString();
        } catch (java.io.IOException | IllegalArgumentException e) {
            // A folder outside the game folder keeps its full path.
        }
        net.minecraft.util.text.ITextComponent link = new net.minecraft.util.text.TextComponentString(shown);
        link.getStyle().setUnderlined(true)
                .setClickEvent(new net.minecraft.util.text.event.ClickEvent(net.minecraft.util.text.event.ClickEvent.Action.OPEN_FILE,
                        dir.getAbsolutePath()))
                .setHoverEvent(new net.minecraft.util.text.event.HoverEvent(net.minecraft.util.text.event.HoverEvent.Action.SHOW_TEXT,
                        new net.minecraft.util.text.TextComponentString(dir.getAbsolutePath())));
        return link;
    }

    /** @return the folder the six faces were saved in */
    static File capture(Minecraft mc, int size) throws Exception {
        if (!OpenGlHelper.isFramebufferEnabled()) {
            throw new IllegalStateException("framebuffers are off (Video Settings: Use VBOs / Fast Render)");
        }
        File dir = PanoramaChoice.folder();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IllegalStateException("cannot create " + dir);
        }
        Entity camera = mc.getRenderViewEntity();
        float yaw = camera.rotationYaw;
        float pitch = camera.rotationPitch;
        float prevYaw = camera.prevRotationYaw;
        float prevPitch = camera.prevRotationPitch;
        int width = mc.displayWidth;
        int height = mc.displayHeight;
        int view = mc.gameSettings.thirdPersonView;
        boolean hideGui = mc.gameSettings.hideGUI;
        boolean bobbing = mc.gameSettings.viewBobbing;
        Framebuffer main = mc.getFramebuffer();
        Framebuffer target = new Framebuffer(size, size, true);
        try {
            capturing = true;
            mc.gameSettings.thirdPersonView = 0;
            mc.gameSettings.hideGUI = true;
            mc.gameSettings.viewBobbing = false;
            // The world draws at the window's size into the window's buffer: both are the square one for now.
            ReflectionHelper.setPrivateValue(Minecraft.class, mc, target, "framebuffer", "field_147124_at");
            mc.displayWidth = size;
            mc.displayHeight = size;
            for (int face = 0; face < 6; face++) {
                // 1.13's order: front, right, back, left, up, down.
                switch (face) {
                    case 0:
                        camera.rotationYaw = yaw;
                        camera.rotationPitch = 0.0F;
                        break;
                    case 1:
                        camera.rotationYaw = (yaw + 90.0F) % 360.0F;
                        camera.rotationPitch = 0.0F;
                        break;
                    case 2:
                        camera.rotationYaw = (yaw + 180.0F) % 360.0F;
                        camera.rotationPitch = 0.0F;
                        break;
                    case 3:
                        camera.rotationYaw = (yaw - 90.0F) % 360.0F;
                        camera.rotationPitch = 0.0F;
                        break;
                    case 4:
                        camera.rotationYaw = yaw;
                        camera.rotationPitch = -90.0F;
                        break;
                    default:
                        camera.rotationYaw = yaw;
                        camera.rotationPitch = 90.0F;
                        break;
                }
                camera.prevRotationYaw = camera.rotationYaw;
                camera.prevRotationPitch = camera.rotationPitch;
                // Chunks this face sees for the first time are built before the frame that is kept. An unbuilt chunk
                // hides everything behind it from 1.12.2's visibility search, so the search reaches further each frame
                // as the builders finish: draw until nothing has been waiting for a while (at most 10 seconds).
                long until = System.currentTimeMillis() + 10_000L;
                int quiet = 0;
                Object sodium = SodiumRenderer.instance();
                while (quiet < 15 && System.currentTimeMillis() < until) {
                    target.bindFramebuffer(true);
                    mc.renderGlobal.setDisplayListEntitiesDirty();
                    SodiumRenderer.scheduleTerrainUpdate(sodium);
                    mc.entityRenderer.renderWorld(1.0F, System.nanoTime() + 50_000_000L);
                    boolean done = sodium != null ? SodiumRenderer.isTerrainRenderComplete(sodium) : mc.renderGlobal.hasNoChunkUpdates();
                    quiet = done ? quiet + 1 : 0;
                    Thread.sleep(20L);
                }
                BufferedImage image = ScreenShotHelper.createScreenshot(size, size, target);
                ImageIO.write(image, "png", new File(dir, "panorama_" + face + ".png"));
            }
        } finally {
            capturing = false;
            camera.rotationYaw = yaw;
            camera.rotationPitch = pitch;
            camera.prevRotationYaw = prevYaw;
            camera.prevRotationPitch = prevPitch;
            mc.gameSettings.thirdPersonView = view;
            mc.gameSettings.hideGUI = hideGui;
            mc.gameSettings.viewBobbing = bobbing;
            ReflectionHelper.setPrivateValue(Minecraft.class, mc, main, "framebuffer", "field_147124_at");
            mc.displayWidth = width;
            mc.displayHeight = height;
            target.deleteFramebuffer();
            main.bindFramebuffer(true);
            GlStateManager.viewport(0, 0, width, height);
        }
        return dir;
    }
}
