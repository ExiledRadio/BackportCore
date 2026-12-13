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

    /** The drop-in packs were scanned for a world's own choice of them. */
    private static boolean scannedForWorld;

    private WorldPacks() {
    }

    /**
     * Before the world loads, so it reaches the first chunks (since 1.9.0): the world's own choice of drop-in packs is
     * in force ({@link PackRepository#enterWorld}), its packs' structures join world generation, and its tags,
     * enchantment values and registries are read. Recipes follow in {@link #serverStarting}.
     */
    public static void serverAboutToStart(MinecraftServer server) {
        if (!PackRepository.active()) {
            return;
        }
        // The server names its folder; Forge knows none before the first world is there.
        java.io.File world = server.getActiveAnvilConverter().getFile(server.getFolderName(), "datapacks").getParentFile();
        PackRepository.enterWorld(world);
        boolean chooses = PackRepository.worldChoosesGlobal();
        if (chooses || scannedForWorld) {
            com.exiledradio.backportcore.tag.Tags.reload();
        }
        scannedForWorld = chooses;
        java.util.List<PackRepository.Pack> packs = PackRepository.worldPacks();
        com.exiledradio.backportcore.structure.DataPacks.worldOpened(packs);
        if (!chooses && packs.isEmpty()) {
            com.exiledradio.backportcore.structure.DataStructures.loadForWorld();
            return;
        }
        com.exiledradio.backportcore.BackportCore.LOGGER.info("Data packs of this world: {}; drop-in packs on: {}.", packs,
                PackRepository.enabledGlobalPacks());
        WorldTags.load();
        com.exiledradio.backportcore.structure.DataStructures.loadForWorld();
        com.exiledradio.backportcore.enchantment.ModernEnchantments.load(true);
        com.exiledradio.backportcore.datapack.registry.DataRegistries.reloadServer();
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
            // Recipe ids may have moved, so it takes over what the server's books know (copied here, on the server thread).
            java.util.Map<java.util.UUID, net.minecraft.stats.RecipeBook> books = new java.util.HashMap<java.util.UUID, net.minecraft.stats.RecipeBook>();
            if (server.getPlayerList() != null) {
                for (net.minecraft.entity.player.EntityPlayerMP p : server.getPlayerList().getPlayers()) {
                    net.minecraft.stats.RecipeBook copy = new net.minecraft.stats.RecipeBook();
                    copy.copyFrom(p.getRecipeBook());
                    books.put(p.getUniqueID(), copy);
                }
            }
            com.exiledradio.backportcore.datapack.client.WorldPackSyncClient.rebuildLater(books);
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
        try {
            com.exiledradio.backportcore.structure.DataPacks.worldOpened(null);
            PackRepository.enterWorld(null);
            if (scannedForWorld) {
                scannedForWorld = false;
                com.exiledradio.backportcore.tag.Tags.reload();
            }
            com.exiledradio.backportcore.structure.DataStructures.loadForWorld();
        } catch (RuntimeException e) {
            com.exiledradio.backportcore.BackportCore.LOGGER.error("The closed world's data packs could not be taken out.", e);
        }
    }
}
