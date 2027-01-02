package com.exiledradio.backportcore.recipe.book.client;

import com.exiledradio.backportcore.util.ModOwner;

import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.recipebook.RecipeList;
import net.minecraft.client.util.RecipeBookClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * One entry in the recipe book for what later versions make by one recipe: a crafting table of crimson planks, sticks
 * of bamboo. 1.12.2's recipes name their planks, so a backport brings a second recipe for the same item, and 1.12.2's
 * have no group for it to join: the book showed two crafting tables. Here the backport's goes into vanilla's entry.
 *
 * @since 1.9.7
 */
public final class BookTwins {

    /** A new player in a world: before the packet that says which recipes they know. */
    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent event) {
        if (event.getEntity() instanceof EntityPlayerSP) {
            join();
            // Also when that changed nothing: a world's data packs made the table again before there was a player.
            BookSearch.refill();
        }
    }

    /**
     * Puts the backports' entries into vanilla's for the same item. To be called after each
     * {@link RecipeBookClient#rebuildTable()}; again on the same table it changes nothing.
     *
     * @return whether anything changed
     */
    public static boolean join() {
        List<RecipeList> vanilla = new ArrayList<>();
        List<RecipeList> backports = new ArrayList<>();
        for (RecipeList list : RecipeBookClient.ALL_RECIPES) {
            if (isVanillas(list)) {
                vanilla.add(list);
            } else if (isBackports(list)) {
                backports.add(list);
            }
        }
        boolean changed = false;
        for (RecipeList list : backports) {
            RecipeList twin = withResult(vanilla, list.getRecipes().get(0).getRecipeOutput());
            if (twin != null) {
                list.getRecipes().forEach(twin::add);
                RecipeBookClient.ALL_RECIPES.remove(list);
                RecipeBookClient.RECIPES_BY_TAB.values().forEach(tab -> tab.remove(list));
                changed = true;
            }
        }
        return changed;
    }

    private static RecipeList withResult(List<RecipeList> lists, ItemStack result) {
        for (RecipeList list : lists) {
            ItemStack made = list.getRecipes().get(0).getRecipeOutput();
            if (ItemStack.areItemsEqual(made, result) && ItemStack.areItemStackTagsEqual(made, result)) {
                return list;
            }
        }
        return null;
    }

    /** An entry vanilla's ungrouped recipe began. */
    private static boolean isVanillas(RecipeList list) {
        IRecipe first = list.getRecipes().isEmpty() ? null : list.getRecipes().get(0);
        return first != null && first.getGroup().isEmpty() && "minecraft".equals(domain(first));
    }

    private static boolean isBackports(RecipeList list) {
        if (list.getRecipes().isEmpty() || !list.hasSingleResultItem()) {
            return false;
        }
        for (IRecipe recipe : list.getRecipes()) {
            if (!ModOwner.isFamily(Loader.instance().getIndexedModList().get(domain(recipe)))) {
                return false;
            }
        }
        return true;
    }

    private static String domain(IRecipe recipe) {
        ResourceLocation name = recipe.getRegistryName();
        return name == null ? "" : name.getNamespace();
    }
}
