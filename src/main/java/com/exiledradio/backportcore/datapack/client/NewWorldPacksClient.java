package com.exiledradio.backportcore.datapack.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.NewWorldPacks;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.gamerules.client.GameRulesClient;
import com.exiledradio.backportcore.presentation.client.CreateWorldTabs;
import com.exiledradio.backportcore.presentation.client.OptionWidgets;
import com.exiledradio.backportcore.presentation.client.SystemToasts;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiListWorldSelection;
import net.minecraft.client.gui.GuiListWorldSelectionEntry;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiWorldSelection;
import net.minecraft.client.resources.I18n;
import net.minecraft.world.storage.WorldSummary;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Create New World's Data Packs button (today's {@code CreateWorldScreen}): opens {@link DataPackScreen} over the
 * choice ({@link NewWorldPacks}) kept for that Create World screen. Create puts it in the new world's folder before the
 * world first loads; if that fails the world is not made and a toast says so. Leaving Create World deletes the temporary
 * folder. Re-Create brings the old world's packs and choice along. Only while {@code dataPacks.enabled} is on.
 *
 * <p>On the tabbed screen the button is on the More tab, under Game Rules ({@link CreateWorldTabs}); on 1.12.2's main
 * page it is above More World Options, where 1.16 to 1.19.3 have it.
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public final class NewWorldPacksClient {

    private static final Map<GuiScreen, NewWorldPacks> CHOICES = new IdentityHashMap<GuiScreen, NewWorldPacks>();
    /** The world Re-Create was pressed on, while that press runs. */
    @Nullable
    private static File recreating;

    /** @return whether Create World has the button */
    public static boolean available() {
        return PackRepository.active();
    }

    /** Opens the screen over {@code createWorld}, with what was chosen before. */
    public static void open(GuiScreen createWorld) {
        open(createWorld, createWorld);
    }

    /** {@link #open(GuiScreen)} from a screen over Create World, which Done goes back to. */
    public static void open(GuiScreen createWorld, GuiScreen back) {
        NewWorldPacks packs = packs(createWorld);
        try {
            packs.folder();
        } catch (IOException e) {
            copyFailed(e);
            return;
        }
        packs.rescan();
        Minecraft.getMinecraft().displayGuiScreen(new DataPackScreen(back, packs));
    }

    /** @return the packs chosen for the world {@code createWorld} makes; the choice starts now if there is none */
    public static NewWorldPacks packs(GuiScreen createWorld) {
        NewWorldPacks packs = CHOICES.get(createWorld);
        if (packs == null) {
            packs = new NewWorldPacks();
            CHOICES.put(createWorld, packs);
        }
        return packs;
    }

    /** For the self-test: the choice kept for a Create World screen, or null. */
    @Nullable
    public static NewWorldPacks choice(GuiScreen createWorld) {
        return CHOICES.get(createWorld);
    }

    static void copyFailed(Exception e) {
        BackportCore.LOGGER.error("Data packs for the new world could not be copied.", e);
        SystemToasts.add(SystemToasts.Id.PACK_COPY_FAILURE, I18n.format("pack.copyFailure"), String.valueOf(e.getMessage()));
    }

    // ---- 1.12.2's screen

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.getGui() instanceof GuiCreateWorld) || !available() || CreateWorldTabs.applies(event.getGui())) {
            return;
        }
        final GuiScreen gui = event.getGui();
        event.getButtonList().add(new PacksButton(0, 163, () -> open(gui)));
        arrange(gui, event.getButtonList());
    }

    @SubscribeEvent
    public void onDraw(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (event.getGui() instanceof GuiCreateWorld && !CreateWorldTabs.applies(event.getGui())) {
            List<GuiButton> buttons = GameRulesClient.buttons(event.getGui());
            if (buttons != null) {
                arrange(event.getGui(), buttons);
            }
        }
    }

    /** On the main page only, right over More World Options. */
    private static void arrange(GuiScreen gui, List<GuiButton> buttons) {
        boolean rules = false;
        PacksButton packs = null;
        for (GuiButton b : buttons) {
            rules |= b instanceof GameRulesClient.GameRulesButton;
            packs = b instanceof PacksButton ? (PacksButton) b : packs;
        }
        if (packs != null) {
            packs.visible = GameRulesClient.mainPage(buttons);
            packs.x = rules ? gui.width / 2 + 5 : gui.width / 2 - 75;
        }
    }

    // ---- create, cancel, re-create

    /** Create: after everyone who may still stop it. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        GuiScreen gui = event.getGui();
        if (gui instanceof GuiWorldSelection) {
            recreating = event.getButton().id == 5 && event.getButton().enabled ? selectedWorld((GuiWorldSelection) gui) : null;
            return;
        }
        NewWorldPacks packs = CHOICES.get(gui);
        if (packs == null || !(gui instanceof GuiCreateWorld) || event.getButton().id != 0 || !event.getButton().enabled) {
            return;
        }
        try {
            String folder = (String) ReflectionHelper.findField(GuiCreateWorld.class, "saveDirName", "field_146336_i").get(gui);
            packs.apply(Minecraft.getMinecraft().getSaveLoader().getFile(folder, "datapacks").getParentFile());
        } catch (Exception e) {
            // As today: no world without the packs chosen for it.
            copyFailed(e);
            event.setCanceled(true);
            return;
        }
        CHOICES.remove(gui);
        packs.close();
    }

    @SubscribeEvent
    public void onActionDone(GuiScreenEvent.ActionPerformedEvent.Post event) {
        recreating = null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onOpen(GuiOpenEvent event) {
        GuiScreen gui = event.getGui();
        // Back at the menus, or a fresh Create World: what earlier ones held goes.
        if (gui == null || gui instanceof GuiMainMenu || gui instanceof GuiWorldSelection
                || gui instanceof GuiCreateWorld && !CHOICES.containsKey(gui) || parentOfAny(gui)) {
            for (NewWorldPacks packs : new ArrayList<NewWorldPacks>(CHOICES.values())) {
                packs.close();
            }
            CHOICES.clear();
        }
        File old = recreating;
        if (old != null && gui instanceof GuiCreateWorld && available()) {
            recreating = null;
            try {
                CHOICES.put(gui, NewWorldPacks.fromWorld(old));
            } catch (IOException e) {
                copyFailed(e);
            }
        }
    }

    private static boolean parentOfAny(GuiScreen gui) {
        for (GuiScreen open : CHOICES.keySet()) {
            if (open instanceof GuiCreateWorld) {
                try {
                    if (ReflectionHelper.findField(GuiCreateWorld.class, "parentScreen", "field_146332_f").get(open) == gui) {
                        return true;
                    }
                } catch (Exception e) {
                    // A changed Create World screen: not known to be the parent.
                    return false;
                }
            }
        }
        return false;
    }

    /** @return the selected world's folder, or null */
    @Nullable
    private static File selectedWorld(GuiWorldSelection gui) {
        try {
            GuiListWorldSelection list = (GuiListWorldSelection) ReflectionHelper.findField(GuiWorldSelection.class, "selectionList",
                    "field_184866_u").get(gui);
            GuiListWorldSelectionEntry entry = list.getSelectedWorld();
            if (entry == null) {
                return null;
            }
            WorldSummary world = (WorldSummary) ReflectionHelper.findField(GuiListWorldSelectionEntry.class, "worldSummary",
                    "field_186786_g").get(entry);
            return Minecraft.getMinecraft().getSaveLoader().getFile(world.getFileName(), "datapacks").getParentFile();
        } catch (Exception e) {
            BackportCore.LOGGER.error("Re-Create: the old world's data packs could not be found.", e);
            return null;
        }
    }

    /** The Data Packs button on 1.12.2's screen. */
    public static final class PacksButton extends OptionWidgets.Action {
        PacksButton(int x, int y, Runnable action) {
            super(x, y, 150, I18n.format("selectWorld.dataPacks"), action);
        }
    }
}
