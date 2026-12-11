package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.recipe.WorldRecipes;
import com.exiledradio.backportcore.tag.WorldTags;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.FMLCommonHandler;

import javax.annotation.Nullable;

/**
 * Phase 9: when a world's own data packs' recipes and tags are read, as today's game does: when the world loads,
 * on {@code /reload}, and when {@code /datapack enable|disable} switches a world pack. Each load goes to the clients
 * that have Core ({@link WorldPackSync}). Needs {@code dataPacks.enabled}.
 *
 * @since 1.9.0
 */
public final class WorldPacks {

    private WorldPacks() {
    }

    /** Server starting: the world's packs' tags, then recipes (recipes read tags). */
    public static void serverStarting(MinecraftServer server) {
        load(server);
    }

    /** {@code /reload}, or a world pack switched on or off. */
    public static void reload(@Nullable MinecraftServer server) {
        load(server == null ? FMLCommonHandler.instance().getMinecraftServerInstance() : server);
    }

    private static void load(@Nullable MinecraftServer server) {
        if (!PackRepository.active()) {
            WorldTags.clear();
            WorldRecipes.unload(server);
            return;
        }
        WorldTags.load();
        WorldRecipes.load(server);
        if (server != null && !server.isDedicatedServer() && FMLCommonHandler.instance().getSide().isClient()) {
            // A local game's client shares the registry: its recipe book table is rebuilt on the client thread.
            com.exiledradio.backportcore.datapack.client.WorldPackSyncClient.rebuildLater();
        }
        WorldPackSync.loaded(server);
    }

    /** Server stopped: the world's recipes and tags go, so the next world in this game does not see them. */
    public static void serverStopped() {
        try {
            WorldRecipes.unload(null);
        } catch (RuntimeException e) {
            // Never stop a server from stopping.
            com.exiledradio.backportcore.BackportCore.LOGGER.error("World data pack recipes could not be taken out.", e);
        }
        WorldTags.clear();
        WorldPackSync.serverStopped();
    }
}
