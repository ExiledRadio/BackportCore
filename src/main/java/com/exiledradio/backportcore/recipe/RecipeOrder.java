package com.exiledradio.backportcore.recipe;

import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.RegistryNamespaced;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Patch P144: which crafting recipe 1.12.2 picks when two fit the same grid. 1.12.2 takes the first in registration
 * order; today's game loads recipes sorted by id (path first, then namespace: {@code Identifier.compareTo}) and takes
 * the first that matches. With {@code recipes.modernRecipeOrder} on, {@code CraftingManager}'s three lookups walk the
 * recipes in today's order; off (the default), they walk the registry as 1.12.2 does.
 *
 * @since 1.9.0
 */
public final class RecipeOrder {

    /** Today's order of ids: path, then namespace. */
    public static final Comparator<ResourceLocation> MODERN = (a, b) -> {
        int c = a.getPath().compareTo(b.getPath());
        return c != 0 ? c : a.getNamespace().compareTo(b.getNamespace());
    };

    private static volatile List<IRecipe> sorted = Collections.emptyList();
    private static volatile int sortedSize = -1;

    private RecipeOrder() {
    }

    /** Called by the patch in place of {@code REGISTRY.iterator()}. */
    public static Iterator<IRecipe> iterator(RegistryNamespaced<ResourceLocation, IRecipe> registry) {
        if (!CoreConfig.recipes.modernRecipeOrder) {
            return registry.iterator();
        }
        int size = registry.getKeys().size();
        List<IRecipe> list = sorted;
        if (size != sortedSize) {
            list = sort(registry);
            sorted = list;
            sortedSize = size;
        }
        return list.iterator();
    }

    /** @return every recipe in today's order; a recipe with no name comes last, in registry order */
    public static List<IRecipe> sort(Iterable<IRecipe> recipes) {
        List<IRecipe> out = new ArrayList<IRecipe>();
        for (IRecipe r : recipes) {
            out.add(r);
        }
        // A stable sort: equal ids keep registry order.
        out.sort((a, b) -> {
            ResourceLocation x = a.getRegistryName();
            ResourceLocation y = b.getRegistryName();
            if (x == null || y == null) {
                return x == null ? (y == null ? 0 : 1) : -1;
            }
            return MODERN.compare(x, y);
        });
        return Collections.unmodifiableList(out);
    }

    /** Forgets the order, for a new server (recipes may have changed). */
    public static void reset() {
        sorted = Collections.emptyList();
        sortedSize = -1;
    }
}
