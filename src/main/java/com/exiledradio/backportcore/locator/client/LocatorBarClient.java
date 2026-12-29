package com.exiledradio.backportcore.locator.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.hud.HudCompat;
import com.exiledradio.backportcore.locator.LocatorBar;
import com.exiledradio.backportcore.locator.LocatorMath;
import com.exiledradio.backportcore.presentation.Feature;
import com.exiledradio.backportcore.presentation.Features;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 1.21.6's locator bar, the client's half ({@code LocatorBarRenderer}, {@code Gui.nextContextualInfoState}): while the
 * server sends waypoints, the experience bar's place shows the bar instead, with each other player as a dot 60 degrees
 * either side of the view, smaller with distance, colored by team or by id, with an arrow when the player is above or
 * below the screen. Gaining experience shows the experience bar again for 100 ticks; charging a horse jump shows the
 * jump bar. On with a 1.21.6 or later backport installed, or by Core's {@code features.locatorBar} setting
 * ({@link Feature#LOCATOR_BAR}). Since Core 1.5.0.
 */
@SideOnly(Side.CLIENT)
public final class LocatorBarClient {

    private static final String LOOK = "look/1.21.6/textures/gui/sprites/hud/";
    private static final ResourceLocation BACKGROUND = new ResourceLocation(BackportCore.MOD_ID, LOOK + "locator_bar_background.png");
    private static final ResourceLocation ARROW_UP = new ResourceLocation(BackportCore.MOD_ID, LOOK + "locator_bar_arrow_up.png");
    private static final ResourceLocation ARROW_DOWN = new ResourceLocation(BackportCore.MOD_ID, LOOK + "locator_bar_arrow_down.png");
    private static final ResourceLocation[] DOTS = new ResourceLocation[LocatorMath.SPRITES];

    static {
        for (int i = 0; i < DOTS.length; i++) {
            DOTS[i] = new ResourceLocation(BackportCore.MOD_ID, LOOK + "locator_bar_dot/default_" + i + ".png");
        }
    }

    /** The waypoints the server sent last, in its order. */
    private static volatile List<LocatorBar.Waypoint> waypoints = Collections.emptyList();
    /** For the client self-test and a look in game: frames the bar was drawn, and dots drawn on the last one. */
    private static volatile int frames;
    private static volatile int lastDots;

    /** The server answered the last subscribe (a set of waypoints arrived). */
    private static volatile boolean answered;
    private int askedAt;
    @Nullable
    private NetHandlerPlayClient subscribedOn;
    private boolean subscribed;
    /** {@code LocalPlayer.experienceDisplayStartTick}: MIN_VALUE before the first experience packet, then the tick of the last change. */
    private int experienceStart = Integer.MIN_VALUE;
    private float lastExperience = Float.NaN;
    @Nullable
    private EntityPlayer trackedPlayer;

    private static Method fovModifier;

    private LocatorBarClient() {
    }

    /** From Core's client pre-init. */
    public static void init() {
        LocatorBar.setWaypointHandler(list -> Minecraft.getMinecraft().addScheduledTask(() -> {
            answered = true;
            waypoints = list;
        }));
        MinecraftForge.EVENT_BUS.register(new LocatorBarClient());
    }

    /** @return true while the bar is on: Core's setting, else with a 1.21.6 or later backport installed */
    public static boolean enabled() {
        return Features.on(Feature.LOCATOR_BAR, () -> Presentation.installedNewest().isAtLeast("1.21.6"));
    }

    /** For the client self-test: waypoints as if the server sent them. */
    public static void setWaypointsForTests(List<LocatorBar.Waypoint> list) {
        waypoints = new ArrayList<LocatorBar.Waypoint>(list);
    }

    /** @return the waypoints held now */
    public static List<LocatorBar.Waypoint> waypoints() {
        return waypoints;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        NetHandlerPlayClient connection = mc.getConnection();
        if (connection == null || mc.player == null) {
            return;
        }
        boolean want = enabled();
        if (connection != this.subscribedOn || want != this.subscribed) {
            // A new connection starts unsubscribed on the server; only an ask that changes something is sent.
            if (want || connection == this.subscribedOn) {
                LocatorBar.subscribe(want);
                this.askedAt = mc.player.ticksExisted;
            }
            answered = false;
            this.subscribedOn = connection;
            this.subscribed = want;
            if (!want) {
                waypoints = Collections.emptyList();
            }
        }
        // An ask sent while the connection was still being set up can be lost: ask again until the server answers.
        if (want && !answered && Math.abs(mc.player.ticksExisted - this.askedAt) >= 100) {
            LocatorBar.subscribe(true);
            this.askedAt = mc.player.ticksExisted;
        }
        // LocalPlayer.setExperienceValues: a change of progress restarts the 100 ticks, except the first one set.
        if (mc.player != this.trackedPlayer) {
            this.trackedPlayer = mc.player;
            // A respawn or a new dimension is a new level, with no waypoints until the server sends them.
            waypoints = Collections.emptyList();
            this.experienceStart = Integer.MIN_VALUE;
            this.lastExperience = Float.NaN;
        }
        float xp = mc.player.experience;
        if (Float.isNaN(this.lastExperience)) {
            this.lastExperience = xp;
        } else if (xp != this.lastExperience) {
            this.lastExperience = xp;
            this.experienceStart = this.experienceStart == Integer.MIN_VALUE ? Integer.MIN_VALUE + 1 : mc.player.ticksExisted;
        }
    }

    @SubscribeEvent
    public void disconnected(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        waypoints = Collections.emptyList();
    }

    /** @return true while the bar takes the experience bar's place ({@code nextContextualInfoState}) */
    private boolean showing(Minecraft mc) {
        // A HUD mod that draws its own experience bar (Better UX, RPG-Hud) keeps it: no second bar over it.
        if (waypoints.isEmpty() || !enabled() || mc.player == null
                || HudCompat.stepsAside(HudCompat.Bar.EXPERIENCE)) {
            return false;
        }
        boolean experience = mc.playerController.gameIsSurvivalOrAdventure();
        return !(experience && this.experienceStart + 100 > mc.player.ticksExisted);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void overlay(RenderGameOverlayEvent.Pre event) {
        RenderGameOverlayEvent.ElementType type = event.getType();
        if (type != RenderGameOverlayEvent.ElementType.EXPERIENCE && type != RenderGameOverlayEvent.ElementType.JUMPBAR || event.isCanceled()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (!showing(mc)) {
            return;
        }
        // willPrioritizeJumpInfo: a horse jump being charged keeps the jump bar.
        if (type == RenderGameOverlayEvent.ElementType.JUMPBAR && mc.player.getHorseJumpPower() > 0.0F) {
            return;
        }
        event.setCanceled(true);
        int width = event.getResolution().getScaledWidth();
        int height = event.getResolution().getScaledHeight();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        int left = (width - 182) / 2;
        int top = height - 24 - 5;
        background(mc, left, top);
        if (mc.playerController.gameIsSurvivalOrAdventure() && mc.player.experienceLevel > 0) {
            level(mc.fontRenderer, mc.player.experienceLevel, width, height);
        }
        lastDots = dots(mc, width, top, event.getPartialTicks());
        frames++;
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(Gui.ICONS);
    }

    /** {@code hud/locator_bar_background}: a 12 by 5 nine-slice (5 at each side) drawn 182 wide, its middle tiled. */
    private static void background(Minecraft mc, int left, int top) {
        mc.getTextureManager().bindTexture(BACKGROUND);
        Gui.drawModalRectWithCustomSizedTexture(left, top, 0, 0, 5, 5, 12, 5);
        for (int x = 5; x < 177; x += 2) {
            Gui.drawModalRectWithCustomSizedTexture(left + x, top, 5, 0, Math.min(2, 177 - x), 5, 12, 5);
        }
        Gui.drawModalRectWithCustomSizedTexture(left + 177, top, 7, 0, 5, 5, 12, 5);
    }

    /** {@code ContextualBarRenderer.renderExperienceLevel}, as 1.12.2 draws it. */
    private static void level(FontRenderer font, int level, int width, int height) {
        String text = Integer.toString(level);
        int x = (width - font.getStringWidth(text)) / 2;
        int y = height - 24 - 9 - 2;
        font.drawString(text, x + 1, y, 0);
        font.drawString(text, x - 1, y, 0);
        font.drawString(text, x, y + 1, 0);
        font.drawString(text, x, y - 1, 0);
        font.drawString(text, x, y, 0x80FF20);
    }

    /** @return the dots drawn */
    private static int dots(Minecraft mc, int width, int top, float partialTicks) {
        Entity camera = mc.getRenderViewEntity();
        if (camera == null || mc.world == null) {
            return 0;
        }
        double cx = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partialTicks;
        double cy = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partialTicks + camera.getEyeHeight();
        double cz = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partialTicks;
        float yaw = camera.prevRotationYaw + (camera.rotationYaw - camera.prevRotationYaw) * partialTicks;
        float pitch = camera.prevRotationPitch + (camera.rotationPitch - camera.prevRotationPitch) * partialTicks;
        if (mc.gameSettings.thirdPersonView == 2) {
            yaw += 180.0F;
            pitch = -pitch;
        }
        float fov = fov(mc, partialTicks);
        int middle = (int) Math.ceil((width - 9) / 2.0F);
        int drawn = 0;
        for (LocatorBar.Waypoint w : waypoints) {
            if (w.id.equals(camera.getUniqueID())) {
                continue;
            }
            double degrees;
            float distance;
            LocatorMath.Pitch arrow;
            switch (w.type) {
                case BLOCK: {
                    double[] at = blockPosition(mc, w, partialTicks);
                    degrees = LocatorMath.yawToCamera(yaw, LocatorMath.degreesOf(cx, cz, at[0], at[2]));
                    double dx = camera.posX - (w.x + 0.5);
                    double dy = camera.posY - (w.y + 0.5);
                    double dz = camera.posZ - (w.z + 0.5);
                    distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    arrow = LocatorMath.point(cx, cy, cz, yaw, pitch, fov, at[0], at[1], at[2]);
                    break;
                }
                case CHUNK: {
                    // getMiddleBlockPosition at the camera's height, the block's center.
                    double mx = w.x * 16 + 8.5;
                    double mz = w.z * 16 + 8.5;
                    degrees = LocatorMath.yawToCamera(yaw, LocatorMath.degreesOf(cx, cz, mx, mz));
                    double dx = camera.posX - mx;
                    double dy = camera.posY - (Math.floor(camera.posY) + 0.5);
                    double dz = camera.posZ - mz;
                    distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    arrow = LocatorMath.horizon(pitch, fov);
                    break;
                }
                default:
                    degrees = LocatorMath.yawToCamera(yaw, (float) Math.toDegrees(w.angle));
                    distance = Float.POSITIVE_INFINITY;
                    arrow = LocatorMath.horizon(pitch, fov);
            }
            if (!LocatorMath.onBar(degrees)) {
                continue;
            }
            int x = middle + LocatorMath.offset(degrees);
            int color = LocatorMath.color(w.id, w.color);
            GlStateManager.color((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, (color >>> 24) / 255.0F);
            mc.getTextureManager().bindTexture(DOTS[LocatorMath.sprite(distance)]);
            Gui.drawModalRectWithCustomSizedTexture(x, top - 2, 0, 0, 9, 9, 9, 9);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            if (arrow != LocatorMath.Pitch.NONE) {
                // The arrows' animation: frame 0 for 10 ticks, frame 1 for 4.
                int frame = mc.ingameGUI.getUpdateCounter() % 14 < 10 ? 0 : 1;
                mc.getTextureManager().bindTexture(arrow == LocatorMath.Pitch.DOWN ? ARROW_DOWN : ARROW_UP);
                Gui.drawModalRectWithCustomSizedTexture(x + 1, top + (arrow == LocatorMath.Pitch.DOWN ? 6 : -6), 0, frame * 5, 7, 5, 7, 10);
            }
            drawn++;
        }
        return drawn;
    }

    /** {@code Vec3iWaypoint.position}: the player's eyes while it is loaded within 3 blocks of the waypoint, else the block's center. */
    private static double[] blockPosition(Minecraft mc, LocatorBar.Waypoint w, float partialTicks) {
        EntityPlayer p = mc.world.getPlayerEntityByUUID(w.id);
        if (p != null) {
            int bx = MathHelper.floor(p.posX);
            int by = MathHelper.floor(p.posY);
            int bz = MathHelper.floor(p.posZ);
            if (Math.abs(bx - w.x) + Math.abs(by - w.y) + Math.abs(bz - w.z) <= 3) {
                return new double[] {p.lastTickPosX + (p.posX - p.lastTickPosX) * partialTicks,
                        p.lastTickPosY + (p.posY - p.lastTickPosY) * partialTicks + p.getEyeHeight(),
                        p.lastTickPosZ + (p.posZ - p.lastTickPosZ) * partialTicks};
            }
        }
        return new double[] {w.x + 0.5, w.y + 0.5, w.z + 0.5};
    }

    /** {@code GameRenderer.getFov(camera, partialTick, true)}: 1.12.2's {@code getFOVModifier}, with the FOV setting. */
    private static float fov(Minecraft mc, float partialTicks) {
        try {
            if (fovModifier == null) {
                fovModifier = ReflectionHelper.findMethod(EntityRenderer.class, "getFOVModifier", "func_78481_a", float.class, boolean.class);
            }
            return (Float) fovModifier.invoke(mc.entityRenderer, partialTicks, true);
        } catch (Exception e) {
            return mc.gameSettings.fovSetting; // another mod changed the method: the option's own value, without sprinting or water
        }
    }

    /** For Core's self-tests: {@link #frames}. */
    public static int framesForTests() {
        return frames;
    }

    /** For Core's self-tests: {@link #lastDots}. */
    public static int lastDotsForTests() {
        return lastDots;
    }
}
