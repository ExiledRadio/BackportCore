package com.exiledradio.backportcore.smithing.client.jei;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.smithing.TrimRecipes;

import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeRegistryPlugin;
import mezz.jei.api.recipe.IRecipeWrapper;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The trim pages, looked up when asked rather than fixed at JEI's start: JEI may start before Core reads the data
 * packs' trim materials (both at load complete, in mod order), and the items packs give a material can change with
 * {@code /reload}. One page per pattern with a template ({@link TrimRecipe}); each page reads the materials and armor
 * from {@link TrimRecipes} each time it is laid out, and the page list is made again only when a pattern comes or goes.
 *
 * <p>Look-ups, as modern JEI: a template finds its page; a trimmable armor piece (input, or output, trimmed or not),
 * a material's item (with or without the component a pack gives it) or a smithing table finds every page.
 */
@SideOnly(Side.CLIENT)
final class TrimPages implements IRecipeRegistryPlugin {

    private int generation = Integer.MIN_VALUE;
    private final Map<ArmorTrims.Pattern, TrimRecipe> byPattern = new LinkedHashMap<ArmorTrims.Pattern, TrimRecipe>();
    private List<TrimRecipe> pages = Collections.emptyList();

    /** @return every trim page, the same objects as long as their patterns stay */
    synchronized List<TrimRecipe> pages() {
        int g = TrimRecipes.generation();
        if (g != this.generation) {
            this.generation = g;
            List<TrimRecipe> out = new ArrayList<TrimRecipe>();
            List<ItemStack> armor = TrimRecipes.armor();
            List<ArmorTrims.Material> materials = TrimRecipes.materials();
            if (!armor.isEmpty() && !materials.isEmpty()) {
                for (ArmorTrims.Pattern p : TrimRecipes.patterns()) {
                    TrimRecipe page = this.byPattern.get(p);
                    if (page == null) {
                        page = new TrimRecipe(p);
                        this.byPattern.put(p, page);
                    }
                    out.add(page);
                }
            }
            this.pages = Collections.unmodifiableList(out);
            BackportCore.LOGGER.info("JEI smithing: {} trim pages ({} armor pieces, {} materials).", out.size(), armor.size(),
                    materials.size());
        }
        return this.pages;
    }

    /** @return the pages this look-up finds */
    List<TrimRecipe> pages(IFocus<?> focus) {
        List<TrimRecipe> all = pages();
        Object value = focus == null ? null : focus.getValue();
        if (all.isEmpty() || !(value instanceof ItemStack) || ((ItemStack) value).isEmpty()) {
            return Collections.emptyList();
        }
        ItemStack f = (ItemStack) value;
        if (ArmorTrims.isTrimmable(f)) {
            return all;
        }
        if (focus.getMode() != IFocus.Mode.INPUT) {
            return Collections.emptyList();
        }
        for (ItemStack table : SmithingJei.tables()) {
            if (table.getItem() == f.getItem()) {
                return all;
            }
        }
        Item item = f.getItem();
        for (TrimRecipe page : all) {
            if (page.pattern.template() == item) {
                return Collections.singletonList(page);
            }
        }
        return TrimRecipes.materialsOf(f).isEmpty() ? Collections.<TrimRecipe>emptyList() : all;
    }

    @Override
    public <V> List<String> getRecipeCategoryUids(IFocus<V> focus) {
        return pages(focus).isEmpty() ? Collections.<String>emptyList() : Collections.singletonList(SmithingJei.UID);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends IRecipeWrapper, V> List<T> getRecipeWrappers(IRecipeCategory<T> recipeCategory, IFocus<V> focus) {
        if (!SmithingJei.UID.equals(recipeCategory.getUid())) {
            return Collections.emptyList();
        }
        return (List<T>) (List<?>) pages(focus);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends IRecipeWrapper> List<T> getRecipeWrappers(IRecipeCategory<T> recipeCategory) {
        if (!SmithingJei.UID.equals(recipeCategory.getUid())) {
            return Collections.emptyList();
        }
        return (List<T>) (List<?>) pages();
    }
}
