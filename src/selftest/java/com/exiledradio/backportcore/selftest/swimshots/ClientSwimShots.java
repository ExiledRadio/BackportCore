package com.exiledradio.backportcore.selftest.swimshots;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.pose.Poses;
import com.exiledradio.backportcore.pose.Swimming;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** {@link SwimShotsMod}'s steps, one every 10 ticks once the main menu is up. */
@SideOnly(Side.CLIENT)
final class ClientSwimShots {

    static final String WORLD = "backportcore_swimshots";
    private static final File LIST = new File("config/backportcore/swimshots.txt");

    static boolean active() {
        return LIST.isFile();
    }

    private static ClientSwimShots INSTANCE;

    static void register() {
        INSTANCE = new ClientSwimShots();
        MinecraftForge.EVENT_BUS.register(INSTANCE);
    }

    private final List<String> names = new ArrayList<String>();
    private final List<Supplier<Boolean>> steps = new ArrayList<Supplier<Boolean>>();
    private String label = "none";
    private int step = -1;
    private int ticks;
    private int waited;
    private String shot;
    private volatile BlockPos base;
    private volatile boolean staged;
    /** Forward and the sprint key held while true. */
    private boolean swimming;
    /** The list's second line, {@code wings=worn|carried|flying}: Wings Legacy's wings for this run, else none. */
    private String wings = "none";
    /** The player model's arm angles as last drawn in third person: right X, Y, Z, left X, Y, Z. */
    private final float[] arms = new float[6];
    private int armFrames;
    private int strokeFrames;

    private ClientSwimShots() {
        try {
            List<String> lines = FileUtils.readLines(LIST, "UTF-8");
            if (!lines.isEmpty() && !lines.get(0).trim().isEmpty()) {
                this.label = lines.get(0).trim();
            }
            if (lines.size() > 1 && lines.get(1).trim().startsWith("wings=")) {
                this.wings = lines.get(1).trim().substring("wings=".length());
            }
        } catch (java.io.IOException e) {
            BackportCore.LOGGER.error("SWIM SHOTS cannot read " + LIST, e);
        }
        Minecraft mc = Minecraft.getMinecraft();
        add(null, () -> {
            try {
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
            } catch (java.io.IOException e) {
                BackportCore.LOGGER.error("SWIM SHOTS delete world", e);
            }
            mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.displayGuiScreen(null);
            WorldSettings settings = new WorldSettings(20261202L, GameType.SURVIVAL, false, false, WorldType.DEFAULT);
            settings.enableCommands();
            mc.launchIntegratedServer(WORLD, WORLD, settings);
            return true;
        });
        add(null, () -> mc.world != null && mc.player != null && mc.currentScreen == null && ++this.waited > 20);
        add(null, () -> {
            mc.getIntegratedServer().addScheduledTask(this::stage);
            return true;
        });
        add(null, () -> this.staged);
        // Chunks and the shader settle.
        for (int i = 0; i < 6; i++) {
            add(null, () -> true);
        }
        add(null, () -> {
            this.place();
            mc.gameSettings.hideGUI = true;
            mc.gameSettings.thirdPersonView = 1;
            return true;
        });
        add(null, () -> true);
        add(null, () -> {
            this.swimming = true;
            return true;
        });
        add(null, () -> true);
        add(null, () -> {
            this.armFrames = 0;
            this.strokeFrames = 0;
            return true;
        });
        add("back", () -> true);
        add(null, () -> {
            mc.gameSettings.thirdPersonView = 2;
            return true;
        });
        add(null, () -> true);
        add("front", () -> true);
        add(null, () -> {
            this.swimming = false;
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), false);
            mc.gameSettings.hideGUI = false;
            mc.gameSettings.thirdPersonView = 0;
            return true;
        });
        add(null, () -> true);
        add(null, () -> {
            log("after the sprint stops");
            mc.displayGuiScreen(null);
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
    }

    /** Puts the player at the pool's west end, eyes under, facing east along it, looking a little down. */
    private void place() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerMP sp = server(mc);
        BlockPos b = this.base;
        mc.getIntegratedServer().addScheduledTask(() -> {
            sp.capabilities.isFlying = false;
            sp.sendPlayerAbilities();
            WingsLegacy.equip(sp, this.wings);
            sp.connection.setPlayerLocation(b.getX() + 1.5D, b.getY() + 1.2D, b.getZ() + 0.5D, -90.0F, 12.0F);
        });
    }

    private static EntityPlayerMP server(Minecraft mc) {
        return mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
    }

    /** On the server: noon, clear, a sand-floored pool four deep and 28 long, open to the sky. */
    private void stage() {
        MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
        WorldServer world = server.getWorld(0);
        world.setWorldTime(6000L);
        world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        world.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules().setOrCreateGameRule("doWeatherCycle", "false");
        world.getWorldInfo().setRaining(false);
        world.getWorldInfo().setThundering(false);
        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
        BlockPos top = world.getHeight(new BlockPos(p));
        BlockPos b = new BlockPos(top.getX(), Math.max(top.getY(), world.getSeaLevel()) + 1, top.getZ());
        for (int x = -2; x <= 30; x++) {
            for (int z = -5; z <= 5; z++) {
                boolean wall = x == -2 || x == 30 || z == -5 || z == 5;
                world.setBlockState(b.add(x, -1, z), Blocks.SANDSTONE.getDefaultState(), 2);
                for (int y = 0; y <= 3; y++) {
                    world.setBlockState(b.add(x, y, z), wall ? Blocks.SANDSTONE.getDefaultState() : y == 0 ? Blocks.SAND.getDefaultState()
                            : Blocks.WATER.getDefaultState(), 2);
                }
                for (int y = 4; y <= 10; y++) {
                    world.setBlockState(b.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                }
            }
        }
        this.base = b;
        this.staged = true;
    }

    private void add(String name, Supplier<Boolean> step) {
        this.names.add(name);
        this.steps.add(step);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onInput(InputUpdateEvent event) {
        if (!this.swimming) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if ("flying".equals(this.wings)) {
            // Wings' flight stays on in water until the player lands; keep it on for both sides of this player.
            WingsLegacy.fly(mc.player);
            EntityPlayerMP sp = server(mc);
            if (sp != null) {
                mc.getIntegratedServer().addScheduledTask(() -> WingsLegacy.fly(sp));
            }
        }
        event.getMovementInput().moveForward = 1.0F;
        event.getMovementInput().forwardKeyDown = true;
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindSprint.getKeyCode(), true);
        // Keep pointed along the pool, a little down, so the swim stays under the surface. Wings' flight lifts
        // (0.05 a tick at shallow pitches), so a flyer looks steeply down to stay in the water.
        mc.player.rotationYaw = -90.0F;
        mc.player.rotationPitch = "flying".equals(this.wings) ? 60.0F : 12.0F;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (this.step < 0) {
            if (mc.currentScreen instanceof com.exiledradio.backportcore.presentation.client.AccessibilityOnboarding.Screen) {
                mc.displayGuiScreen(new GuiMainMenu());
                return;
            }
            if (mc.currentScreen instanceof GuiMainMenu && ++this.ticks > 60) {
                this.step = 0;
                this.ticks = 0;
                this.run();
            }
            return;
        }
        if (this.shot != null || ++this.ticks < 10) {
            return;
        }
        this.ticks = 0;
        this.step++;
        if (this.step >= this.steps.size()) {
            BackportCore.LOGGER.info("SWIM SHOTS DONE {}", this.label);
            mc.shutdown();
            return;
        }
        this.run();
    }

    private void run() {
        boolean done;
        try {
            done = this.steps.get(this.step).get();
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("SWIM SHOTS step " + this.step, e);
            done = true;
        }
        if (!done) {
            this.step--;
            return;
        }
        this.shot = this.names.get(this.step);
    }

    private static void log(String what) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer c = mc.player;
        EntityPlayerMP s = server(mc);
        BackportCore.LOGGER.info(String.format("SWIM ARMS %s: chest %s, wings %s, Wings flying %s, Core swim amount %.2f;"
                        + " right arm %.2f %.2f %.2f, left arm %.2f %.2f %.2f; stroke drawn in %d of %d frames",
                what, c.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.CHEST).getItem().getRegistryName(),
                INSTANCE.wings, WingsLegacy.flying(c), Poses.swimAmount(c, 1.0F), a(0), a(1), a(2), a(3), a(4), a(5),
                INSTANCE.strokeFrames, INSTANCE.armFrames));
        BackportCore.LOGGER.info(String.format("SWIM SHOT %s: switch on (client) %s, by Core %s; client pose %s %.2f x %.2f eyes %.2f swimming %s"
                        + " sprinting %s in water %s eyes under %s; server pose %s %.2f tall swimming %s",
                what, Swimming.on(), Swimming.byCore(), Poses.get(c), c.width, c.height, c.getEyeHeight(), Swimming.isSwimming(c),
                c.isSprinting(), c.isInWater(), Swimming.eyesInWater(c), Poses.get(s), s.height, Swimming.isSwimming(s)));
    }

    private static float a(int i) {
        return INSTANCE.arms[i];
    }

    /**
     * After every third-person draw of this client's player: the main model's arm angles as drawn (LLibrary's
     * SetRotationAngles event, where Wings poses its flyers, runs at the end of setRotationAngles, after Core's P3).
     * 1.14's swim stroke turns both arms about Y to half a turn; nothing else draws a player's arms that way.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRenderPlayer(net.minecraftforge.client.event.RenderPlayerEvent.Post event) {
        if (event.getEntityPlayer() != Minecraft.getMinecraft().player) {
            return;
        }
        net.minecraft.client.model.ModelPlayer m = event.getRenderer().getMainModel();
        float[] v = {m.bipedRightArm.rotateAngleX, m.bipedRightArm.rotateAngleY, m.bipedRightArm.rotateAngleZ,
                m.bipedLeftArm.rotateAngleX, m.bipedLeftArm.rotateAngleY, m.bipedLeftArm.rotateAngleZ};
        System.arraycopy(v, 0, this.arms, 0, 6);
        this.armFrames++;
        if (Math.abs(Math.abs(v[1]) - (float) Math.PI) < 0.5F && Math.abs(Math.abs(v[4]) - (float) Math.PI) < 0.5F) {
            this.strokeFrames++;
        }
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (++this.ticks < 6) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        String file = "swim-" + this.label + "-" + this.shot + ".png";
        log(file);
        ScreenShotHelper.saveScreenshot(mc.gameDir, file, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        this.shot = null;
        this.ticks = 0;
    }
}
