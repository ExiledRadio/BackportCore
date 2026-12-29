package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.client.WorldPackSyncClient;
import com.exiledradio.backportcore.datapack.registry.DataRegistries;
import com.exiledradio.backportcore.enchantment.ModernEnchantments;
import com.exiledradio.backportcore.loot.LootModifiers;
import com.exiledradio.backportcore.recipe.WorldRecipes;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.tag.PackTagOres;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.tag.WorldTags;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.RecipeBook;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
        // The server names its folder; Forge knows none before the first world is there.
        File world = server.getActiveAnvilConverter().getFile(server.getFolderName(), "datapacks").getParentFile();
        // Until the server has started (serverStarted): the packs' folders are read once for all that follows.
        PackFolders.begin(world);
        if (!PackRepository.active()) {
            PackRepository.enterWorld(world);
            // Nothing is read, but what the world's save already holds stays registered.
            enterEntries(world);
            return;
        }
        PackRepository.enterWorld(world);
        boolean chooses = PackRepository.worldChoosesGlobal();
        if (chooses || scannedForWorld) {
            Tags.reload();
        }
        scannedForWorld = chooses;
        List<PackRepository.Pack> packs = PackRepository.worldPacks();
        DataPacks.worldOpened(packs);
        enterEntries(world);
        if (!chooses && packs.isEmpty()) {
            ModernEnchantments.load(true);
            DataStructures.loadForWorld();
            return;
        }
        BackportCore.LOGGER.info("Data packs of this world: {}; drop-in packs on: {}.", packs,
                PackRepository.enabledGlobalPacks());
        WorldTags.load();
        PackTagOres.load();
        DataStructures.loadForWorld();
        ModernEnchantments.load(true);
        DataRegistries.worldOpened(world);
    }

    /** The registry entries the world's packs need, and those its save already has ({@link WorldEntries}). */
    private static void enterEntries(File world) {
        WorldEntries.closed();
        try {
            PackWorlds.worldOpened(world,
                    FMLCommonHandler.instance().getMinecraftServerInstance());
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("This world's data packs' dimensions could not be read; it is generated without them.", e);
        }
        try {
            ModernEnchantments.worldOpened(world);
            SuppliedBlocks.worldOpened(world, PackRepository.active());
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("This world's data packs' enchantments and blocks could not all be registered.", e);
        }
    }

    /** Server starting: the world's packs' tags, then recipes (recipes read tags). */
    public static void serverStarting(MinecraftServer server) {
        load(server);
    }

    /** The server has started, the packs' functions too. */
    public static void serverStarted() {
        PackFolders.end();
    }

    /** {@code /reload}, or a world pack switched on or off. */
    public static void reload(@Nullable MinecraftServer server) {
        load(server == null ? FMLCommonHandler.instance().getMinecraftServerInstance() : server);
        LootModifiers.reload();
        DataPacks.reloadTemplates(PackRepository.worldPacks());
    }

    private static void load(@Nullable MinecraftServer server) {
        PackFolders.<RuntimeException>once(() -> loadAll(server));
    }

    private static void loadAll(@Nullable MinecraftServer server) {
        if (!PackRepository.active()) {
            WorldTags.clear();
            PackTagOres.load();
            WorldRecipes.unload(server);
            return;
        }
        WorldTags.load();
        PackTagOres.load();
        WorldRecipes.load(server);
        if (server != null && !server.isDedicatedServer() && FMLCommonHandler.instance().getSide().isClient()) {
            // A local game's client shares the registry: its recipe book table is rebuilt on the client thread.
            // Recipe ids may have moved, so it takes over what the server's books know (copied here, on the server thread).
            Map<UUID, RecipeBook> books = new HashMap<UUID, RecipeBook>();
            if (server.getPlayerList() != null) {
                for (EntityPlayerMP p : server.getPlayerList().getPlayers()) {
                    RecipeBook copy = new RecipeBook();
                    copy.copyFrom(p.getRecipeBook());
                    books.put(p.getUniqueID(), copy);
                }
            }
            WorldPackSyncClient.rebuildLater(books);
        }
        WorldPackSync.loaded(server);
        PackResources.loaded(server);
    }

    /** Server stopped: the world's recipes and tags go, so the next world in this game does not see them. */
    public static void serverStopped() {
        PackFolders.clear();
        try {
            WorldRecipes.unload(null);
        } catch (RuntimeException e) {
            // Never stop a server from stopping.
            BackportCore.LOGGER.error("World data pack recipes could not be taken out.", e);
        }
        WorldTags.clear();
        WorldPackSync.serverStopped();
        PackResources.closed();
        WorldEntries.closed();
        ModernEnchantments.worldClosed();
        SuppliedBlocks.worldClosed();
        PackWorlds.closed();
        try {
            DataPacks.worldOpened(null);
            PackRepository.enterWorld(null);
            if (scannedForWorld) {
                scannedForWorld = false;
                Tags.reload();
            }
            PackTagOres.restore();
            DataRegistries.worldClosed();
            DataStructures.loadForWorld();
            ModernEnchantments.load(false);
            LootModifiers.reload();
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("The closed world's data packs could not be taken out.", e);
        }
    }
}
