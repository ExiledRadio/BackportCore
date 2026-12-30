package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.modernpacks.PackLookup;
import com.exiledradio.backportcore.datapack.PackResources;
import com.exiledradio.backportcore.datapack.client.PackResourcesClient;

import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.Set;
import java.util.TreeSet;

/**
 * Dev only, environment variable {@code BACKPORTCORE_PACKRES} (a folder of data pack zips) with {@code runClient
 * -Pselftest=all}: {@link PackResourcesClient} in a world with those packs. {@code BACKPORTCORE_PACKRES_NEED} and
 * {@code _NONE}: the names the message must and must not have, {@code _MISS}: those Modrinth does not know
 * (comma-separated). Clicks, waits for the downloads, opens the world again, which must be quiet, and quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientPackResourcesTests {

    private static final String WORLD = "bc-packres";

    private int stage;
    private int ticks;
    private int pass;
    private int fail;
    private String shot;
    private net.minecraft.util.math.Vec3d from;
    private double plain;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_PACKRES") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientPackResourcesTests());
    }

    private void check(String what, boolean ok, Object detail) {
        BackportCore.LOGGER.info("PACKRES {} {} ({})", ok ? "PASS" : "FAIL", what, detail);
        if (ok) {
            this.pass++;
        } else {
            this.fail++;
        }
    }

    /** Every item of Core's shows a name, not its key: the campfire showed tile.backportcore.campfire.name. */
    private void named(String when) {
        java.util.List<String> raw = new java.util.ArrayList<String>();
        int n = 0;
        for (net.minecraft.item.Item item : net.minecraft.item.Item.REGISTRY) {
            if (item.getRegistryName() == null || !BackportCore.MOD_ID.equals(item.getRegistryName().getNamespace())) {
                continue;
            }
            n++;
            String name = new net.minecraft.item.ItemStack(item).getDisplayName();
            if (name.startsWith("tile.") || name.startsWith("item.") || name.endsWith(".name")) {
                raw.add(item.getRegistryName() + "=" + name);
            }
        }
        BackportCore.LOGGER.info("PACKRES lang {}: campfire key in client table {}, {}", when,
                net.minecraft.client.resources.I18n.hasKey("tile.backportcore.campfire.name"), net.minecraft.client.resources.I18n.format("tile.backportcore.campfire.name"));
        check(when + ": all " + n + " of Core's items have names", raw.isEmpty(), raw);
    }

    private static String[] names(String key) {
        String v = System.getenv("BACKPORTCORE_PACKRES_" + key);
        return v == null || v.isEmpty() ? new String[0] : v.split(",");
    }

    private static void walk(Minecraft mc, boolean on) {
        net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindForward.getKeyCode(), on);
    }

    private void next() {
        this.stage++;
        this.ticks = 0;
    }

    private static void open(Minecraft mc) {
        PackResourcesClient.setLastSaid("");
        mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261214L, GameType.CREATIVE, false, false, WorldType.FLAT).enableCommands());
    }

    private void parts() {
        Set<String> m = new TreeSet<String>();
        PackResources.models("{\"components\":{\"minecraft:item_model\": \"a:b/c\", \"x\":1}} give @s apple[item_model=\"d:e\"] "
                + "{item_model:'f:g'} \\\"item_model\\\":\\\"h:i\\\" item_model=\"minecraft:stone\" item_model=\"$(v)\"", m);
        check("item models read from every way to write them", m.toString().equals("[a:b/c, d:e, f:g, h:i]"), m);
        String req = "{\"files\":[{\"filename\":\"d\",\"primary\":true},{\"filename\":\"o\",\"primary\":false,\"file_type\":\"optional-resource-pack\"},"
                + "{\"filename\":\"r\",\"primary\":false,\"file_type\":\"required-resource-pack\"}]}";
        check("the required resource pack first", "r".equals(PackResourcesClient.choose(new JsonParser().parse(req).getAsJsonObject(), true)
                .get("filename").getAsString()), "");
        String none = "{\"files\":[{\"filename\":\"d\",\"primary\":true,\"file_type\":null}]}";
        check("no resource pack, no download", PackResourcesClient.choose(new JsonParser().parse(none).getAsJsonObject(), false) == null, "");
        net.minecraft.nbt.NBTTagCompound root = new net.minecraft.nbt.NBTTagCompound();
        net.minecraft.nbt.NBTTagList packs = new net.minecraft.nbt.NBTTagList();
        for (String sha : new String[] {"../../project/x", "0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838"}) {
            net.minecraft.nbt.NBTTagCompound pack = new net.minecraft.nbt.NBTTagCompound();
            pack.setString("name", "p");
            pack.setString("file", "\\\\host\\share\\p.zip");
            pack.setString("sha1", sha);
            packs.appendTag(pack);
        }
        root.setTag("packs", packs);
        PackResourcesClient.fromElsewhere(root);
        check("a server's file paths and odd checksums are dropped, its checksum kept", !packs.getCompoundTagAt(0).hasKey("file")
                && !packs.getCompoundTagAt(1).hasKey("file") && !packs.getCompoundTagAt(0).hasKey("sha1") && packs.getCompoundTagAt(1).hasKey("sha1"), root);
        check("on a server its Server Resource Packs setting counts", PackResourcesClient.forServer(net.minecraft.client.multiplayer.ServerData.ServerResourceMode.ENABLED)
                == com.exiledradio.backportcore.CoreConfig.PackResourceMode.ALWAYS
                && PackResourcesClient.forServer(net.minecraft.client.multiplayer.ServerData.ServerResourceMode.PROMPT) == com.exiledradio.backportcore.CoreConfig.PackResourceMode.ASK
                && PackResourcesClient.forServer(net.minecraft.client.multiplayer.ServerData.ServerResourceMode.DISABLED) == com.exiledradio.backportcore.CoreConfig.PackResourceMode.OFF, "");
        check("file names cannot leave the folder", PackResourcesClient.clean("../..\\a:b").equals("_.._a_b.zip"), PackResourcesClient.clean("../..\\a:b"));
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot != null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            step(mc);
        } catch (Exception e) {
            BackportCore.LOGGER.error("PACKRES FAIL stage " + this.stage, e);
            mc.shutdown();
            this.stage = 99;
        }
    }

    private void step(Minecraft mc) throws Exception {
        switch (this.stage) {
            case 0:
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().contains("AccessibilityOnboarding")) {
                    mc.displayGuiScreen(new GuiMainMenu());
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60) {
                    parts();
                    com.exiledradio.backportcore.CoreConfig.textures.downloadResourcePacks = com.exiledradio.backportcore.CoreConfig.PackResourceMode.ASK;
                    File save = new File(mc.gameDir, "saves/" + WORLD);
                    FileUtils.deleteDirectory(save);
                    FileUtils.copyDirectory(new File(System.getenv("BACKPORTCORE_PACKRES")), new File(save, "datapacks"));
                    mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.gameSettings.pauseOnLostFocus = false;
                    open(mc);
                    next();
                }
                break;
            case 1:
                if (!PackResourcesClient.lastSaid().isEmpty()) {
                    named("before the packs");
                    String s = PackResourcesClient.lastSaid();
                    for (String n : names("NEED")) {
                        check("the message names " + n, s.contains(n), s);
                    }
                    for (String n : names("NONE")) {
                        check("and not " + n, !s.contains(n), s);
                    }
                    check("nothing was turned on or downloaded before the click", mc.gameSettings.resourcePacks.isEmpty(), mc.gameSettings.resourcePacks);
                    mc.displayGuiScreen(new GuiChat());
                    next();
                } else if (this.ticks > 2400) {
                    check("a message came", false, this.ticks);
                    this.stage = 6;
                }
                break;
            case 2:
                if (this.ticks == 10) {
                    this.shot = "packres-message";
                } else if (this.ticks > 12) {
                    mc.currentScreen.sendChatMessage(PackResourcesClient.GET, false);
                    mc.displayGuiScreen(null);
                    next();
                }
                break;
            case 3:
                if (!PackResourcesClient.lastOn().isEmpty() || this.ticks > 2400) {
                    int want = names("NEED").length - names("MISS").length;
                    check("every one Modrinth has is on", PackResourcesClient.lastOn().size() == want && mc.gameSettings.resourcePacks.size() == want,
                            mc.gameSettings.resourcePacks);
                    for (String n : names("MISS")) {
                        check("the last line names the one that was not found", PackResourcesClient.lastSaid().contains(n), PackResourcesClient.lastSaid());
                    }
                    check("the scroll's model is there", PackLookup.hasItemModel("bracken:species_beginner_book"), "");
                    mc.player.sendChatMessage("/modern loot give @p loot bracken:item/species_beginner_scroll");
                    next();
                }
                break;
            case 4:
                if (this.ticks == 40) {
                    mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.player));
                } else if (this.ticks == 60) {
                    BackportCore.LOGGER.info("PACKRES inventory {}", mc.player.inventory.mainInventory.stream().filter(s -> !s.isEmpty())
                            .map(s -> s.getDisplayName()).collect(java.util.stream.Collectors.toList()));
                    this.shot = "packres-on";
                    named("with the packs on");
                } else if (this.ticks == 70) {
                    mc.displayGuiScreen(null);
                    walk(mc, true);
                } else if (this.ticks == 100) {
                    this.from = mc.player.getPositionVector();
                } else if (this.ticks == 140) {
                    this.plain = mc.player.getPositionVector().distanceTo(this.from);
                    this.from = mc.player.getPositionVector();
                } else if (this.ticks > 140 && this.ticks < 180) {
                    mc.player.sendChatMessage("/modern tp @s ~ ~ ~");
                } else if (this.ticks == 180) {
                    double d = mc.player.getPositionVector().distanceTo(this.from);
                    check("a player teleported by an offset every tick walks as far as without", Math.abs(d - this.plain) < 0.5 && d > 5, d + " and " + this.plain);
                    walk(mc, false);
                } else if (this.ticks == 190) {
                    this.from = mc.player.getPositionVector();
                } else if (this.ticks > 190 && this.ticks < 230) {
                    if (mc.player.onGround) {
                        mc.player.sendChatMessage("/modern tp @s ~ ~-0.0001 ~");
                    }
                } else if (this.ticks == 230) {
                    check("a player nudged into the floor sinks through it, as today", this.from.y - mc.player.posY > 0.9, this.from.y + " to " + mc.player.posY);
                } else if (this.ticks == 240) {
                    mc.world.sendQuittingDisconnectingPacket();
                    mc.loadWorld(null);
                    mc.displayGuiScreen(new GuiMainMenu());
                } else if (this.ticks > 340) {
                    open(mc);
                    next();
                }
                break;
            case 5:
                if (mc.player != null && this.ticks > 700) {
                    String s = PackResourcesClient.lastSaid();
                    boolean ok = names("MISS").length == 0 ? s.isEmpty() : s.contains(names("MISS")[0]) && names("NEED").length > 0;
                    for (String n : names("NEED")) {
                        ok &= java.util.Arrays.asList(names("MISS")).contains(n) || !s.contains(n);
                    }
                    check("opened again, only what is still missing is named", ok, s);
                    next();
                }
                break;
            case 6:
                BackportCore.LOGGER.info("PACKRES DONE pass {} fail {}", this.pass, this.fail);
                mc.shutdown();
                this.stage = 99;
                break;
            default:
                break;
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END && this.shot != null) {
            Minecraft mc = Minecraft.getMinecraft();
            ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            this.shot = null;
        }
    }
}
