package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.WorldPacks;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.selftest.mcfunction.FunctionTests;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.inventory.GuiCrafting;
import net.minecraft.client.gui.recipebook.GuiRecipeBook;
import net.minecraft.client.gui.recipebook.IRecipeShownListener;
import net.minecraft.client.gui.recipebook.RecipeBookPage;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * A crafting table's recipe book while a world data pack comes and goes: it keeps its recipes, and knows the same ones
 * as the server. Run with {@code BACKPORTCORE_RECIPEBOOK=1 ./gradlew runClient -Pselftest=all}; it closes the game.
 */
@SideOnly(Side.CLIENT)
public final class ClientRecipeBookTests {

    private static final String WORLD = "bcst_recipebook";
    private static final ResourceLocation NEW = new ResourceLocation("bcst_book", "dirt_to_diamond");

    private int stage;
    private int ticks;
    private int before;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_RECIPEBOOK") != null;
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientRecipeBookTests());
    }

    private void next() {
        this.stage++;
        this.ticks = 0;
    }

    private static void server(Minecraft mc, SelfTestTask task) {
        IntegratedServer s = mc.getIntegratedServer();
        s.addScheduledTask(() -> {
            try {
                task.run(s, s.getPlayerList().getPlayers().get(0));
            } catch (Exception e) {
                SelfTestRunner.fail("recipe book: server step threw", e);
            }
        });
    }

    interface SelfTestTask {
        void run(IntegratedServer server, EntityPlayerMP player) throws Exception;
    }

    private static int shown(Minecraft mc) {
        GuiRecipeBook book = ((IRecipeShownListener) mc.currentScreen).func_194310_f();
        for (java.lang.reflect.Field f : GuiRecipeBook.class.getDeclaredFields()) {
            if (f.getType() == RecipeBookPage.class) {
                try {
                    f.setAccessible(true);
                    List<?> lists = ObfuscationReflectionHelper.getPrivateValue(RecipeBookPage.class, (RecipeBookPage) f.get(book), "field_194203_f");
                    return lists == null ? -1 : lists.size();
                } catch (IllegalAccessException e) {
                    return -2;
                }
            }
        }
        return -3;
    }

    private static boolean finds(Minecraft mc, String text) {
        for (net.minecraft.client.gui.recipebook.RecipeList list : mc.getSearchTree(net.minecraft.client.util.SearchTreeManager.RECIPES).search(text)) {
            if (net.minecraft.client.util.RecipeBookClient.ALL_RECIPES.contains(list)) {
                return true;
            }
        }
        return false;
    }

    private static File pack() {
        return new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/bcst_book");
    }

    private static void write(File f, String text) throws java.io.IOException {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static void same(Minecraft mc, String when) {
        EntityPlayerMP p = mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
        int wrong = 0;
        for (IRecipe r : CraftingManager.REGISTRY) {
            if (mc.player.getRecipeBook().isUnlocked(r) != p.getRecipeBook().isUnlocked(r)) {
                wrong++;
            }
        }
        check("recipe book: knows what the server knows, " + when, wrong == 0, wrong);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            switch (this.stage) {
                case 0:
                    if (mc.currentScreen instanceof GuiMainMenu && this.ticks >= 100) {
                        mc.getSaveLoader().deleteWorldDirectory(WORLD);
                        mc.gameSettings.pauseOnLostFocus = false;
                        mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(1L, GameType.SURVIVAL, false, false, WorldType.FLAT));
                        next();
                    }
                    break;
                case 1:
                    if (mc.player != null && mc.world != null && this.ticks >= 60) {
                        server(mc, (s, p) -> {
                            p.getRecipeBook().setGuiOpen(true);
                            p.unlockRecipes(new ResourceLocation[] {new ResourceLocation("stick"), new ResourceLocation("chest"),
                                new ResourceLocation("torch"), new ResourceLocation("ladder")});
                        });
                        next();
                    }
                    break;
                case 2:
                    if (this.ticks == 20) {
                        mc.player.getRecipeBook().setGuiOpen(true);
                        mc.displayGuiScreen(new GuiCrafting(mc.player.inventory, mc.world));
                    }
                    if (this.ticks == 30) {
                        this.before = shown(mc);
                        check("recipe book: shows the unlocked recipes", this.before >= 4, this.before);
                        server(mc, (s, p) -> {
                            write(new File(pack(), "pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"book\"}}");
                            write(new File(pack(), "data/bcst_book/recipe/dirt_to_diamond.json"), "{\"type\":\"minecraft:crafting_shapeless\","
                                    + "\"ingredients\":[\"minecraft:dirt\"],\"result\":{\"id\":\"minecraft:diamond\"}}");
                            PackRepository.reload();
                            WorldPacks.reload(s);
                            check("recipe book: the pack's recipe is in", CraftingManager.getRecipe(NEW) != null, "");
                        });
                        next();
                    }
                    break;
                case 3:
                    if (this.ticks == 30) {
                        check("recipe book: not empty after a pack came", shown(mc) == this.before, shown(mc) + " of " + this.before);
                        same(mc, "pack on");
                        check("recipe book: the search finds the new table's lists", finds(mc, "ladder"), "");
                        server(mc, (s, p) -> p.unlockRecipes(Arrays.asList(CraftingManager.getRecipe(NEW))));
                    }
                    if (this.ticks == 50) {
                        GuiRecipeBook book = ((IRecipeShownListener) mc.currentScreen).func_194310_f();
                        check("recipe book: the pack's recipe shows once unlocked", shown(mc) == this.before + 1, shown(mc) + ", open " + book.isVisible()
                                + ", known " + mc.player.getRecipeBook().isUnlocked(CraftingManager.getRecipe(NEW)));
                        server(mc, (s, p) -> {
                            FunctionTests.deleteTree(pack());
                            PackRepository.reload();
                            WorldPacks.reload(s);
                        });
                        next();
                    }
                    break;
                case 4:
                    if (this.ticks == 30) {
                        check("recipe book: not empty after the pack went", shown(mc) == this.before, shown(mc) + " of " + this.before);
                        same(mc, "pack off");
                        BackportCore.LOGGER.info("RECIPEBOOK SELFTEST DONE");
                        mc.shutdown();
                        next();
                    }
                    break;
                default:
                    break;
            }
        } catch (RuntimeException e) {
            SelfTestRunner.fail("recipe book: stage " + this.stage + " threw", e);
            BackportCore.LOGGER.error("RECIPEBOOK SELFTEST DONE (threw)", e);
            this.stage = 99;
            mc.shutdown();
        }
    }
}
