package com.exiledradio.backportcore.recipe.book.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.recipebook.RecipeList;
import net.minecraft.client.util.RecipeBookClient;
import net.minecraft.client.util.SearchTree;
import net.minecraft.client.util.SearchTreeManager;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.util.List;
import java.util.Map;

/**
 * The recipe book's search, filled again after the book's table changed.
 *
 * @since 1.9.7
 */
public final class BookSearch {

    private BookSearch() {
    }

    /** The book's search holds the old table's lists, which the new table's are not: it finds nothing until it has these. Does nothing when it has them. */
    @SuppressWarnings("unchecked")
    public static void refill() {
        Object tree = Minecraft.getMinecraft().getSearchTree(SearchTreeManager.RECIPES);
        if (tree == null || tree.getClass() != SearchTree.class) {
            // Another mod's own search.
            return;
        }
        try {
            SearchTree<RecipeList> recipes = (SearchTree<RecipeList>) tree;
            List<RecipeList> contents = ObfuscationReflectionHelper.getPrivateValue(SearchTree.class, recipes, "field_194048_e");
            Map<RecipeList, Integer> numbers = ObfuscationReflectionHelper.getPrivateValue(SearchTree.class, recipes, "field_194049_f");
            if (contents.equals(RecipeBookClient.ALL_RECIPES)) {
                return;
            }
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
}
