package com.exiledradio.backportcore.selftest.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.vex.client.VexLook;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityVex;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;

/**
 * Dev only, environment variable {@code BACKPORTCORE_VEXSHOTS=<look>} ({@code 1} for 1.19.4) with {@code runClient
 * -Pselftest=all}: vexes (vex.client) in a flat creative world, idle and charging, with a sword and empty-handed, first
 * at that look (1.19.3's model with Core's 1.19 textures), then with Core's textures off (1.12.2's renderer and
 * textures). Saves {@code screenshots/vex-<look>-<modern|classic>-<scene>.png} and quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientVexShots {

    private static final String WORLD = "bc-vex-shots";

    public static boolean active() {
        return System.getenv("BACKPORTCORE_VEXSHOTS") != null;
    }

    /** The look asked for: the variable's value, or 1.19.4 (Wild Update's newest) for {@code 1}. */
    private static String look() {
        String v = System.getenv("BACKPORTCORE_VEXSHOTS");
        return v == null || v.equals("1") ? VexLook.EMPTY_HANDS_POSE : v;
    }

    public static void register() {
        Presentation.requestLook(look());
        MinecraftForge.EVENT_BUS.register(new ClientVexShots());
    }

    private static final class Scene {
        final String name;
        final List<Consumer<WorldServer>> spawns = new ArrayList<Consumer<WorldServer>>();
        double camX;
        double camY;
        double camZ;
        float yaw;
        float pitch;

        Scene(String name) {
            this.name = name;
        }
    }

    private final List<Scene> scenes = new ArrayList<Scene>();
    private int stage = -1;
    private int ticks;
    private int scene;
    private boolean modern = true;
    private String shot;
    private int frames;

    private static final int Y = 4;

    private ClientVexShots() {
        Scene idle = new Scene("idle");
        idle.spawns.add(w -> vex(w, 0.0, 0.0, -90.0F, true, false));
        idle.spawns.add(w -> vex(w, 1.6, 0.0, -90.0F, false, false));
        idle.spawns.add(w -> vex(w, 3.2, 0.0, 0.0F, true, false));
        idle.spawns.add(w -> vex(w, 4.8, 0.0, 180.0F, true, false));
        camera(idle, 2.4, -3.6, 0.0F, 8.0F);
        this.scenes.add(idle);

        Scene charging = new Scene("charging");
        charging.spawns.add(w -> vex(w, 0.0, 0.0, -90.0F, true, true));
        charging.spawns.add(w -> vex(w, 1.6, 0.0, -90.0F, false, true));
        charging.spawns.add(w -> vex(w, 3.2, 0.0, 0.0F, true, true));
        charging.spawns.add(w -> vex(w, 4.8, 0.0, 0.0F, false, true));
        camera(charging, 2.4, -3.6, 0.0F, 8.0F);
        this.scenes.add(charging);

        Scene close = new Scene("close");
        close.spawns.add(w -> vex(w, 0.0, 0.0, -30.0F, true, false));
        close.spawns.add(w -> vex(w, 1.1, 0.0, 20.0F, true, true));
        camera(close, 0.5, -1.8, 0.0F, 6.0F);
        this.scenes.add(close);
    }

    private static void camera(Scene s, double x, double z, float yaw, float pitch) {
        s.camX = x + 0.5;
        s.camY = Y + 0.6;
        s.camZ = z;
        s.yaw = yaw;
        s.pitch = pitch;
    }

    private static EntityVex vex(WorldServer w, double x, double z, float yaw, boolean sword, boolean charging) {
        EntityVex v = new EntityVex(w);
        v.setLocationAndAngles(x + 0.5, Y + 0.6, z + 0.5, yaw, 0.0F);
        v.rotationYawHead = yaw;
        v.renderYawOffset = yaw;
        NBTTagCompound tag = new NBTTagCompound();
        v.writeEntityToNBT(tag);
        tag.setBoolean("NoAI", true);
        tag.setBoolean("Silent", true);
        tag.setBoolean("PersistenceRequired", true);
        v.readEntityFromNBT(tag);
        v.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, sword ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
        v.setCharging(charging);
        w.spawnEntity(v);
        return v;
    }

    private String prefix() {
        return "vex-" + look() + "-" + (this.modern ? "modern" : "classic") + "-";
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot != null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            step(mc);
        } catch (Exception e) {
            BackportCore.LOGGER.error("VEX SHOTS stage " + this.stage, e);
            mc.shutdown();
        }
    }

    private void step(Minecraft mc) throws Exception {
        switch (this.stage) {
            case -1:
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().equals(
                        "com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding$Screen")) {
                    // 1.19.4's first-start onboarding waits for a key: Continue, as ClientLookShots does.
                    com.exiledradio.backportcore.presentation.option.OptionStore.put(
                            com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding.STORE_KEY, "false");
                    mc.displayGuiScreen(new GuiMainMenu());
                    break;
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60 && (mc.displayWidth != 1600 || mc.displayHeight != 900)) {
                    size(mc, 1600, 900);
                    this.ticks = 0;
                } else if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60) {
                    FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                    mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    WorldSettings settings = new WorldSettings(20261201L, GameType.CREATIVE, false, false, WorldType.FLAT);
                    mc.launchIntegratedServer(WORLD, WORLD, settings);
                    this.stage = 0;
                    this.ticks = 0;
                }
                break;
            case 0:
                if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 40) {
                    MinecraftServer server = mc.getIntegratedServer();
                    server.addScheduledTask(() -> {
                        WorldServer w = server.getWorld(0);
                        w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
                        w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
                        w.setWorldTime(6000L);
                        // The scenes' chunks load around the player before anything spawns there.
                        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
                        p.connection.setPlayerLocation(8.0, Y + 1.0, -8.0, 0.0F, 12.0F);
                    });
                    aboveDevForge(mc);
                    mc.gameSettings.hideGUI = true;
                    mc.gameSettings.fovSetting = 70.0F;
                    BackportCore.LOGGER.info("VEX SHOTS textures look {}, 1.19.3 vexes {}", Presentation.newest(LookArea.TEXTURES), VexLook.active());
                    this.stage = 5;
                    this.scene = 0;
                    this.ticks = 0;
                }
                break;
            case 5:
                if (this.ticks > 60) {
                    this.stage = 1;
                }
                break;
            case 1:
                place(mc, this.scenes.get(this.scene));
                this.stage = 2;
                this.ticks = 0;
                break;
            case 2:
                if (this.ticks > 40 && seen(mc) >= this.scenes.get(this.scene).spawns.size() || this.ticks > 400) {
                    this.shot = prefix() + this.scenes.get(this.scene).name;
                    this.frames = 0;
                    this.scene++;
                    if (this.scene >= this.scenes.size()) {
                        this.stage = 3;
                    } else {
                        this.stage = 1;
                    }
                    this.ticks = 0;
                }
                break;
            case 3:
                if (this.modern) {
                    this.modern = false;
                    // As the textures switch on the Look & Feel page does.
                    com.exiledradio.backportcore.CoreConfig.textures.modernTextures = false;
                    com.exiledradio.backportcore.client.ModernTextures.sync();
                    mc.refreshResources();
                    BackportCore.LOGGER.info("VEX SHOTS textures look {}, 1.19.3 vexes {}", Presentation.newest(LookArea.TEXTURES), VexLook.active());
                    this.scene = 0;
                    this.stage = 1;
                    this.ticks = 0;
                } else {
                    BackportCore.LOGGER.info("VEX SHOTS DONE");
                    mc.shutdown();
                    this.stage = 4;
                }
                break;
            default:
                break;
        }
    }

    private static int seen(Minecraft mc) {
        int n = 0;
        for (Entity e : mc.world.loadedEntityList) {
            n += e instanceof EntityVex ? 1 : 0;
        }
        return n;
    }

    private static void size(Minecraft mc, int w, int h) {
        try {
            org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(w, h));
            java.lang.reflect.Method resize = net.minecraftforge.fml.common.ObfuscationReflectionHelper.findMethod(
                    Minecraft.class, "func_71370_a", void.class, int.class, int.class);
            resize.invoke(mc, w, h);
        } catch (Exception e) {
            BackportCore.LOGGER.error("VEX SHOTS resize", e);
        }
    }

    /** Dev only: Forge's merged jar holds every vanilla asset above Core's packs (ClientTextureTests). */
    @SuppressWarnings("unchecked")
    private static void aboveDevForge(Minecraft mc) throws Exception {
        List<net.minecraft.client.resources.IResourcePack> packs = (List<net.minecraft.client.resources.IResourcePack>)
                net.minecraftforge.fml.relauncher.ReflectionHelper.findField(Minecraft.class, "defaultResourcePacks", "field_110449_ao").get(mc);
        net.minecraft.client.resources.IResourcePack modern = null;
        net.minecraft.client.resources.IResourcePack forge = null;
        for (net.minecraft.client.resources.IResourcePack p : packs) {
            if ((BackportCore.MOD_ID + ":modern").equals(p.getPackName())) {
                modern = p;
            } else if (p.getPackName().endsWith(":Minecraft Forge")) {
                forge = p;
            }
        }
        if (modern != null && forge != null) {
            packs.remove(modern);
            packs.add(packs.indexOf(forge) + 1, modern);
            mc.refreshResources();
        }
    }

    private void place(Minecraft mc, Scene s) {
        MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> {
            WorldServer w = server.getWorld(0);
            for (Entity e : new ArrayList<Entity>(w.loadedEntityList)) {
                if (e instanceof EntityVex) {
                    w.removeEntityDangerously(e);
                }
            }
            for (Consumer<WorldServer> spawn : s.spawns) {
                spawn.accept(w);
            }
            EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
            p.capabilities.isFlying = true;
            p.sendPlayerAbilities();
            p.connection.setPlayerLocation(s.camX, s.camY, s.camZ, s.yaw, s.pitch);
        });
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (++this.frames < 10) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        int vexes = 0;
        for (Entity e : mc.world.loadedEntityList) {
            vexes += e instanceof EntityVex ? 1 : 0;
        }
        String served = "?";
        try {
            net.minecraft.client.resources.IResource r = mc.getResourceManager().getResource(new ResourceLocation("textures/entity/illager/vex.png"));
            java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(r.getInputStream());
            served = r.getResourcePackName() + " " + im.getWidth() + "x" + im.getHeight();
        } catch (java.io.IOException e) {
            served = e.toString();
        }
        BackportCore.LOGGER.info("VEX SHOT {} at {} {} {} yaw {}: {} vexes, vex.png from {}", this.shot, mc.player.posX, mc.player.posY,
                mc.player.posZ, mc.player.rotationYaw, vexes, served);
        this.shot = null;
    }
}
