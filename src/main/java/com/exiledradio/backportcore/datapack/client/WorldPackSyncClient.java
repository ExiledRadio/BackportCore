package com.exiledradio.backportcore.datapack.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.WorldPackSync;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.recipebook.IRecipeShownListener;
import net.minecraft.client.gui.recipebook.RecipeList;
import net.minecraft.client.util.RecipeBookClient;
import net.minecraft.client.util.SearchTree;
import net.minecraft.client.util.SearchTreeManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.stats.RecipeBook;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
                rebuild(null);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("World pack data from the server could not be applied.", e);
            }
            WorldPackSync.answer(root.getInteger("gen"));
        });
    }

    /** From the network thread: the registry entries of the server's world, before its first chunk. */
    public static void receiveEntries(final NBTTagCompound root) {
        final Minecraft mc = Minecraft.getMinecraft();
        listen();
        mc.addScheduledTask(() -> {
            if (mc.isIntegratedServerRunning()) {
                return;
            }
            try {
                WorldPackSync.applyEntries(root);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("The server's data packs' enchantments and blocks could not be registered here.", e);
            }
        });
    }

    /** From the network thread, before the join packet, which waits for the client thread behind this. */
    public static void receiveWorlds(final NBTTagCompound root) {
        final Minecraft mc = Minecraft.getMinecraft();
        listen();
        mc.addScheduledTask(() -> {
            if (mc.isIntegratedServerRunning()) {
                return;
            }
            try {
                com.exiledradio.backportcore.worldgen.pack.host.PackWorlds.read(root);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("The server's data packs' dimensions and biomes could not be registered here.", e);
            }
        });
    }

    /** A local game's server changed the recipes: the recipe book table again, on the client thread. */
    public static void rebuildLater(final Map<UUID, RecipeBook> books) {
        final Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(() -> rebuild(mc.player == null ? null : books.get(mc.player.getUniqueID())));
    }

    /**
     * The recipe book's table from the registry, then, as after a recipe book packet, which of it the player knows: a
     * new table knows nothing, and the book stayed empty until the next recipe was unlocked.
     *
     * @param known what the player knows by the registry's ids now, or null when the client's own book is right
     */
    private static void rebuild(@Nullable RecipeBook known) {
        RecipeBookClient.rebuildTable();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) {
            return;
        }
        RecipeBook book = mc.player.getRecipeBook();
        if (known != null) {
            book.copyFrom(known);
        }
        for (RecipeList list : RecipeBookClient.ALL_RECIPES) {
            list.updateKnownRecipes(book);
        }
        search(mc);
        if (mc.currentScreen instanceof IRecipeShownListener) {
            ((IRecipeShownListener) mc.currentScreen).recipesUpdated();
        }
    }

    /** The book's search holds the old table's lists, which the new table's are not: it finds nothing until it has these. */
    @SuppressWarnings("unchecked")
    private static void search(Minecraft mc) {
        Object tree = mc.getSearchTree(SearchTreeManager.RECIPES);
        if (tree == null || tree.getClass() != SearchTree.class) {
            // Another mod's own search.
            return;
        }
        try {
            SearchTree<RecipeList> recipes = (SearchTree<RecipeList>) tree;
            List<RecipeList> contents = ObfuscationReflectionHelper.getPrivateValue(SearchTree.class, recipes, "field_194048_e");
            Map<RecipeList, Integer> numbers = ObfuscationReflectionHelper.getPrivateValue(SearchTree.class, recipes, "field_194049_f");
            contents.clear();
            numbers.clear();
            for (RecipeList list : RecipeBookClient.ALL_RECIPES) {
                numbers.put(list, contents.size());
                contents.add(list);
            }
            recipes.recalculate();
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("The recipe book's search could not be filled again.", e);
        }
    }

    /** A data pack changed (or gave back) a banner pattern's picture: the banners' finished textures are made again. */
    public static void bannerPicturesChanged() {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            for (net.minecraft.client.renderer.BannerTextures.Cache cache : new net.minecraft.client.renderer.BannerTextures.Cache[] {
                    net.minecraft.client.renderer.BannerTextures.BANNER_DESIGNS, net.minecraft.client.renderer.BannerTextures.SHIELD_DESIGNS}) {
                try {
                    Map<?, ?> made = ObfuscationReflectionHelper.getPrivateValue(net.minecraft.client.renderer.BannerTextures.Cache.class, cache,
                            "field_187479_a");
                    made.clear();
                } catch (RuntimeException e) {
                    BackportCore.LOGGER.debug("Banner textures not cleared: {}", e.toString());
                }
            }
        });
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
