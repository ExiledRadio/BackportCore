package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.NewWorldPacks;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.client.ClipboardFiles;
import com.exiledradio.backportcore.datapack.client.DataPackScreen;
import com.exiledradio.backportcore.datapack.client.FileDrops;
import com.exiledradio.backportcore.datapack.client.NewWorldPacksClient;
import com.exiledradio.backportcore.gamerules.client.GameRulesClient;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.client.CreateWorldTabs;
import com.exiledradio.backportcore.selftest.datapack.NewWorldPacksTests;
import com.exiledradio.backportcore.selftest.datapack.WorldContentTests;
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
import org.lwjgl.input.Keyboard;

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
public final class ClientPackScreenShots {

    private static final String WORLD = "backportcore_packscreen";
    private static final String ZIP = "file/bcst_ps_world.zip";

    public static boolean active() {
        return System.getenv("BACKPORTCORE_PACKSCREEN") != null;
    }

    public static void register() {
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
    private volatile boolean slowLogout;
    private int zap;
    private int tuff;
    private GuiCreateWorld create;
    private File temp;

    /**
     * {@code BACKPORTCORE_PACKSCREEN=<address>:<port>}: joins the test server ({@code -PselftestOnly=packscreen,hold})
     * instead, whose world's pack this game does not have.
     */
    private void join(final String address) {
        add(null, () -> {
            check("none of the pack is here", WorldContentTests.wrong(false).isEmpty(), WorldContentTests.state());
            int colon = address.indexOf(':');
            net.minecraftforge.fml.client.FMLClientHandler.instance().setupServerList();
            net.minecraftforge.fml.client.FMLClientHandler.instance().connectToServer(new GuiMainMenu(),
                    new net.minecraft.client.multiplayer.ServerData("test", address, false));
            return colon > 0;
        });
        add(null, () -> this.mc.world != null && this.mc.player != null && ++this.waited > 10 || joinFailed());
        add("joined", () -> {
            if (this.mc.world == null) {
                check("joined the server", false, this.mc.currentScreen);
                return true;
            }
            check("joined: the world's pack came from the server", WorldContentTests.wrong(true).isEmpty(), WorldContentTests.state());
            net.minecraft.block.Block tuff = com.exiledradio.backportcore.supply.SuppliedBlocks.block("polished_tuff");
            int seen = 0;
            net.minecraft.util.math.BlockPos at = new net.minecraft.util.math.BlockPos(this.mc.player);
            for (int x = -80; x <= 80; x++) {
                for (int z = -80; z <= 80; z++) {
                    for (int y = -30; y <= 30; y++) {
                        seen += this.mc.world.getBlockState(at.add(x, y, z)).getBlock() == tuff ? 1 : 0;
                    }
                }
            }
            check("joined: its block stands in the chunks", seen > 0, seen);
            check("joined: with a model", tuff != null && !this.mc.getBlockRendererDispatcher().getModelForState(tuff.getDefaultState())
                    .getParticleTexture().getIconName().contains("missingno"), "");
            String held = this.mc.player.getHeldItemMainhand().getEnchantmentTagList().toString();
            check("joined: an item with its enchantment says so", net.minecraft.enchantment.EnchantmentHelper.getEnchantments(
                    this.mc.player.getHeldItemMainhand()).containsKey(net.minecraftforge.fml.common.registry.ForgeRegistries.ENCHANTMENTS.getValue(WorldContentTests.ZAP))
                    && this.mc.player.getHeldItemMainhand().getTooltip(this.mc.player, net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL)
                    .toString().contains("World Zap"), held + " " + this.mc.player.getHeldItemMainhand().getTooltip(this.mc.player,
                    net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL));
            return true;
        });
        add(null, () -> {
            if (this.mc.world != null) {
                this.mc.world.sendQuittingDisconnectingPacket();
                this.mc.loadWorld(null);
            }
            this.mc.displayGuiScreen(new GuiMainMenu());
            this.waited = 0;
            return true;
        });
        add(null, () -> ++this.waited > 3);
        add(null, () -> {
            check("left: none of it is here", WorldContentTests.wrong(false).isEmpty(), WorldContentTests.state());
            return true;
        });
    }

    private boolean joinFailed() {
        return this.mc.currentScreen instanceof net.minecraft.client.gui.GuiDisconnected;
    }

    private ClientPackScreenShots() {
        String mode = System.getenv("BACKPORTCORE_PACKSCREEN");
        if (mode.indexOf(':') > 0) {
            join(mode);
            return;
        }
        final int[] formats = {1, 2, 3, 46, 104, 9999};
        add(null, () -> {
            try {
                for (int f : formats) {
                    NewWorldPacksTests.pack(new File(this.mc.gameDir, "resourcepacks"), "bcst format " + f,
                            "{\"pack\":{\"pack_format\":" + f + ",\"description\":\"Made for format " + f + "\"}}");
                }
            } catch (IOException e) {
                failed("resource packs", e);
            }
            this.mc.displayGuiScreen(new net.minecraft.client.gui.GuiScreenResourcePacks(new GuiMainMenu()));
            return true;
        });
        add("resource-packs", () -> {
            net.minecraft.client.gui.GuiScreenResourcePacks s = (net.minecraft.client.gui.GuiScreenResourcePacks) this.mc.currentScreen;
            int seen = 0;
            for (net.minecraft.client.resources.ResourcePackListEntry e : new ArrayList<>(s.getAvailableResourcePacks())) {
                if (!(e instanceof net.minecraft.client.resources.ResourcePackListEntryFound)) {
                    continue;
                }
                String name = ((net.minecraft.client.resources.ResourcePackListEntryFound) e).getResourcePackEntry().getResourcePackName();
                if (name.startsWith("bcst format")) {
                    seen++;
                    e.mousePressed(0, 0, 0, 0, 8, 8);
                    check("resource pack " + name + " is selected without a question", this.mc.currentScreen == s
                            && s.getSelectedResourcePacks().contains(e), this.mc.currentScreen);
                }
            }
            check("every resource pack is listed", seen == formats.length, seen);
            return true;
        });
        add(null, () -> {
            try {
                for (int f : formats) {
                    FileUtils.deleteDirectory(new File(this.mc.gameDir, "resourcepacks/bcst format " + f));
                }
            } catch (IOException e) {
                failed("resource packs", e);
            }
            return true;
        });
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
                NewWorldPacksTests.pack(this.temp, "Broken Pack", "{nope");
                NewWorldPacksTests.pack(this.temp, "Some Structures", "{\"pack\":{\"min_format\":[129,0],\"max_format\":[129,0],\"description\":{\"text\":"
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
        add("keyboard", () -> {
            DataPackScreen s = screen();
            check("the keyboard starts in the search box", s.focusedPack() == null, s.focusedPack());
            s.key(Keyboard.KEY_TAB, false);
            String first = s.available.entries.get(0).pack.id;
            check("Tab goes to the first available pack", first.equals(s.focusedPack()), s.focusedPack());
            s.key(Keyboard.KEY_DOWN, false);
            check("down to the next row", s.available.entries.get(1).pack.id.equals(s.focusedPack()), s.focusedPack());
            s.key(Keyboard.KEY_UP, false);
            s.key(Keyboard.KEY_UP, false);
            check("up from the first row is the search box", s.focusedPack() == null, s.focusedPack());
            while (!"file/Some Structures".equals(s.focusedPack())) {
                s.key(Keyboard.KEY_DOWN, false);
            }
            s.key(Keyboard.KEY_SPACE, false);
            check("the space bar selects, and the keyboard goes to the other list", on("file/Some Structures")
                    && "file/Some Structures".equals(s.focusedPack()) && "file/Some Structures".equals(s.selected.entries.get(0).pack.id), s.focusedPack());
            s.key(Keyboard.KEY_LEFT, false);
            while (!ZIP.equals(s.focusedPack())) {
                s.key(Keyboard.KEY_DOWN, false);
            }
            s.key(Keyboard.KEY_RETURN, false);
            check("Enter too", on(ZIP) && ZIP.equals(s.selected.entries.get(0).pack.id) && ZIP.equals(s.focusedPack()), s.focusedPack());
            s.key(Keyboard.KEY_DOWN, true);
            check("Shift and down moves the pack down, the keyboard with it", ZIP.equals(s.selected.entries.get(1).pack.id) && ZIP.equals(s.focusedPack()),
                    s.packs.selected());
            s.key(Keyboard.KEY_DOWN, true);
            check("but not under the packs for every world", ZIP.equals(s.selected.entries.get(1).pack.id), s.packs.selected());
            s.key(Keyboard.KEY_UP, true);
            check("Shift and up moves it up", ZIP.equals(s.selected.entries.get(0).pack.id), s.packs.selected());
            return true;
        });
        add(null, () -> {
            DataPackScreen s = screen();
            s.key(Keyboard.KEY_SPACE, false);
            check("the space bar takes it out again", !on(ZIP), s.packs.selected());
            s.key(Keyboard.KEY_RIGHT, false);
            while (!"file/Some Structures".equals(s.focusedPack())) {
                s.key(Keyboard.KEY_DOWN, false);
            }
            s.key(Keyboard.KEY_SPACE, false);
            s.key(Keyboard.KEY_TAB, false);
            while (s.focusedPack() != null) {
                s.key(Keyboard.KEY_TAB, false);
            }
            check("both are out, and Tab came round to the search box", !on("file/Some Structures"));
            // Files dropped on the window, by the window library's own way; LWJGL 2 (Forge) has none, there they are pasted.
            try {
                File drop = new File("packscreen_drop");
                FileUtils.deleteDirectory(drop);
                File pack = NewWorldPacksTests.pack(drop, "Dropped \u00e9", "{\"pack\":{\"pack_format\":61,\"description\":\"dropped\"}}");
                File text = new File(drop, "words.txt");
                FileUtils.write(text, "no pack", StandardCharsets.UTF_8);
                if (FileDrops.state().startsWith("none")) {
                    paste(s, pack.getAbsoluteFile(), text.getAbsoluteFile());
                } else {
                    ClientFileDrop.drop(pack.getAbsoluteFile(), text.getAbsoluteFile());
                }
            } catch (Throwable t) {
                failed("files dropped on the window (" + FileDrops.state() + ")", t);
            }
            this.waited = 0;
            return true;
        });
        add(null, () -> this.mc.currentScreen instanceof GuiYesNo || ++this.waited > 10);
        add("drop-confirm", () -> {
            check("dropped or pasted files are asked about (" + FileDrops.state() + ")", this.mc.currentScreen instanceof GuiYesNo, this.mc.currentScreen);
            return true;
        });
        add(null, () -> {
            if (this.mc.currentScreen instanceof GuiYesNo) {
                click(byId(this.mc.currentScreen, 0));
            }
            return true;
        });
        add("drop-rejected", () -> {
            check("what is no pack is named", this.mc.currentScreen instanceof DataPackScreen.Rejected, this.mc.currentScreen);
            return true;
        });
        add(null, () -> {
            if (this.mc.currentScreen instanceof DataPackScreen.Rejected) {
                click(byId(this.mc.currentScreen, 0));
            }
            PackRepository.Pack p = screen().packs.find("file/Dropped \u00e9");
            check("the dropped pack is in the list", p != null && screen().packs.available().contains(p), screen().packs.available());
            try {
                FileUtils.deleteDirectory(new File("packscreen_drop"));
                FileUtils.deleteDirectory(new File(this.temp, "Dropped \u00e9"));
            } catch (IOException e) {
                failed("delete the dropped pack", e);
            }
            screen().reload();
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
            check("nothing of the pack needs the folder for every world", screen().notes().size() == 1
                    && screen().notes().get(0).startsWith("Not a data pack"), screen().notes());
            return true;
        });
        add("hover-broken", () -> hover(screen().available, "file/Broken Pack", 100));
        add(null, () -> {
            click(screen().available, "file/Broken Pack", 8);
            return true;
        });
        add("confirm", () -> {
            check("a broken pack asks first", this.mc.currentScreen instanceof GuiYesNo && !this.mc.currentScreen.equals(this.create),
                    this.mc.currentScreen);
            return true;
        });
        add(null, () -> {
            click(byId(this.mc.currentScreen, 1));
            check("No leaves it off", !on("file/Broken Pack"));
            click(screen().available, "file/Broken Pack", 8);
            click(byId(this.mc.currentScreen, 0));
            check("Yes turns it on", on("file/Broken Pack"));
            click(screen().selected, "file/Broken Pack", 8);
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
            check("and what used to need a restart", WorldContentTests.wrong(true).isEmpty(), WorldContentTests.state());
            this.zap = WorldContentTests.enchantmentNumber();
            this.tuff = WorldContentTests.blockNumber();
            net.minecraft.block.Block tuff = com.exiledradio.backportcore.supply.SuppliedBlocks.block("polished_tuff");
            if (tuff != null) {
                net.minecraft.client.renderer.block.model.IBakedModel missing = this.mc.getRenderItem().getItemModelMesher().getModelManager().getMissingModel();
                net.minecraft.client.renderer.block.model.IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(tuff.getDefaultState());
                net.minecraft.client.renderer.block.model.IBakedModel item = this.mc.getRenderItem().getItemModelWithOverrides(
                        new net.minecraft.item.ItemStack(tuff), null, null);
                check("the structure's newer block has its model and picture", model != missing && item != missing
                        && !model.getParticleTexture().getIconName().contains("missingno"), model.getParticleTexture().getIconName());
                final net.minecraft.server.integrated.IntegratedServer server = this.mc.getIntegratedServer();
                server.addScheduledTask(() -> {
                    net.minecraft.entity.player.EntityPlayerMP player = server.getPlayerList().getPlayers().get(0);
                    net.minecraft.util.math.BlockPos at = new net.minecraft.util.math.BlockPos(player.posX, 200, player.posZ);
                    for (int x = -2; x <= 2; x++) {
                        for (int y = 0; y < 3; y++) {
                            player.world.setBlockState(at.add(x, y, 3), tuff.getDefaultState());
                        }
                        player.world.setBlockState(at.add(x, -1, 0), tuff.getDefaultState());
                    }
                    player.connection.setPlayerLocation(at.getX() + 0.5D, 200, at.getZ() + 0.5D, 0.0F, 10.0F);
                    player.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, new net.minecraft.item.ItemStack(tuff));
                });
            }
            return true;
        });
        add(null, () -> ++this.waited > 14);
        add("block-in-world", () -> {
            this.mc.player.rotationYaw = 0.0F;
            this.mc.player.rotationPitch = 10.0F;
            net.minecraft.block.Block tuff = com.exiledradio.backportcore.supply.SuppliedBlocks.block("polished_tuff");
            net.minecraft.util.math.BlockPos at = new net.minecraft.util.math.BlockPos(this.mc.player.posX, 201, this.mc.player.posZ).south(3);
            check("the client's world holds the block", this.mc.world.getBlockState(at).getBlock() == tuff, this.mc.world.getBlockState(at));
            return true;
        });
        add(null, () -> {
            // The server's last tick takes long enough that the client asks for its task in it: a freeze without QuitHang.
            this.slowLogout = true;
            int late = com.exiledradio.backportcore.mechanics.QuitHang.late();
            this.mc.world.sendQuittingDisconnectingPacket();
            try {
                Thread.sleep(400L);
            } catch (InterruptedException e) {
                failed("wait for the server's tick", e);
            }
            this.mc.loadWorld(null);
            this.slowLogout = false;
            check("quitting in the server's last tick does not freeze the game", com.exiledradio.backportcore.mechanics.QuitHang.late() > late,
                    com.exiledradio.backportcore.mechanics.QuitHang.late());
            this.mc.displayGuiScreen(new GuiMainMenu());
            return true;
        });
        add(null, () -> {
            if (this.mc.getIntegratedServer() != null && !this.mc.getIntegratedServer().isServerStopped()) {
                return false;
            }
            check("back at the title, nothing of the world's pack is left", WorldContentTests.wrong(false).isEmpty(), WorldContentTests.state());
            check("back at the title, the game's own choice holds", PackRepository.find("global/bcst_ps_off").enabled()
                    && !DataStructures.sets().containsKey(new ResourceLocation("bcst_worldp", "towers")));
            IRecipe off = CraftingManager.getRecipe(new ResourceLocation("bcst_ps", "off_new"));
            check("and its recipes", off != null && !off.getRecipeOutput().isEmpty() && CraftingManager.getRecipe(new ResourceLocation("bcst_ps", "world_new")) == null,
                    off);
            this.mc.launchIntegratedServer(WORLD, WORLD, null);
            this.waited = 0;
            return true;
        });
        add(null, () -> this.mc.world != null && this.mc.player != null && ++this.waited > 4);
        add("reopened", () -> {
            check("opened again: all of it is back", WorldContentTests.wrong(true).isEmpty(), WorldContentTests.state());
            check("opened again: with the same numbers", WorldContentTests.enchantmentNumber() == this.zap && WorldContentTests.blockNumber() == this.tuff,
                    WorldContentTests.enchantmentNumber() + " " + WorldContentTests.blockNumber());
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
            check("closed again: nothing is left", WorldContentTests.wrong(false).isEmpty(), WorldContentTests.state());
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

    /** On the server's thread, from its network tick, before it decides to stop. */
    @SubscribeEvent
    public void onLogout(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent event) throws InterruptedException {
        if (this.slowLogout) {
            Thread.sleep(1000L);
        }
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

    /** Pastes from a clipboard of the test's own: the player's is never touched. First text, which is the search box's. */
    private void paste(DataPackScreen screen, File... files) {
        java.util.concurrent.Callable<java.awt.datatransfer.Transferable> before = ClipboardFiles.source();
        try {
            ClipboardFiles.setSource(() -> new java.awt.datatransfer.StringSelection("words"));
            check("copied text is not taken for files", !screen.pasteFiles());
            ClipboardFiles.setSource(() -> {
                throw new IllegalStateException("another program has the clipboard open");
            });
            check("a clipboard in use does no harm", !screen.pasteFiles());
            ClipboardFiles.setSource(() -> new CopiedFiles(files));
            check("copied files are taken", screen.pasteFiles());
        } finally {
            ClipboardFiles.setSource(before);
        }
    }

    private static final class CopiedFiles implements java.awt.datatransfer.Transferable {
        private final File[] files;

        CopiedFiles(File... files) {
            this.files = files;
        }

        @Override
        public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() {
            return new java.awt.datatransfer.DataFlavor[] {java.awt.datatransfer.DataFlavor.javaFileListFlavor};
        }

        @Override
        public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor flavor) {
            return java.awt.datatransfer.DataFlavor.javaFileListFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(java.awt.datatransfer.DataFlavor flavor) {
            return java.util.Arrays.asList(this.files);
        }
    }
}
