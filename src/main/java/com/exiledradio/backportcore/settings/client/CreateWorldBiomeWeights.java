package com.exiledradio.backportcore.settings.client;

import com.exiledradio.backportcore.gamerules.client.GameRulesClient;
import com.exiledradio.backportcore.presentation.client.CreateWorldTabs;
import com.exiledradio.backportcore.presentation.client.OptionWidgets;
import com.exiledradio.backportcore.settings.BackportSettings;
import com.exiledradio.backportcore.settings.BiomeWeightsPage;
import com.exiledradio.backportcore.worldgen.BiomeWeights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiCreateWorld;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * Create New World's Biome Weights button, for every world type whenever an installed backport registered a biome:
 * it opens the Family page at Biome Weights. The weights are global, so the button only says where they are.
 * 1.12.2's screen: on More World Options, at the left of the last row (where Game Rules is on the main page; 150 wide
 * at y 187, with the page's Done moved to its right), so it clears World Type, Customize and the switches at every GUI scale the
 * screen's own Done fits. The tabbed screen ({@link CreateWorldTabs}): on the More tab, under Game Rules.
 * Since Core 1.6.0.
 */
@SideOnly(Side.CLIENT)
public final class CreateWorldBiomeWeights {

    /** @return whether any installed backport registered a biome, so the page has rows */
    public static boolean available() {
        return BackportSettings.page(BiomeWeightsPage.ID) != null && !BiomeWeights.registered().isEmpty();
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.getGui() instanceof GuiCreateWorld) || !available()) {
            return;
        }
        final GuiScreen gui = event.getGui();
        boolean tabs = CreateWorldTabs.applies(gui);
        BiomeWeightsButton button = new BiomeWeightsButton(gui.width / 2 - 155, 187, tabs ? 210 : 150,
                () -> Minecraft.getMinecraft().displayGuiScreen(new SettingsScreen(gui, BiomeWeightsPage.ID)));
        // The tabbed screen lays it out on the More tab; 1.12.2's shows it on More World Options only.
        event.getButtonList().add(button);
        if (!tabs) {
            arrange(gui, event.getButtonList());
        }
    }

    @SubscribeEvent
    public void onDraw(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (!(event.getGui() instanceof GuiCreateWorld) || CreateWorldTabs.applies(event.getGui())) {
            return;
        }
        List<GuiButton> buttons = GameRulesClient.buttons(event.getGui());
        if (buttons != null) {
            arrange(event.getGui(), buttons);
        }
    }

    /** 1.12.2's screen: the button on More World Options only, and Done beside it. */
    private static void arrange(GuiScreen gui, List<GuiButton> buttons) {
        boolean more = !GameRulesClient.mainPage(buttons);
        boolean rules = false;
        GuiButton done = null;
        for (GuiButton b : buttons) {
            if (b instanceof BiomeWeightsButton) {
                b.visible = more;
            }
            rules |= b instanceof GameRulesClient.GameRulesButton;
            if (b.id == 3) {
                done = b;
            }
        }
        // More World Options' Done (the page switch) moves right of the button, as Game Rules moves it on the main
        // page; without Game Rules it goes back to the middle there.
        if (done != null) {
            int w = gui.width;
            done.x = more || rules ? w / 2 + 5 : w / 2 - 75;
            done.width = 150;
        }
    }

    public static final class BiomeWeightsButton extends OptionWidgets.Action {
        BiomeWeightsButton(int x, int y, int width, Runnable action) {
            super(x, y, width, I18n.format("backportcore.settings.biomes.page"), action);
        }
    }
}
