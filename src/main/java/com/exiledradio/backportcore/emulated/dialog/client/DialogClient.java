package com.exiledradio.backportcore.emulated.dialog.client;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A dialog from the server: opened on the client thread, or the open one closed (an empty message).
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public final class DialogClient {

    private DialogClient() {
    }

    public static void receive(final String json) {
        final Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(() -> {
            if (json.isEmpty()) {
                if (mc.currentScreen instanceof GuiDialog) {
                    mc.displayGuiScreen(null);
                }
                return;
            }
            try {
                JsonElement e = new JsonParser().parse(json);
                mc.displayGuiScreen(new GuiDialog(e.getAsJsonObject()));
            } catch (Exception ex) {
                BackportCore.LOGGER.error("Could not show a dialog from the server.", ex);
            }
        });
    }
}
