package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.NewWorldPacks;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.client.DataPackScreen;
import com.exiledradio.backportcore.datapack.client.NewWorldPacksClient;
import com.exiledradio.backportcore.gamerules.client.GameRulesClient;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.client.CreateWorldTabs;
import com.exiledradio.backportcore.structure.DataStructures;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiListWorldSelection;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.GuiWorldSelection;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Dev only, environment variable {@code BACKPORTCORE_PACKSCREEN=1} with {@code runClient -Pselftest=all
 * -PselftestOnly=packscreen}: Create New World's Data Packs button and screen, through the screens' own clicks. Cancel,
 * a world made with packs (and looked at from inside), Re-Create, and 1.12.2's own Create World. Saves each step to
 * {@code screenshots/packscreen-*.png}, logs {@code PACK SCREEN DONE pass=N fail=M} and closes the game.
 */
@SideOnly(Side.CLIENT)
final class ClientPackScreenShots {

    private static final String WORLD = "backportcore_packscreen";
    private static final String ZIP = "file/bcst_ps_world.zip";

    static boolean active() {
        return System.getenv("BACKPORTCORE_PACKSCREEN") != null;
    }

    static void register() {
        Presentation.version("1.20.5");
        MinecraftForge.EVENT_BUS.register(new ClientPackScreenShots());
    }

    private final List<String> names = new ArrayList<String>();
    private final List<Supplier<Boolean>> steps = new ArrayList<Supplier<Boolean>>();
    private final Minecraft mc = Minecraft.getMinecraft();
    private int step = -1;
    private int ticks;
    private String shot;
    private int mouseX = -1;
    private int mouseY = -1;
    private int pass;
    private int fail;
    private int waited;
    private GuiCreateWorld create;
    private File temp;

    private ClientPackScreenShots() {
        add(null, () -> {
            try {
                FileUtils.deleteDirectory(new File(this.mc.gameDir, "saves/" + WORLD));
            } catch (IOException e) {
                failed("delete world", e);
            }
            return openCreate();
        });
        add("more-tab", () -> {
            GuiButton b = CreateWorldTabs.dataPacksButton(this.create);
            GuiButton rules = CreateWorldTabs.gameRulesButton(this.create);
            check("the More tab has Data Packs under Game Rules", b != null && b.visible && rules != null && b.x == rules.x && b.y == rules.y + 28
                    && b.width == 210 && "Data Packs".equals(b.displayString), b == null ? null : b.x + "," + b.y);
            return true;
        });
        add(null, () -> {
            click(CreateWorldTabs.dataPacksButton(this.create));
            return true;
        });
        add("first", () -> {
            DataPackScreen s = screen();
            this.temp = s.packs.madeFolder();
            check("its button opens the screen, with a folder for this world's packs", this.temp != null && this.temp.isDirectory(), this.temp);
            check("the global packs that are on are selected, the game's own data last", s.selected.entries.size() == PackRepository.enabledGlobalPacks().size() + 1
                    && s.selected.entries.get(s.selected.entries.size() - 1).pack == null, s.selected.entries.size());
            check("a global pack says so", s.selected.entries.get(0).description.endsWith("(all worlds)"), s.selected.entries.get(0).description);
            try {
                FileUtils.moveFileToDirectory(NewWorldPacksTests.worldZip(new File("packscreen_scratch")), this.temp, false);
                FileUtils.deleteDirectory(new File("packscreen_scratch"));
                NewWorldPacksTests.pack(this.temp, "Old Pack", "{\"pack\":{\"pack_format\":3,\"description\":\"Made for 1.12\"}}");
                NewWorldPacksTests.pack(this.temp, "Some Structures", "{\"pack\":{\"pack_format\":61,\"description\":{\"text\":"
                        + "\"A longer description that takes two lines and then some more\",\"color\":\"gold\"}}}");
                BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
                for (int i = 0; i < 64 * 64; i++) {
                    image.setRGB(i % 64, i / 64, (i % 64 / 16 + i / 1024) % 2 == 0 ? 0x3355CC : 0xEEDD55);
                }
                ImageIO.write(image, "png", new File(this.temp, "Some Structures/pack.png"));
                FileUtils.write(new File(this.temp, "notes.txt"), "no pack", StandardCharsets.UTF_8);
            } catch (IOException e) {
                failed("packs put in the folder", e);
            }
            return true;
        });
        // The screen sees the folder change by itself.
        add(null, () -> ++this.waited > 4);
        add("dropped-in", () -> {
            DataPackScreen s = screen();
            check("packs put in the folder show up", s.available.entries.size() == 3, s.available.entries.size());
            check("a file that is no pack is said", s.notes().contains("Not a data pack: notes.txt"), s.notes());
            return true;
        });
        add("hover-arrow", () -> hover(screen().available, ZIP, 8));
        add(null, () -> {
            click(screen().available, ZIP, 8);
            click(screen().available, "file/Some Structures", 8);
            check("a click on the arrow selects", on(ZIP) && on("file/Some Structures"), screen().packs.selected());
            check("the last one selected is on top", "file/Some Structures".equals(screen().selected.entries.get(0).pack.id));
            return true;
        });
        add("selected", () -> hover(screen().selected, ZIP, 24));
        add(null, () -> {
            click(screen().selected, ZIP, 24);
            check("the up arrow moves it up", ZIP.equals(screen().selected.entries.get(0).pack.id));
            click(screen().selected, "global/bcst_ps_off", 8);
            click(screen().selected, "structures/selftest_folder", 8);
            check("global packs can be turned off", !on("global/bcst_ps_off") && !on("structures/selftest_folder"));
            return true;
        });
        add("notes", () -> {
            this.mouseX = screen().width / 2;
            this.mouseY = 20;
            check("what only works from the global folder is said", screen().notes().size() >= 2
                    && screen().notes().get(0).startsWith("bcst_ps_world.zip: some of it only works from"), screen().notes());
            return true;
        });
        add("hover-incompatible", () -> hover(screen().available, "file/Old Pack", 100));
        add(null, () -> {
            click(screen().available, "file/Old Pack", 8);
            return true;
        });
        add("confirm", () -> {
            check("an incompatible pack asks first", this.mc.currentScreen instanceof GuiYesNo && !this.mc.currentScreen.equals(this.create),
                    this.mc.currentScreen);
            return true;
        });
        add(null, () -> {
            click(byId(this.mc.currentScreen, 1));
            check("No leaves it off", !on("file/Old Pack"));
            click(screen().available, "file/Old Pack", 8);
            click(byId(this.mc.currentScreen, 0));
            check("Yes turns it on", on("file/Old Pack"));
            click(screen().selected, "file/Old Pack", 8);
            screen().setFilter("some struct");
            check("search finds by name", screen().selected.entries.size() == 1 && screen().available.entries.isEmpty(), screen().selected.entries.size());
            return true;
        });
        add("search", () -> true);
        add(null, () -> {
            click(byId(this.mc.currentScreen, 0));
            check("Done goes back to Create New World, on the same tab", this.mc.currentScreen == this.create && CreateWorldTabs.tab(this.create) == CreateWorldTabs.MORE,
                    this.mc.currentScreen);
            click(CreateWorldTabs.dataPacksButton(this.create));
            check("opened again, the choice is kept", on(ZIP) && !on("global/bcst_ps_off") && this.temp.equals(screen().packs.madeFolder()));
            click(byId(this.mc.currentScreen, 0));
            click(byId(this.create, 1));
            check("Cancel deletes the folder", !this.temp.exists() && NewWorldPacksClient.choice(this.create) == null, this.temp);
            check("and leaves the game's own packs as they were", PackRepository.find("global/bcst_ps_off").enabled());
            return true;
        });

        // A world made with packs.
        add(null, this::openCreate);
        add(null, () -> {
            try {
                ((GuiTextField) ReflectionHelper.findField(GuiCreateWorld.class, "worldNameField", "field_146333_g").get(this.create)).setText(WORLD);
                // Typing keeps it here too, for when the screen is laid out again.
                ReflectionHelper.findField(GuiCreateWorld.class, "worldName", "field_146330_J").set(this.create, WORLD);
                ReflectionHelper.findMethod(GuiCreateWorld.class, "calcSaveDirName", "func_146314_g").invoke(this.create);
                click(CreateWorldTabs.dataPacksButton(this.create));
                DataPackScreen s = screen();
                this.temp = s.packs.madeFolder();
                FileUtils.moveFileToDirectory(NewWorldPacksTests.worldZip(new File("packscreen_scratch")), this.temp, false);
                FileUtils.deleteDirectory(new File("packscreen_scratch"));
                s.reload();
                click(s.available, ZIP, 8);
                click(s.selected, "global/bcst_ps_off", 8);
                click(byId(s, 0));
                click(byId(this.create, 0));
            } catch (Exception e) {
                failed("create", e);
            }
            this.waited = 0;
            return true;
        });
        add(null, () -> this.mc.world != null && this.mc.player != null && ++this.waited > 8);
        add("in-world", () -> {
            File world = new File(this.mc.gameDir, "saves/" + WORLD);
            check("the folder is gone once the world is made", !this.temp.exists());
            check("the zip is unpacked in the world", new File(world, "datapacks/bcst_ps_world/pack.mcmeta").isFile());
            PackRepository.Pack p = PackRepository.find("file/bcst_ps_world");
            check("the world's pack is on, the turned-off one is not", p != null && p.enabled() && !PackRepository.find("global/bcst_ps_off").enabled(), p);
            IRecipe off = CraftingManager.getRecipe(new ResourceLocation("bcst_ps", "off_new"));
            check("their recipes too", CraftingManager.getRecipe(new ResourceLocation("bcst_ps", "world_new")) != null
                    && (off == null || off.getRecipeOutput().isEmpty()), off);
            check("its structure is in the game", DataStructures.sets().containsKey(new ResourceLocation("bcst_worldp", "towers")));
            return true;
        });
        add(null, () -> {
            this.mc.world.sendQuittingDisconnectingPacket();
            this.mc.loadWorld(null);
            this.mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
        add(null, () -> {
            if (this.mc.getIntegratedServer() != null && !this.mc.getIntegratedServer().isServerStopped()) {
                return false;
            }
            check("back at the title, the game's own choice holds", PackRepository.find("global/bcst_ps_off").enabled()
                    && !DataStructures.sets().containsKey(new ResourceLocation("bcst_worldp", "towers")));
            IRecipe off = CraftingManager.getRecipe(new ResourceLocation("bcst_ps", "off_new"));
            check("and its recipes", off != null && !off.getRecipeOutput().isEmpty() && CraftingManager.getRecipe(new ResourceLocation("bcst_ps", "world_new")) == null,
                    off);
            this.mc.displayGuiScreen(new GuiWorldSelection(new GuiMainMenu()));
            return true;
        });
        add(null, () -> {
            GuiScreen s = this.mc.currentScreen;
            try {
                GuiListWorldSelection list = (GuiListWorldSelection) ReflectionHelper.findField(GuiWorldSelection.class, "selectionList", "field_184866_u").get(s);
                list.selectWorld(0);
            } catch (Exception e) {
                failed("select the world", e);
            }
            click(byId(s, 5));
            check("Re-Create opens Create New World", this.mc.currentScreen instanceof GuiCreateWorld, this.mc.currentScreen);
            this.create = (GuiCreateWorld) this.mc.currentScreen;
            NewWorldPacks packs = NewWorldPacksClient.choice(this.create);
            check("with the old world's packs and choice", packs != null && packs.find("file/bcst_ps_world") != null
                    && packs.selected().contains(packs.find("file/bcst_ps_world")) && packs.available().contains(packs.find("global/bcst_ps_off")),
                    packs == null ? null : packs.selected());
            this.temp = packs == null ? null : packs.madeFolder();
            click(CreateWorldTabs.tabButtons(this.create).get(2));
            click(CreateWorldTabs.dataPacksButton(this.create));
            return true;
        });
        add("re-create", () -> screen() != null);
        add(null, () -> {
            click(byId(this.mc.currentScreen, 0));
            this.mc.displayGuiScreen(new GuiMainMenu());
            check("left for the title screen: the folder goes", this.temp != null && !this.temp.exists(), this.temp);
            // 1.12.2's own screen.
            CoreConfig.lookAndFeel.newerLook = false;
            this.create = new GuiCreateWorld(new GuiWorldSelection(new GuiMainMenu()));
            this.mc.displayGuiScreen(this.create);
            return true;
        });
        add("classic", () -> {
            GuiButton b = classicButton();
            check("1.12.2's screen has the button over More World Options", b != null && b.visible && b.y + 24 == byId(this.create, 3).y, b == null ? null
                    : b.x + "," + b.y + " / " + byId(this.create, 3).y);
            boolean clear = b != null;
            for (GuiButton o : GameRulesClient.buttons(this.create)) {
                clear &= o == b || !o.visible || o.x >= b.x + b.width || o.x + o.width <= b.x || o.y >= b.y + 20 || o.y + 20 <= b.y;
            }
            check("over no other button", clear);
            click(byId(this.create, 3));
            return true;
        });
        add("classic-more", () -> {
            check("and not on More World Options' page", !classicButton().visible);
            click(byId(this.create, 3));
            return true;
        });
        add(null, () -> {
            click(classicButton());
            return true;
        });
        add("classic-screen", () -> screen() != null);
        add(null, () -> {
            CoreConfig.lookAndFeel.newerLook = true;
            this.mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
    }

    private GuiButton classicButton() {
        for (GuiButton b : GameRulesClient.buttons(this.create)) {
            if (b instanceof NewWorldPacksClient.PacksButton) {
                return b;
            }
        }
        return null;
    }

    private boolean openCreate() {
        this.create = new GuiCreateWorld(new GuiWorldSelection(new GuiMainMenu()));
        this.mc.displayGuiScreen(this.create);
        click(CreateWorldTabs.tabButtons(this.create).get(2));
        return true;
    }

    private DataPackScreen screen() {
        return (DataPackScreen) this.mc.currentScreen;
    }

    private boolean on(String id) {
        return screen().packs.selected().contains(screen().packs.find(id));
    }

    private static GuiButton byId(GuiScreen g, int id) {
        for (GuiButton b : GameRulesClient.buttons(g)) {
            if (b.id == id) {
                return b;
            }
        }
        throw new IllegalStateException("no button " + id + " on " + g);
    }

    private void click(GuiButton b) {
        click(b.x + b.width / 2, b.y + b.height / 2);
    }

    private void click(int x, int y) {
        try {
            // 1.12.2's lists take a click where the mouse was last drawn.
            this.mc.currentScreen.drawScreen(x, y, 0.0F);
            ReflectionHelper.findMethod(GuiScreen.class, "mouseClicked", "func_73864_a", int.class, int.class, int.class).invoke(this.mc.currentScreen, x, y, 0);
        } catch (Exception e) {
            failed("click " + x + "," + y, e);
        }
    }

    /** The row's place on the screen, scrolled into view: its left edge and top. */
    private int[] row(DataPackScreen.PackList list, String id) {
        for (int i = 0; i < list.entries.size(); i++) {
            if (list.entries.get(i).pack != null && list.entries.get(i).pack.id.equals(id)) {
                list.scrollBy(-100000);
                list.scrollBy(Math.max(0, i * 36 - 36));
                return new int[] {list.left + 2, list.top + 4 + 13 + i * 36 - list.getAmountScrolled()};
            }
        }
        throw new IllegalStateException(id + " is not in the list");
    }

    private void click(DataPackScreen.PackList list, String id, int dx) {
        int[] at = row(list, id);
        // The up arrow is the right half's top.
        click(at[0] + dx, at[1] + 8);
    }

    private boolean hover(DataPackScreen.PackList list, String id, int dx) {
        int[] at = row(list, id);
        this.mouseX = at[0] + dx;
        this.mouseY = at[1] + 8;
        return true;
    }

    private void add(String name, Supplier<Boolean> step) {
        this.names.add(name);
        this.steps.add(step);
    }

    private void check(String what, boolean ok, Object detail) {
        if (ok) {
            this.pass++;
            BackportCore.LOGGER.info("PACK SCREEN PASS {} ({})", what, detail);
        } else {
            this.fail++;
            BackportCore.LOGGER.error("PACK SCREEN FAIL {} ({})", what, detail);
        }
    }

    private void check(String what, boolean ok) {
        check(what, ok, "");
    }

    private void failed(String what, Throwable t) {
        this.fail++;
        BackportCore.LOGGER.error("PACK SCREEN FAIL {}", what, t);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (this.step < 0) {
            if (this.mc.currentScreen instanceof GuiMainMenu && ++this.ticks > 60) {
                this.mc.gameSettings.pauseOnLostFocus = false;
                this.step = 0;
                this.ticks = 0;
                run();
            }
            return;
        }
        if (this.shot != null || ++this.ticks < 12) {
            return;
        }
        this.ticks = 0;
        this.step++;
        if (this.step >= this.steps.size()) {
            BackportCore.LOGGER.info("PACK SCREEN DONE pass={} fail={}", this.pass, this.fail);
            this.mc.shutdown();
            return;
        }
        run();
    }

    private void run() {
        boolean done;
        try {
            done = this.steps.get(this.step).get();
        } catch (RuntimeException e) {
            failed("step " + this.step, e);
            done = true;
        }
        if (!done) {
            this.step--; // ask again next time
            return;
        }
        this.shot = this.names.get(this.step);
    }

    /** The screen as a mouse at the step's place would see it (the real mouse is left alone). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRender(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.shot == null || ++this.ticks < 10) {
            return;
        }
        if (this.mouseX >= 0 && this.mc.currentScreen != null) {
            this.mc.currentScreen.drawScreen(this.mouseX, this.mouseY, 0.0F);
        }
        ScreenShotHelper.saveScreenshot(this.mc.gameDir, "packscreen-" + this.shot + ".png", this.mc.displayWidth, this.mc.displayHeight, this.mc.getFramebuffer());
        BackportCore.LOGGER.info("PACK SCREEN SHOT {}", this.shot);
        this.shot = null;
        this.mouseX = -1;
        this.ticks = 0;
    }
}
