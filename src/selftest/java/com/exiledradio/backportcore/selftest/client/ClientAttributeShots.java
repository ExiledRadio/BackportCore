package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.attribute.CoreAttributes;
import com.exiledradio.backportcore.attribute.client.AttributeClient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityHusk;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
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

import java.io.File;
import java.util.ArrayList;

/**
 * Dev only, environment variable {@code BACKPORTCORE_ATTRSHOTS=1} with {@code runClient -Pselftest=all}: the scale
 * attribute drawn on a client (attribute.client.AttributeClient) in a flat creative world. Saves
 * {@code screenshots/attributes-mobs.png} (pigs, villagers and a husk at 1, 2.5, 0.5 and 2), {@code attributes-player-big.png}
 * and {@code attributes-player-small.png} (the player at 2 and 0.5 in third person beside an unscaled villager), logs
 * {@code ATTR CHECK PASS|FAIL} lines for the client side (patches PA9 and PA10, synced boxes and eyes) and quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientAttributeShots {

    private static final String WORLD = "bc-attribute-shots";
    private static final int Y = 4;

    private int stage = -1;
    private int ticks;
    private String shot;
    private int frames;
    private int fails;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_ATTRSHOTS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientAttributeShots());
    }

    private void check(String name, boolean ok, Object detail) {
        if (!ok) {
            this.fails++;
        }
        BackportCore.LOGGER.info("ATTR CHECK {} {} ({})", ok ? "PASS" : "FAIL", name, detail);
    }

    private static <T extends EntityLiving> T mob(WorldServer w, T mob, double x, double z, double scale) {
        mob.setLocationAndAngles(x + 0.5D, Y, z + 0.5D, 180.0F, 0.0F);
        mob.rotationYawHead = 180.0F;
        mob.renderYawOffset = 180.0F;
        NBTTagCompound tag = new NBTTagCompound();
        mob.writeEntityToNBT(tag);
        tag.setBoolean("NoAI", true);
        tag.setBoolean("Silent", true);
        tag.setBoolean("PersistenceRequired", true);
        mob.readEntityFromNBT(tag);
        CoreAttributes.instance(mob, CoreAttributes.SCALE).setBaseValue(scale);
        CoreAttributes.refreshSize(mob);
        w.spawnEntity(mob);
        return mob;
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
            BackportCore.LOGGER.error("ATTR SHOTS stage " + this.stage, e);
            mc.shutdown();
        }
    }

    private void step(Minecraft mc) throws Exception {
        MinecraftServer server = mc.getIntegratedServer();
        switch (this.stage) {
            case -1:
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().equals(
                        "com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding$Screen")) {
                    com.exiledradio.backportcore.presentation.option.OptionStore.put(
                            com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding.STORE_KEY, "false");
                    mc.displayGuiScreen(new GuiMainMenu());
                    break;
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60 && (mc.displayWidth != 1600 || mc.displayHeight != 900)) {
                    org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(1600, 900));
                    net.minecraftforge.fml.common.ObfuscationReflectionHelper.findMethod(Minecraft.class, "func_71370_a",
                            void.class, int.class, int.class).invoke(mc, 1600, 900);
                    this.ticks = 0;
                } else if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60) {
                    FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                    mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261202L, GameType.CREATIVE, false, false, WorldType.FLAT));
                    this.stage = 0;
                    this.ticks = 0;
                }
                break;
            case 0:
                if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 40) {
                    server.addScheduledTask(() -> {
                        WorldServer w = server.getWorld(0);
                        w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
                        w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
                        w.setWorldTime(6000L);
                        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
                        p.capabilities.isFlying = true;
                        p.sendPlayerAbilities();
                        p.connection.setPlayerLocation(7.0D, Y + 2.0D, -9.0D, 0.0F, 8.0F);
                    });
                    mc.gameSettings.hideGUI = true;
                    mc.gameSettings.fovSetting = 70.0F;
                    this.stage = 10;
                    this.ticks = 0;
                }
                break;
            case 10:
                // The scene's chunks load around the player before anything spawns there.
                if (this.ticks > 60) {
                    server.addScheduledTask(() -> {
                        WorldServer w = server.getWorld(0);
                        mob(w, new EntityPig(w), 0.0D, 0.0D, 1.0D);
                        mob(w, new EntityPig(w), 2.5D, 0.0D, 2.5D);
                        mob(w, new EntityVillager(w), 6.5D, 0.0D, 1.0D);
                        mob(w, new EntityVillager(w), 8.5D, 0.0D, 0.5D);
                        mob(w, new EntityHusk(w), 11.5D, 0.0D, 2.0D);
                    });
                    this.stage = 1;
                    this.ticks = 0;
                }
                break;
            case 1:
                if (this.ticks > 80) {
                    checkMobs(mc);
                    this.shot = "attributes-mobs";
                    this.stage = 2;
                    this.ticks = 0;
                }
                break;
            case 2:
                server.addScheduledTask(() -> {
                    WorldServer w = server.getWorld(0);
                    for (Entity e : new ArrayList<Entity>(w.loadedEntityList)) {
                        if (e instanceof EntityLiving) {
                            w.removeEntityDangerously(e);
                        }
                    }
                    mob(w, new EntityVillager(w), 2.0D, 0.0D, 1.0D).rotationYawHead = 180.0F;
                    EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
                    CoreAttributes.instance(p, CoreAttributes.SCALE).setBaseValue(2.0D);
                    p.capabilities.isFlying = false;
                    p.sendPlayerAbilities();
                    p.connection.setPlayerLocation(0.5D, Y, 0.5D, 180.0F, 15.0F);
                });
                mc.gameSettings.thirdPersonView = 2;
                this.stage = 3;
                this.ticks = 0;
                break;
            case 3:
                if (this.ticks > 60) {
                    float eyes = mc.player.getEyeHeight();
                    check("client player at scale 2: 1.2 x 3.6, eyes 3.24", near(mc.player.width, 1.2D) && near(mc.player.height, 3.6D)
                            && near(eyes, 3.24D), mc.player.width + " x " + mc.player.height + ", eyes " + eyes);
                    this.shot = "attributes-player-big";
                    this.stage = 4;
                    this.ticks = 0;
                }
                break;
            case 4:
                server.addScheduledTask(() -> {
                    EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
                    CoreAttributes.instance(p, CoreAttributes.SCALE).setBaseValue(0.5D);
                    CoreAttributes.instance(p, CoreAttributes.SNEAKING_SPEED).setBaseValue(0.8D);
                    CoreAttributes.instance(p, CoreAttributes.ENTITY_INTERACTION_RANGE).setBaseValue(10.0D);
                    p.connection.setPlayerLocation(0.5D, Y, 0.5D, 180.0F, 15.0F);
                });
                this.stage = 5;
                this.ticks = 0;
                break;
            case 5:
                if (this.ticks > 60) {
                    check("client player at scale 0.5: 0.3 x 0.9, eyes 0.81", near(mc.player.width, 0.3D) && near(mc.player.height, 0.9D)
                            && near(mc.player.getEyeHeight(), 0.81D), mc.player.width + " x " + mc.player.height);
                    check("PA10: sneaking_speed 0.8 reaches the sneak input", near(AttributeClient.sneakingSpeed(0.3D), 0.8D),
                            AttributeClient.sneakingSpeed(0.3D));
                    check("PA9: entity range 10 (+2 creative) reaches the pick, past the block reach",
                            near(AttributeClient.entityReach(3.0D), 12.0D) && AttributeClient.extendedReach(false),
                            AttributeClient.entityReach(3.0D));
                    this.shot = "attributes-player-small";
                    this.stage = 6;
                    this.ticks = 0;
                }
                break;
            case 6:
                if (this.ticks > 5) {
                    BackportCore.LOGGER.info("ATTR SHOTS DONE fails={}", this.fails);
                    mc.shutdown();
                    this.stage = 7;
                }
                break;
            default:
                break;
        }
    }

    private void checkMobs(Minecraft mc) {
        check("PA9 and PA10 applied on the client", "applied".equals(Asm.state("PA9")) && "applied".equals(Asm.state("PA10")),
                Asm.state("PA9") + " " + Asm.state("PA10"));
        double[] widths = new double[2];
        int n = 0;
        for (Entity e : mc.world.loadedEntityList) {
            if (e instanceof EntityPig && n < 2) {
                widths[n++] = e.width;
            }
        }
        java.util.Arrays.sort(widths);
        check("client pigs: 0.9 wide and, synced from the server, 2.25 wide", near(widths[0], 0.9D) && near(widths[1], 2.25D),
                widths[0] + " " + widths[1]);
        for (Entity e : mc.world.loadedEntityList) {
            if (e instanceof EntityHusk) {
                check("client husk at scale 2: eyes 3.48", near(((EntityLivingBase) e).getEyeHeight(), 3.48D), ((EntityLivingBase) e).getEyeHeight());
            }
        }
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1.0E-4D;
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (++this.frames < 10) {
            return;
        }
        this.frames = 0;
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BackportCore.LOGGER.info("ATTR SHOT {}", this.shot);
        this.shot = null;
    }
}
