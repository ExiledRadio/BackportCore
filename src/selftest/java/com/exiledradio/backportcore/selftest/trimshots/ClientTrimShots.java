package com.exiledradio.backportcore.selftest.trimshots;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.smithing.client.ArmorTrimsClient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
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
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** {@link TrimShotsMod}'s steps, one every 20 ticks once the main menu is up. */
@SideOnly(Side.CLIENT)
final class ClientTrimShots {

    static final String WORLD = "backportcore_trimshots";
    private static final File LIST = new File("config/backportcore/trimshots.txt");
    private static final EntityEquipmentSlot[] SLOTS = {EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST,
            EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET};
    /** Materials that read well on most armor colors, in this order. */
    private static final String[] MATERIALS = {"gold", "diamond", "redstone", "amethyst", "emerald", "lapis", "quartz", "copper", "iron"};

    static boolean active() {
        return LIST.isFile();
    }

    static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientTrimShots());
    }

    /** label, then the four ids. */
    private final List<String[]> sets = new ArrayList<String[]>();
    private final List<String> names = new ArrayList<String>();
    private final List<Supplier<Boolean>> steps = new ArrayList<Supplier<Boolean>>();
    private int step = -1;
    private int ticks;
    private int waited;
    private String shot;
    private double px;
    private double py;
    private double pz;

    private ClientTrimShots() {
        try {
            for (String line : FileUtils.readLines(LIST, "UTF-8")) {
                String[] p = line.trim().split("\\s+");
                if (p.length == 5 && !p[0].startsWith("#")) {
                    this.sets.add(p);
                }
            }
        } catch (java.io.IOException e) {
            BackportCore.LOGGER.error("TRIM SHOTS cannot read " + LIST, e);
        }
        Minecraft mc = Minecraft.getMinecraft();
        add(null, () -> {
            com.exiledradio.backportcore.smithing.ArmorTrims.moddedArmorSetting(() -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.OFF);
            for (String[] set : this.sets) {
                for (int i = 1; i < 5; i++) {
                    Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(set[i]));
                    double[] fit = item == null ? null : ArmorTrimsClient.iconFit(item);
                    BackportCore.LOGGER.info("TRIM SHOTS {} {}: {}", set[0], set[i], item == null ? "NO SUCH ITEM"
                            : fit == null ? "vanilla shape or unread" : String.format("cover %.2f overlap %.2f -> %s",
                            fit[0], fit[1], ArmorTrimsClient.iconTakesTrim(item) ? "overlay" : "no overlay"));
                }
            }
            try {
                FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
            } catch (java.io.IOException e) {
                BackportCore.LOGGER.error("TRIM SHOTS delete world", e);
            }
            mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.displayGuiScreen(null);
            WorldSettings settings = new WorldSettings(20261129L, GameType.CREATIVE, false, false, WorldType.FLAT);
            settings.enableCommands();
            mc.launchIntegratedServer(WORLD, WORLD, settings);
            return true;
        });
        add(null, () -> mc.world != null && mc.player != null && mc.currentScreen == null && ++this.waited > 10);
        add(null, () -> {
            this.px = Math.floor(mc.player.posX) + 0.5D;
            this.py = mc.player.posY;
            this.pz = Math.floor(mc.player.posZ) + 0.5D;
            MinecraftServer server = mc.getIntegratedServer();
            server.addScheduledTask(this::stage);
            return true;
        });
        add(null, () -> ++this.waited > 30);
        add(null, () -> {
            this.look(mc, this.px, this.pz - 4.0D, 0.0F, 8.0F);
            mc.gameSettings.hideGUI = false;
            return true;
        });
        add("row-off", () -> true);
        add(null, () -> {
            com.exiledradio.backportcore.smithing.ArmorTrims.moddedArmorSetting(() -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.ALL);
            return true;
        });
        add("row-on", () -> true);
        for (int i = 0; i < Math.min(this.sets.size(), 8); i++) {
            final int n = i;
            add(null, () -> {
                // Close, a little from the side: a stand's front and its edge.
                this.look(mc, this.standX(n) - 1.2D, this.pz + 3.6D - 2.6D, -25.0F, 14.0F);
                return true;
            });
            add("close-" + this.sets.get(i)[0] + "-on", () -> true);
            add(null, () -> {
                com.exiledradio.backportcore.smithing.ArmorTrims.moddedArmorSetting(() -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.OFF);
                return true;
            });
            add("close-" + this.sets.get(i)[0] + "-off", () -> true);
            add(null, () -> {
                com.exiledradio.backportcore.smithing.ArmorTrims.moddedArmorSetting(() -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.ALL);
                return true;
            });
        }
        add(null, () -> {
            com.exiledradio.backportcore.smithing.ArmorTrims.moddedArmorSetting(() -> com.exiledradio.backportcore.smithing.ArmorTrims.ModdedArmor.OFF);
            mc.displayGuiScreen(null);
            mc.loadWorld(null);
            mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
    }

    private double standX(int i) {
        return this.px + (i - (Math.min(this.sets.size(), 8) - 1) / 2.0D) * 1.5D;
    }

    private void look(Minecraft mc, double x, double z, float yaw, float pitch) {
        EntityPlayerMP sp = mc.getIntegratedServer().getPlayerList().getPlayerByUUID(mc.player.getUniqueID());
        mc.getIntegratedServer().addScheduledTask(() -> sp.connection.setPlayerLocation(x, this.py, z, yaw, pitch));
    }

    /** On the server: noon, still, and each set trimmed on a stand and its chestplate in the hotbar. */
    private void stage() {
        MinecraftServer server = Minecraft.getMinecraft().getIntegratedServer();
        WorldServer world = server.getWorld(0);
        world.setWorldTime(6000L);
        world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        world.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        List<ArmorTrims.Pattern> patterns = new ArrayList<ArmorTrims.Pattern>(ArmorTrims.patterns());
        patterns.sort((a, b) -> a.id.toString().compareTo(b.id.toString()));
        List<ArmorTrims.Material> materials = new ArrayList<ArmorTrims.Material>();
        for (String m : MATERIALS) {
            for (ArmorTrims.Material mat : ArmorTrims.materials()) {
                if (mat.id.getPath().equals(m)) {
                    materials.add(mat);
                }
            }
        }
        BackportCore.LOGGER.info("TRIM SHOTS {} patterns, {} materials", patterns.size(), materials.size());
        if (patterns.isEmpty() || materials.isEmpty()) {
            return;
        }
        EntityPlayerMP player = server.getPlayerList().getPlayers().get(0);
        for (int i = 0; i < Math.min(this.sets.size(), 8); i++) {
            String[] set = this.sets.get(i);
            // Sentry, coast and the others in turn; the same pattern on every piece of a set, as players trim.
            ArmorTrims.Pattern pattern = patterns.get((i * 5 + 3) % patterns.size());
            ArmorTrims.Material material = materials.get(i % materials.size());
            EntityArmorStand stand = new EntityArmorStand(world, this.standX(i), this.py, this.pz + 3.6D);
            stand.rotationYaw = 180.0F;
            stand.prevRotationYaw = 180.0F;
            stand.setRotationYawHead(180.0F);
            stand.renderYawOffset = 180.0F;
            for (int s = 0; s < 4; s++) {
                Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(set[s + 1]));
                if (item == null) {
                    continue;
                }
                ItemStack trimmed = ArmorTrims.apply(new ItemStack(item), pattern, material);
                stand.setItemStackToSlot(SLOTS[s], trimmed);
                if (s == 1 && i < 9) {
                    player.inventory.setInventorySlotContents(i, trimmed.copy());
                }
            }
            world.spawnEntity(stand);
            BackportCore.LOGGER.info("TRIM SHOTS stand {}: {} in {}", set[0], pattern.id, material.id);
        }
    }

    private void add(String name, Supplier<Boolean> step) {
        this.names.add(name);
        this.steps.add(step);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (this.step < 0) {
            if (mc.currentScreen instanceof GuiMainMenu && ++this.ticks > 60) {
                this.step = 0;
                this.ticks = 0;
                this.run();
            }
            return;
        }
        if (this.shot != null || ++this.ticks < 20) {
            return;
        }
        this.ticks = 0;
        this.step++;
        if (this.step >= this.steps.size()) {
            BackportCore.LOGGER.info("TRIM SHOTS DONE");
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
            BackportCore.LOGGER.error("TRIM SHOTS step " + this.step, e);
            done = true;
        }
        if (!done) {
            this.step--;
            return;
        }
        this.shot = this.names.get(this.step);
    }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null) {
            return;
        }
        if (++this.ticks < 10) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.gameDir, "trims-" + this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        BackportCore.LOGGER.info("TRIM SHOT {}", this.shot);
        this.shot = null;
        this.ticks = 0;
    }
}
