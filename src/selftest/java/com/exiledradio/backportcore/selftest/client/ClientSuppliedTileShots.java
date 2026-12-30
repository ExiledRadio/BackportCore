package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.selftest.block.SuppliedTileTests;
import com.exiledradio.backportcore.structure.TemplatePlacement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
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
import java.util.List;

/**
 * Dev only, environment variable {@code BACKPORTCORE_TILESHOTS=1} with {@code runClient -Pselftest=all}: Core 1.6.0's
 * supplied tile blocks and torches (supply/tile) in a flat creative world, each scene placed from a structure template
 * with today's block-entity data: signs from the front and the back, storage, lights at dusk, suspicious blocks.
 * Saves {@code screenshots/supplied-tiles-<scene>.png} and quits.
 */
@SideOnly(Side.CLIENT)
public final class ClientSuppliedTileShots {

    private static final String WORLD = "bc-tile-shots";
    private static final int Y = 4;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_TILESHOTS") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientSuppliedTileShots());
    }

    private static final class Scene {
        final String name;
        final int x;
        final SuppliedTileTests.Builder template;
        final double camX;
        final double camY;
        final double camZ;
        final float yaw;
        final float pitch;
        final long time;

        Scene(String name, int x, SuppliedTileTests.Builder template, double camX, double camY, double camZ, float yaw, float pitch, long time) {
            this.name = name;
            this.x = x;
            this.template = template;
            this.camX = camX;
            this.camY = camY;
            this.camZ = camZ;
            this.yaw = yaw;
            this.pitch = pitch;
            this.time = time;
        }
    }

    private static String front(String a, String b, String color, boolean glow) {
        return "front_text:{messages:[\"" + a + "\",\"" + b + "\",\"\",\"\"],color:\"" + color + "\",has_glowing_text:" + (glow ? 1 : 0) + "b}";
    }

    private static String back(String a, String b) {
        return "back_text:{messages:[\"" + a + "\",\"" + b + "\",\"\",\"\"],color:\"black\"}";
    }

    private static SuppliedTileTests.Builder signs() {
        SuppliedTileTests.Builder b = new SuppliedTileTests.Builder(4671);
        String[] woods = {"spruce", "cherry", "crimson", "mangrove", "pale_oak", "poplar"};
        for (int x = 0; x < 14; x++) {
            for (int y = 0; y < 3; y++) {
                b.put(x, y, 3, "minecraft:stone_bricks", null);
            }
            b.put(x, 4, 1, "minecraft:oak_planks", null);
        }
        for (int i = 0; i < woods.length; i++) {
            b.put(1 + 2 * i, 1, 2, "minecraft:" + woods[i] + "_wall_sign[facing=north,waterlogged=false]",
                    "{" + front(woods[i].replace('_', ' '), "wall sign", i == 0 ? "blue" : "black", i == 0) + "}");
            b.put(1 + 2 * i, 0, 0, "minecraft:" + woods[i] + "_sign[rotation=8,waterlogged=false]",
                    "{" + front(woods[i].replace('_', ' '), "front", i == 1 ? "red" : "black", false) + "," + back("the back", woods[i]) + "}");
        }
        String[] hanging = {"oak", "cherry", "crimson", "bamboo", "pale_oak", "spruce"};
        for (int i = 0; i < hanging.length; i++) {
            b.put(1 + 2 * i, 3, 1, "minecraft:" + hanging[i] + "_hanging_sign[attached=" + (i % 2 == 1) + ",rotation=8,waterlogged=false]",
                    "{" + front(hanging[i].replace('_', ' '), "hanging", "black", i == 2) + "," + back("hanging", "back") + "}");
        }
        return b;
    }

    private static SuppliedTileTests.Builder storage() {
        SuppliedTileTests.Builder b = new SuppliedTileTests.Builder(4671);
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 3; y++) {
                b.put(x, y, 2, "minecraft:spruce_planks", null);
            }
        }
        b.put(1, 0, 1, "minecraft:barrel[facing=north,open=false]", "{LootTable:\"minecraft:chests/simple_dungeon\"}");
        b.put(1, 1, 1, "minecraft:barrel[facing=up,open=false]", null);
        b.put(3, 0, 1, "minecraft:copper_chest[facing=north,type=single,waterlogged=false]", "{LootTable:\"minecraft:chests/simple_dungeon\"}");
        b.put(5, 0, 1, "minecraft:weathered_copper_chest[facing=north,type=right,waterlogged=false]", null);
        b.put(6, 0, 1, "minecraft:weathered_copper_chest[facing=north,type=left,waterlogged=false]", null);
        b.put(8, 0, 1, "minecraft:oxidized_copper_chest[facing=north,type=single,waterlogged=false]", null);
        b.put(10, 0, 1, "minecraft:chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=false,slot_2_occupied=true,"
                        + "slot_3_occupied=false,slot_4_occupied=true,slot_5_occupied=true]",
                "{Items:[{Slot:0b,id:\"minecraft:book\",count:1},{Slot:2b,id:\"minecraft:enchanted_book\",count:1},"
                        + "{Slot:4b,id:\"minecraft:writable_book\",count:1},{Slot:5b,id:\"minecraft:book\",count:1}],last_interacted_slot:5}");
        b.put(10, 1, 1, "minecraft:spruce_shelf[facing=north,powered=false,side_chain=unconnected,waterlogged=false]",
                "{Items:[{Slot:0b,id:\"minecraft:apple\",count:1},{Slot:1b,id:\"minecraft:diamond\",count:1},{Slot:2b,id:\"minecraft:cake\",count:1}]}");
        b.put(12, 0, 1, "minecraft:decorated_pot[cracked=false,facing=south,waterlogged=false]",
                "{sherds:[\"minecraft:brick\",\"minecraft:archer_pottery_sherd\",\"minecraft:brick\",\"minecraft:skull_pottery_sherd\"]}");
        b.put(13, 0, 1, "minecraft:decorated_pot[cracked=false,facing=south,waterlogged=false]",
                "{sherds:[\"minecraft:heart_pottery_sherd\",\"minecraft:prize_pottery_sherd\",\"minecraft:arms_up_pottery_sherd\",\"minecraft:explorer_pottery_sherd\"]}");
        b.put(14, 0, 0, "minecraft:lectern[facing=north,has_book=true,powered=false]", "{Book:{id:\"minecraft:writable_book\",count:1},Page:0}");
        b.put(3, 1, 1, "minecraft:beehive[facing=north,honey_level=5]", null);
        b.put(6, 1, 1, "minecraft:bee_nest[facing=north,honey_level=2]", null);
        return b;
    }

    private static SuppliedTileTests.Builder lights() {
        SuppliedTileTests.Builder b = new SuppliedTileTests.Builder(4671);
        for (int x = 0; x < 14; x++) {
            for (int y = 0; y < 3; y++) {
                b.put(x, y, 2, "minecraft:cobblestone", null);
            }
            b.put(x, 3, 1, "minecraft:dark_oak_planks", null);
        }
        b.put(1, 0, 1, "minecraft:soul_torch", null);
        b.put(2, 1, 1, "minecraft:soul_wall_torch[facing=north]", null);
        b.put(4, 0, 1, "minecraft:copper_torch", null);
        b.put(5, 1, 1, "minecraft:copper_wall_torch[facing=north]", null);
        b.put(7, 0, 0, "minecraft:soul_campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]",
                "{Items:[{Slot:0b,id:\"minecraft:beef\",count:1}],CookingTimes:[I;0,0,0,0],CookingTotalTimes:[I;100000000,0,0,0]}");
        b.put(9, 0, 1, "minecraft:smoker[facing=north,lit=true]", null);
        b.put(10, 0, 1, "minecraft:blast_furnace[facing=north,lit=false]", null);
        b.put(12, 0, 0, "minecraft:bell[attachment=floor,facing=east,powered=false]", null);
        b.put(12, 2, 1, "minecraft:bell[attachment=ceiling,facing=north,powered=false]", null);
        return b;
    }

    private static SuppliedTileTests.Builder brushable() {
        SuppliedTileTests.Builder b = new SuppliedTileTests.Builder(4671);
        for (int i = 0; i < 4; i++) {
            b.put(1 + i, 0, 1, "minecraft:suspicious_sand[dusted=" + i + "]", "{LootTable:\"minecraft:archaeology/desert_pyramid\"}");
            b.put(1 + i, 0, 2, "minecraft:suspicious_gravel[dusted=" + i + "]", "{item:{id:\"minecraft:emerald\",count:1}}");
            b.put(1 + i, 0, 3, "minecraft:sandstone", null);
        }
        b.put(6, 0, 1, "minecraft:decorated_pot[cracked=false,facing=south,waterlogged=false]",
                "{sherds:[\"minecraft:brick\",\"minecraft:brick\",\"minecraft:brick\",\"minecraft:danger_pottery_sherd\"],"
                        + "LootTable:\"minecraft:pots/trial_chambers/corridor\"}");
        return b;
    }

    private final List<Scene> scenes = new ArrayList<Scene>();
    private int stage = -1;
    private int ticks;
    private int scene;
    private String shot;
    private int frames;

    private ClientSuppliedTileShots() {
        this.scenes.add(new Scene("signs", 0, signs(), 7.5, Y + 2.2, -5.5, 0.0F, 14.0F, 6000L));
        this.scenes.add(new Scene("signs-back", 0, null, 7.5, Y + 2.0, 4.0, 180.0F, 12.0F, 6000L));
        this.scenes.add(new Scene("signs-back-low", 0, null, 7.5, Y - 0.4, 2.7, 180.0F, 18.0F, 6000L));
        this.scenes.add(new Scene("storage", 40, storage(), 47.5, Y + 2.4, -5.8, 0.0F, 18.0F, 6000L));
        this.scenes.add(new Scene("storage-close", 40, null, 52.0, Y + 1.8, -2.2, 0.0F, 20.0F, 6000L));
        this.scenes.add(new Scene("lights", 80, lights(), 87.0, Y + 1.8, -5.0, 0.0F, 10.0F, 13000L));
        this.scenes.add(new Scene("brushable", 120, brushable(), 124.0, Y + 2.5, -2.5, 0.0F, 30.0F, 6000L));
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
            BackportCore.LOGGER.error("TILE SHOTS stage " + this.stage, e);
            mc.shutdown();
        }
    }

    private void step(Minecraft mc) throws Exception {
        switch (this.stage) {
            case -1:
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().equals(
                        "com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding$Screen")) {
                    com.exiledradio.backportcore.presentation.option.OptionStore.put(
                            com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding.STORE_KEY, "false");
                    mc.displayGuiScreen(new GuiMainMenu());
                    break;
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60) {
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
                        for (Scene s : this.scenes) {
                            if (s.template != null) {
                                for (int x = -16; x < 32; x += 16) {
                                    for (int z = -16; z < 32; z += 16) {
                                        w.getChunk(new BlockPos(s.x + x, Y, z));
                                    }
                                }
                                s.template.build("shots/" + s.name, 6, 5).place(w, new BlockPos(s.x, Y, 0), new TemplatePlacement());
                            }
                        }
                    });
                    mc.gameSettings.hideGUI = true;
                    mc.gameSettings.fovSetting = 70.0F;
                    this.stage = 1;
                    this.scene = 0;
                    this.ticks = 0;
                }
                break;
            case 1:
                move(mc, this.scenes.get(this.scene));
                this.stage = 2;
                this.ticks = 0;
                break;
            case 2:
                if (this.ticks > 80) {
                    this.shot = "supplied-tiles-" + this.scenes.get(this.scene).name;
                    this.frames = 0;
                    this.scene++;
                    this.stage = this.scene >= this.scenes.size() ? 3 : 1;
                    this.ticks = 0;
                }
                break;
            case 3:
                BackportCore.LOGGER.info("TILE SHOTS DONE");
                mc.shutdown();
                this.stage = 4;
                break;
            default:
                break;
        }
    }

    private void move(Minecraft mc, Scene s) {
        MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> {
            WorldServer w = server.getWorld(0);
            w.setWorldTime(s.time);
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
        BackportCore.LOGGER.info("TILE SHOT {} at {} {} {} yaw {}", this.shot, mc.player.posX, mc.player.posY, mc.player.posZ, mc.player.rotationYaw);
        this.shot = null;
    }
}
