package com.exiledradio.backportcore.selftest.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.horse.client.HorseLook;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.AbstractChestHorse;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityDonkey;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityMule;
import net.minecraft.entity.passive.EntitySkeletonHorse;
import net.minecraft.entity.passive.EntityZombieHorse;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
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
 * Dev only, environment variable {@code BACKPORTCORE_HORSESHOTS=1} with {@code runClient -Pselftest=all}: 1.14's horses
 * (horse.client) in a flat creative world, every coat, every marking, saddles, armor, donkeys and mules with chests,
 * skeleton and zombie horses and babies, first with an author's 1.14 look, then with no look (1.12.2's renderers and
 * textures). Saves {@code screenshots/horse-<look>-<scene>.png} and quits. Leather horse armor is shot when Village &amp;
 * Pillage Backport's item is in the game.
 */
@SideOnly(Side.CLIENT)
public final class ClientHorseShots {

    private static final String WORLD = "bc-horse-shots";

    public static boolean active() {
        return System.getenv("BACKPORTCORE_HORSESHOTS") != null;
    }

    /** The look asked for: the variable's value, or 1.14 for {@code 1}. */
    private static String look() {
        String v = System.getenv("BACKPORTCORE_HORSESHOTS");
        return v == null || v.equals("1") ? HorseLook.VERSION : v;
    }

    public static void register() {
        // As Village & Pillage Backport declares it: 1.14 installed, so the armor is 1.14's layer.
        Presentation.version("1.14");
        Presentation.requestLook(look());
        if (System.getenv("BACKPORTCORE_HORSESHOTS_FOREIGN") != null) {
            // Another mod's mule renderer: the mule keeps 1.12.2's model, and its 1.14 texture is withheld.
            net.minecraftforge.fml.client.registry.RenderingRegistry.registerEntityRenderingHandler(EntityMule.class,
                    m -> new net.minecraft.client.renderer.entity.RenderAbstractHorse(m, 0.92F) {
                    });
        }
        MinecraftForge.EVENT_BUS.register(new ClientHorseShots());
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

    private ClientHorseShots() {
        Scene coats = new Scene("coats");
        for (int i = 0; i < 7; i++) {
            final int coat = i;
            final double x = i * 3.2;
            coats.spawns.add(w -> horse(w, new EntityHorse(w), x, 0, coat, false, null, false));
        }
        camera(coats, 9.6, -10.5, 0.0F, 12.0F);
        this.scenes.add(coats);

        Scene markings = new Scene("markings");
        for (int i = 0; i < 5; i++) {
            final int variant = 3 | i << 8;
            final double x = i * 3.2;
            markings.spawns.add(w -> horse(w, new EntityHorse(w), x, 0, variant, false, null, false));
        }
        camera(markings, 6.4, -8.0, 0.0F, 12.0F);
        this.scenes.add(markings);

        Scene gear = new Scene("gear");
        Item leather = Item.REGISTRY.getObject(new ResourceLocation("villagerbackport", "leather_horse_armor"));
        Item[] armors = {null, Items.IRON_HORSE_ARMOR, Items.GOLDEN_HORSE_ARMOR, Items.DIAMOND_HORSE_ARMOR, leather};
        for (int i = 0; i < armors.length; i++) {
            final Item armor = armors[i];
            final double x = i * 3.2;
            final boolean saddle = i == 0 || i == 3;
            gear.spawns.add(w -> horse(w, new EntityHorse(w), x, 0, 1, saddle, armor, false));
        }
        gear.spawns.add(w -> horse(w, new EntityHorse(w), 16.0, 0, 2, false, null, true));
        camera(gear, 8.0, -9.5, 0.0F, 12.0F);
        this.scenes.add(gear);

        Scene chested = new Scene("donkeys");
        chested.spawns.add(w -> horse(w, new EntityDonkey(w), 0.0, 0, 0, false, null, false));
        chested.spawns.add(w -> chest(horse(w, new EntityDonkey(w), 3.2, 0, 0, true, null, false)));
        chested.spawns.add(w -> horse(w, new EntityMule(w), 6.4, 0, 0, false, null, false));
        chested.spawns.add(w -> chest(horse(w, new EntityMule(w), 9.6, 0, 0, true, null, false)));
        chested.spawns.add(w -> horse(w, new EntityDonkey(w), 12.4, 0, 0, false, null, true));
        camera(chested, 6.2, -8.5, 0.0F, 12.0F);
        this.scenes.add(chested);

        Scene undead = new Scene("undead");
        undead.spawns.add(w -> horse(w, new EntitySkeletonHorse(w), 0.0, 0, 0, false, null, false));
        undead.spawns.add(w -> horse(w, new EntitySkeletonHorse(w), 3.2, 0, 0, true, null, false));
        undead.spawns.add(w -> horse(w, new EntityZombieHorse(w), 6.4, 0, 0, false, null, false));
        undead.spawns.add(w -> horse(w, new EntityZombieHorse(w), 9.6, 0, 0, true, null, false));
        camera(undead, 4.8, -7.5, 0.0F, 12.0F);
        this.scenes.add(undead);

        Scene babies = new Scene("babies");
        babies.spawns.add(w -> horse(w, new EntityHorse(w), 0.0, 0, 3 | 1 << 8, false, null, true));
        babies.spawns.add(w -> horse(w, new EntityDonkey(w), 2.4, 0, 0, false, null, true));
        babies.spawns.add(w -> horse(w, new EntityMule(w), 4.8, 0, 0, false, null, true));
        babies.spawns.add(w -> horse(w, new EntitySkeletonHorse(w), 7.2, 0, 0, false, null, true));
        babies.spawns.add(w -> horse(w, new EntityZombieHorse(w), 9.6, 0, 0, false, null, true));
        babies.spawns.add(w -> horse(w, new EntityHorse(w), 12.6, 0, 3 | 1 << 8, true, Items.GOLDEN_HORSE_ARMOR, false));
        camera(babies, 6.3, -6.5, 0.0F, 14.0F);
        this.scenes.add(babies);

        Scene close = new Scene("close");
        close.spawns.add(w -> horse(w, new EntityHorse(w), 0.0, 0, 1 | 2 << 8, true, Items.DIAMOND_HORSE_ARMOR, false));
        close.spawns.add(w -> chest(horse(w, new EntityMule(w), 3.4, 0, 0, true, null, false)));
        camera(close, 1.2, -4.6, -25.0F, 15.0F);
        this.scenes.add(close);
    }

    private static void camera(Scene s, double x, double z, float yaw, float pitch) {
        s.camX = x + 0.5;
        s.camY = Y + 1.0;
        s.camZ = z;
        s.yaw = yaw;
        s.pitch = pitch;
    }

    private static AbstractHorse horse(WorldServer w, AbstractHorse h, double x, double z, int variant, boolean saddle,
                                       Item armor, boolean baby) {
        h.setLocationAndAngles(x + 0.5, Y, z + 0.5, -90.0F, 0.0F);
        h.rotationYawHead = -90.0F;
        h.renderYawOffset = -90.0F;
        h.setHorseTamed(true);
        NBTTagCompound tag = new NBTTagCompound();
        h.writeEntityToNBT(tag);
        tag.setBoolean("NoAI", true);
        tag.setBoolean("Silent", true);
        tag.setBoolean("PersistenceRequired", true);
        if (saddle) {
            tag.setTag("SaddleItem", new ItemStack(Items.SADDLE).writeToNBT(new NBTTagCompound()));
        }
        if (armor != null) {
            tag.setTag("ArmorItem", new ItemStack(armor).writeToNBT(new NBTTagCompound()));
        }
        h.readEntityFromNBT(tag);
        if (h instanceof EntityHorse) {
            ((EntityHorse) h).setHorseVariant(variant);
        }
        if (baby) {
            h.setGrowingAge(-24000);
        }
        w.spawnEntity(h);
        return h;
    }

    private static AbstractHorse chest(AbstractHorse h) {
        ((AbstractChestHorse) h).setChested(true);
        return h;
    }

    private String prefix() {
        return "horse-" + look() + "-" + (this.modern ? "modern" : "classic") + "-";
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
            BackportCore.LOGGER.error("HORSE SHOTS stage " + this.stage, e);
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
                    BackportCore.LOGGER.info("HORSE SHOTS textures look {}, 1.14 horses {}", Presentation.newest(LookArea.TEXTURES), HorseLook.active());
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
                    BackportCore.LOGGER.info("HORSE SHOTS textures look {}, 1.14 horses {}", Presentation.newest(LookArea.TEXTURES), HorseLook.active());
                    this.scene = 0;
                    this.stage = 1;
                    this.ticks = 0;
                } else {
                    BackportCore.LOGGER.info("HORSE SHOTS DONE");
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
            n += e instanceof AbstractHorse ? 1 : 0;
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
            BackportCore.LOGGER.error("HORSE SHOTS resize", e);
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
                if (e instanceof AbstractHorse) {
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
        int horses = 0;
        for (Entity e : mc.world.loadedEntityList) {
            horses += e instanceof AbstractHorse ? 1 : 0;
        }
        String served = "?";
        try {
            net.minecraft.client.resources.IResource r = mc.getResourceManager().getResource(new ResourceLocation("textures/entity/horse/mule.png"));
            java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(r.getInputStream());
            served = r.getResourcePackName() + " " + im.getWidth() + "x" + im.getHeight();
        } catch (java.io.IOException e) {
            served = e.toString();
        }
        BackportCore.LOGGER.info("HORSE SHOT {} at {} {} {} yaw {}: {} horses, mule.png from {}", this.shot, mc.player.posX, mc.player.posY,
                mc.player.posZ, mc.player.rotationYaw, horses, served);
        this.shot = null;
    }
}
