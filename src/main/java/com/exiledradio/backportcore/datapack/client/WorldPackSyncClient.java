package com.exiledradio.backportcore.datapack.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.WorldPackSync;

import net.minecraft.client.Minecraft;
import net.minecraft.client.util.RecipeBookClient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

/**
 * The client side of {@link WorldPackSync}: applies the server's world pack data on the client thread, rebuilds the
 * recipe book's table, and answers. Only called on a client (the packet's handler runs there).
 *
 * @since 1.9.0
 */
public final class WorldPackSyncClient {

    private static boolean listening;

    private WorldPackSyncClient() {
    }

    /** From the network thread. */
    public static void receive(final NBTTagCompound root) {
        final Minecraft mc = Minecraft.getMinecraft();
        listen();
        mc.addScheduledTask(() -> {
            if (mc.isIntegratedServerRunning()) {
                // A local game's server shares this registry; nothing to do (it never sends to its own client).
                return;
            }
            try {
                WorldPackSync.applyClient(root, mc.player == null ? null : mc.player.getRecipeBook());
                RecipeBookClient.rebuildTable();
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("World pack data from the server could not be applied.", e);
            }
            WorldPackSync.answer(root.getInteger("gen"));
        });
    }

    /** A local game's server changed the recipes: the recipe book table again, on the client thread. */
    public static void rebuildLater() {
        Minecraft.getMinecraft().addScheduledTask(RecipeBookClient::rebuildTable);
    }

    private static synchronized void listen() {
        if (!listening) {
            listening = true;
            MinecraftForge.EVENT_BUS.register(new WorldPackSyncClient.Events());
        }
    }

    /** Left the server: Forge puts the recipe registry back; the tags and parts go here. */
    public static final class Events {
        @SubscribeEvent
        public void onLeave(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
            Minecraft.getMinecraft().addScheduledTask(() -> {
                WorldPackSync.clearClient();
                RecipeBookClient.rebuildTable();
            });
        }
    }
}
