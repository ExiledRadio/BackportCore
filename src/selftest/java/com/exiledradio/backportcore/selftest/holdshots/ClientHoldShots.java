package com.exiledradio.backportcore.selftest.holdshots;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.RenderSpecificHandEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import net.minecraftforge.fml.common.eventhandler.IEventListener;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** {@link HoldShotsMod}'s steps, run once the main menu is up; each step waits its own number of ticks. */
@SideOnly(Side.CLIENT)
final class ClientHoldShots {

    private static final Logger LOG = LogManager.getLogger("Hold shots");
    static final String WORLD = "backportcore_holdshots";
    private static final File LIST = new File("config/backportcore/holdshots.txt");
    private static final String[] REFERENCES = {"minecraft:diamond_sword", "minecraft:diamond_pickaxe", "minecraft:bow", "minecraft:shield"};

    static boolean active() {
        return LIST.isFile();
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientHoldShots());
    }

    private final List<String> names = new ArrayList<String>();
    private final List<Integer> waits = new ArrayList<Integer>();
    private final List<Supplier<Boolean>> steps = new ArrayList<Supplier<Boolean>>();
    private final List<String> only = new ArrayList<String>();
    private String label = "none";
    private int step = -1;
    private int ticks;
    private int waited;
    private String shot;
    private boolean swimming;
    private volatile BlockPos base;
    private volatile boolean staged;

    private ClientHoldShots() {
        try {
            List<String> lines = FileUtils.readLines(LIST, "UTF-8");
            if (!lines.isEmpty() && !lines.get(0).trim().isEmpty()) {
                this.label = lines.get(0).trim();
            }
            for (int i = 1; i < lines.size(); i++) {
                if (!lines.get(i).trim().isEmpty()) {
                    this.only.add(lines.get(i).trim());
                }
            }
        } catch (java.io.IOException e) {
            LOG.error("HOLD SHOTS cannot read " + LIST, e);
        }
        Minecraft mc = Minecraft.getMinecraft();
        add(null, 1, () -> {
            try {
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
            } catch (java.io.IOException e) {
                LOG.error("HOLD SHOTS delete world", e);
            }
            mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.displayGuiScreen(null);
            WorldSettings settings = new WorldSettings(20261130L, GameType.CREATIVE, false, false, WorldType.FLAT);
            settings.enableCommands();
            mc.launchIntegratedServer(WORLD, WORLD, settings);
            return true;
        });
        add(null, 20, () -> mc.world != null && mc.player != null && mc.currentScreen == null && ++this.waited > 10);
        add(null, 1, () -> {
            mc.getIntegratedServer().addScheduledTask(this::stage);
            logListeners();
            return true;
        });
        add(null, 20, () -> this.staged);
        // The registry is only complete now, so the item steps are added here.
        add(null, 40, () -> {
            this.addItemSteps();
            return true;
        });
    }

    private void addItemSteps() {
        Minecraft mc = Minecraft.getMinecraft();
        for (String id : this.items()) {
            String file = id.replace(':', '_');
            // A step's wait runs after it, so each shot comes one step after the change it shows.
            add(null, 60, () -> {
                this.hold(id);
                this.place(0.5D, 1, 0.5D, false);
                return true;
            });
            add(file + "-stand", 1, () -> true);
            add(null, 3, () -> {
                mc.player.swingArm(EnumHand.MAIN_HAND);
                return true;
            });
            add(file + "-swing", 20, () -> true);
            add(null, 20, () -> {
                this.useKey(true);
                return true;
            });
            add(file + "-use", 1, () -> true);
            add(null, 25, () -> {
                this.useKey(false);
                this.place(10.5D, 2, 0.5D, false);
                this.swimming = true;
                return true;
            });
            add(file + "-swim", 1, () -> true);
            add(null, 1, () -> {
                this.swimming = false;
                return true;
            });
        }
        add(null, 1, () -> {
            mc.displayGuiScreen(null);
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
    }

    /** The ids from the list file, or every unstackable non-block backport item and the vanilla references. */
    private List<String> items() {
        if (!this.only.isEmpty()) {
            return this.only;
        }
        List<String> out = new ArrayList<String>();
        for (String r : REFERENCES) {
            out.add(r);
        }
        for (ResourceLocation id : Item.REGISTRY.getKeys()) {
            // The backports register under minecraft: ids; their classes are what marks them.
            Item item = Item.REGISTRY.getObject(id);
            if (item == null || !item.getClass().getName().startsWith("com.exiledradio.")
                    || item instanceof ItemBlock || item.getItemStackLimit() != 1) {
                continue;
            }
            out.add(id.toString());
        }
        LOG.info("HOLD SHOTS {}: {} items: {}", this.label, out.size(), out);
        return out;
    }

    private static void logListeners() {
        try {
            Field f = EventBus.class.getDeclaredField("busID");
            f.setAccessible(true);
            int bus = f.getInt(MinecraftForge.EVENT_BUS);
            Event e = new RenderSpecificHandEvent(EnumHand.MAIN_HAND, 0F, 0F, 0F, 0F, ItemStack.EMPTY);
            for (IEventListener l : e.getListenerList().getListeners(bus)) {
                LOG.info("HOLD SHOT listener: {}", l);
            }
        } catch (Exception ex) {
            LOG.error("HOLD SHOTS listeners", ex);
        }
    }

    private void useKey(boolean down) {
        Minecraft mc = Minecraft.getMinecraft();
        int code = mc.gameSettings.keyBindUseItem.getKeyCode();
        KeyBinding.setKeyBindState(code, down);
        if (down) {
            KeyBinding.onTick(code);
        }
    }

    private void hold(String id) {
        Minecraft mc = Minecraft.getMinecraft();
        Item item = Item.REGISTRY.getObject(new ResourceLocation(id));
        ItemStack stack = item == null ? ItemStack.EMPTY : new ItemStack(item);
        EntityPlayerMP sp = mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
        mc.displayGuiScreen(null);
        mc.getIntegratedServer().addScheduledTask(() -> {
            // A clean stage for every item: whatever the last one placed or spawned goes.
            for (net.minecraft.entity.Entity e : new ArrayList<net.minecraft.entity.Entity>(sp.world.loadedEntityList)) {
                if (!(e instanceof net.minecraft.entity.player.EntityPlayer)) {
                    e.setDead();
                }
            }
            this.stage();
            sp.dismountRidingEntity();
            sp.inventory.currentItem = 0;
            sp.inventory.setInventorySlotContents(0, stack);
            sp.inventory.setInventorySlotContents(1, new ItemStack(net.minecraft.init.Items.ARROW, 64));
            sp.inventoryContainer.detectAndSendChanges();
        });
        mc.player.inventory.currentItem = 0;
    }

    /** Places the player (feet {@code dy} above the floor), looking a little down. */
    private void place(double dx, int dy, double dz, boolean fly) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerMP sp = mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
        double x = this.base.getX() + dx;
        double y = this.base.getY() + dy;
        double z = this.base.getZ() + dz;
        mc.getIntegratedServer().addScheduledTask(() -> {
            sp.capabilities.isFlying = fly;
            sp.sendPlayerAbilities();
            sp.connection.setPlayerLocation(x, y, z, -90.0F, 30.0F);
        });
    }

    /** On the server: noon, clear, a stone floor, and a long pool 6 deep to the east. */
    private void stage() {
        MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
        WorldServer world = server.getWorld(0);
        world.setWorldTime(6000L);
        world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        world.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules().setOrCreateGameRule("doWeatherCycle", "false");
        world.getWorldInfo().setRaining(false);
        EntityPlayerMP p = server.getPlayerList().getPlayers().get(0);
        BlockPos top = world.getHeight(new BlockPos(p));
        BlockPos b = this.base != null ? this.base : new BlockPos(top.getX(), top.getY() + 8, top.getZ());
        for (int x = -5; x <= 60; x++) {
            for (int z = -6; z <= 6; z++) {
                world.setBlockState(b.add(x, 0, z), Blocks.STONE.getDefaultState(), 2);
                for (int y = 1; y <= 8; y++) {
                    boolean pool = x >= 6 && x <= 58 && z >= -3 && z <= 3;
                    world.setBlockState(b.add(x, y, z), pool && y <= 7 ? Blocks.WATER.getDefaultState()
                            : x >= 5 && x <= 59 && z >= -4 && z <= 4 && y <= 7 ? Blocks.STONE.getDefaultState()
                            : Blocks.AIR.getDefaultState(), 2);
                }
            }
        }
        this.base = b;
        this.staged = true;
    }

    private void add(String name, int wait, Supplier<Boolean> step) {
        this.names.add(name);
        this.waits.add(wait);
        this.steps.add(step);
    }

    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase == TickEvent.Phase.START) {
            // Swimming as 1.12 sees it: in water, off the ground, moving sideways.
            if (this.swimming && mc.player != null) {
                mc.player.motionX = 0.09D;
                mc.player.motionY = 0.0D;
            }
            return;
        }
        if (this.step < 0) {
            if (mc.currentScreen != null && mc.currentScreen.getClass().getName().endsWith("AccessibilityOnboarding$Screen")) {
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
        if (this.step >= this.steps.size() || this.shot != null || ++this.ticks < this.waits.get(this.step)) {
            return;
        }
        this.ticks = 0;
        this.step++;
        if (this.step >= this.steps.size()) {
            LOG.info("HOLD SHOTS DONE {}", this.label);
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
            LOG.error("HOLD SHOTS step " + this.step, e);
            done = true;
        }
        if (!done) {
            this.step--;
            return;
        }
        this.shot = this.names.get(this.step);
    }

    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (++this.ticks < 3) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        String file = "hold-" + this.label + "-" + this.shot + ".png";
        ScreenShotHelper.saveScreenshot(mc.gameDir, file, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        ItemStack held = mc.player.getHeldItemMainhand();
        LOG.info("HOLD SHOT {}: held {} ({}), hand active {}, use count {}, in water {}, on ground {}, particles {}",
                file, held.getItem().getRegistryName(), held.getItem().getClass().getName(), mc.player.isHandActive(),
                mc.player.getItemInUseCount(), mc.player.isInWater(), mc.player.onGround, mc.effectRenderer.getStatistics());
        this.shot = null;
        this.ticks = 0;
    }
}
