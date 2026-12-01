package com.exiledradio.backportcore.smithing.client.jei;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.duplicate.DuplicateBlocks;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.smithing.SmithingTemplates;

import mezz.jei.api.IJeiHelpers;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.ingredients.IIngredientBlacklist;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;

import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 1.20's smithing table in JEI and HEI, as modern JEI's Smithing category: template + base + addition make the
 * result, with 1.20's armor stand preview of the result beside the slots ({@link SmithingCategory}).
 *
 * <ul>
 * <li>Armor trims: one page per pattern ({@link TrimRecipe}). It steps through every trimmable armor piece in every
 * trim material, the slots in step and the stand wearing the result, so a template's look can be seen before it is
 * found. Looking up a template shows its page; an armor piece, every pattern on it; a material, every pattern in it;
 * a trimmed piece, its own trim.</li>
 * <li>Netherite upgrades and other transforms that take a template ({@link SmithingTemplates#list}), one page each.</li>
 * </ul>
 *
 * <p>Which armor: {@link ArmorTrims#isTrimmable}, as the table decides, so other mods' armor is on the pages and
 * what Core's {@code armor_trim_icons.json} marks untrimmable is not. Each piece is drawn by the game's own trim
 * rendering (the item model's overlay, the armor stand's trim layer), so the page shows a trim as it looks in game,
 * with the Trims on Modded Armor setting as it is.
 *
 * <p>Shown only when a smithing table with the template slot is in the game ({@link SmithingTemplates#templateSlot},
 * Trails &amp; Tales Backport's). Only JEI or HEI loads this class, on the client.
 */
@JEIPlugin
@SideOnly(Side.CLIENT)
public final class SmithingJei implements IModPlugin {

    public static final String UID = BackportCore.MOD_ID + ".smithing";

    /** Smithing tables that open 1.20's three-slot screen, as their mods name them. */
    private static final String[] TABLES = {
            "trailsandtalesbackport:smithing_table",
            "villagerbackport:smithing_table",
            "netherupdatebackport:smithing_table",
    };

    static IJeiHelpers helpers;

    /** @return true if the category is in the game: some mod brings templates and some table has their slot */
    public static boolean shown() {
        return SmithingTemplates.templateSlot();
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registry) {
        if (shown()) {
            helpers = registry.getJeiHelpers();
            registry.addRecipeCategories(new SmithingCategory(registry.getJeiHelpers().getGuiHelper(), icon()));
        }
    }

    @Override
    public void register(IModRegistry registry) {
        if (!shown()) {
            return;
        }
        helpers = registry.getJeiHelpers();
        List<Object> recipes = new ArrayList<Object>();
        for (SmithingTemplates.Recipe r : SmithingTemplates.list()) {
            if (!r.trim && !r.templates.isEmpty() && !r.bases.isEmpty() && !r.additions.isEmpty()) {
                recipes.add(new UpgradeRecipe(r));
            }
        }
        List<ItemStack> armor = trimmableArmor();
        List<ArmorTrims.Material> materials = new ArrayList<ArmorTrims.Material>();
        for (ArmorTrims.Material m : ArmorTrims.materials()) {
            if (!m.examples().isEmpty()) {
                materials.add(m);
            }
        }
        int trims = 0;
        if (!armor.isEmpty() && !materials.isEmpty()) {
            for (ArmorTrims.Pattern p : ArmorTrims.patterns()) {
                if (p.template() != null) {
                    recipes.add(new TrimRecipe(p, armor, materials));
                    trims++;
                }
            }
        }
        registry.addRecipes(recipes, UID);
        for (ItemStack table : tables()) {
            registry.addRecipeCatalyst(table, UID);
        }
        BackportCore.LOGGER.info("JEI smithing: {} trim pages ({} armor pieces, {} materials), {} other recipes.",
                trims, armor.size(), materials.size(), recipes.size() - trims);
    }

    /**
     * Every armor piece the table trims, in item registry order (1.20's {@code trimmable_armor}, with other mods'
     * armor after it). The hidden half of a duplicated pair is left out.
     */
    static List<ItemStack> trimmableArmor() {
        Set<Item> hidden = DuplicateBlocks.hiddenItems();
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (Item item : ForgeRegistries.ITEMS) {
            if (!(item instanceof ItemArmor) || hidden.contains(item)) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            try {
                if (ArmorTrims.isTrimmable(stack)) {
                    out.add(stack);
                }
            } catch (RuntimeException e) {
                BackportCore.LOGGER.debug("JEI smithing: skipped {}", item.getRegistryName(), e);
            }
        }
        return out;
    }

    /** The smithing tables in the game that are not hidden. */
    static List<ItemStack> tables() {
        Set<Item> hidden = DuplicateBlocks.hiddenItems();
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (String id : TABLES) {
            Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
            if (item != null && !hidden.contains(item)) {
                out.add(new ItemStack(item));
            }
        }
        return out;
    }

    private static ItemStack icon() {
        List<ItemStack> tables = tables();
        return tables.isEmpty() ? new ItemStack(net.minecraft.init.Blocks.ANVIL) : tables.get(0);
    }

    /** @return true if JEI hides this stack (its blacklist), so the pages leave it out as JEI's own slots would */
    static boolean hidden(ItemStack stack) {
        if (helpers == null) {
            return false;
        }
        try {
            IIngredientBlacklist blacklist = helpers.getIngredientBlacklist();
            return blacklist.isIngredientBlacklisted(stack);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static <T> List<T> one(T t) {
        return Collections.singletonList(t);
    }
}
