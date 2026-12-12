package com.exiledradio.backportcore.smithing.client.jei;

import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.smithing.TrimRecipes;

import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IFocus;

import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;

/**
 * One trim pattern's page: its template, every trimmable armor piece, every material's items, data packs' materials
 * included ({@link TrimRecipes}, read each time the page is laid out). Steps through each piece in each material:
 * the piece changes every second and the material with it, so a full round shows every pairing, and the result is
 * always what the table makes of the three shown.
 *
 * <p>A look-up narrows it: an armor piece (or a trimmed piece as the result) to that piece, a material's item to that
 * material (a plain item a pack makes a material shows as the item carrying it), a trimmed piece in this pattern to
 * its own trim.
 */
@SideOnly(Side.CLIENT)
final class TrimRecipe extends CyclingPage {

    final ArmorTrims.Pattern pattern;

    TrimRecipe(ArmorTrims.Pattern pattern) {
        this.pattern = pattern;
    }

    private ItemStack template() {
        return this.pattern.template() == null ? ItemStack.EMPTY : new ItemStack(this.pattern.template());
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        List<ItemStack> armor = TrimRecipes.armor();
        List<ArmorTrims.Material> materials = TrimRecipes.materials();
        List<List<ItemStack>> inputs = new ArrayList<List<ItemStack>>();
        inputs.add(SmithingJei.one(template()));
        inputs.add(armor);
        List<ItemStack> additions = new ArrayList<ItemStack>();
        for (ArmorTrims.Material m : materials) {
            additions.addAll(TrimRecipes.items(m));
        }
        inputs.add(additions);
        ingredients.setInputLists(VanillaTypes.ITEM, inputs);
        // One result per piece (JEI tells items apart by item and damage, not by the trim).
        List<ItemStack> outputs = new ArrayList<ItemStack>(armor.size());
        if (!materials.isEmpty()) {
            for (ItemStack a : armor) {
                outputs.add(ArmorTrims.apply(a, this.pattern, materials.get(0)));
            }
        }
        ingredients.setOutputLists(VanillaTypes.ITEM, SmithingJei.one(outputs));
    }

    @Override
    Combos combos(IFocus<?> focus) {
        List<ItemStack> armor = TrimRecipes.armor();
        List<ItemStack> bases = new ArrayList<ItemStack>();
        for (ItemStack a : armor) {
            if (!SmithingJei.hidden(a)) {
                bases.add(a);
            }
        }
        List<ArmorTrims.Material> mats = TrimRecipes.materials();
        ItemStack addition = null;
        Object value = focus == null ? null : focus.getValue();
        if (value instanceof ItemStack && !((ItemStack) value).isEmpty()) {
            ItemStack f = (ItemStack) value;
            if (f.getItem() instanceof ItemArmor) {
                List<ItemStack> same = new ArrayList<ItemStack>();
                for (ItemStack b : armor) {
                    if (b.getItem() == f.getItem() && b.getMetadata() == f.getMetadata()) {
                        same.add(b);
                    }
                }
                if (!same.isEmpty()) {
                    bases = same;
                }
                ArmorTrims.Trim trim = focus.getMode() == IFocus.Mode.OUTPUT ? ArmorTrims.get(f) : null;
                if (trim != null && trim.pattern == this.pattern && mats.contains(trim.material)) {
                    mats.clear();
                    mats.add(trim.material);
                }
            } else {
                List<ArmorTrims.Material> of = TrimRecipes.materialsOf(f);
                if (!of.isEmpty()) {
                    mats = new ArrayList<ArmorTrims.Material>(of);
                    addition = f;
                }
            }
        }
        if (bases.isEmpty() || mats.isEmpty()) {
            return new Pairs(bases, mats, null);
        }
        return new Pairs(bases, mats, addition);
    }

    /** {@link TrimRecipes#combination}: every base with every material. */
    private final class Pairs extends Combos {

        private final List<ItemStack> bases;
        private final List<ArmorTrims.Material> mats;
        private final ItemStack addition;

        Pairs(List<ItemStack> bases, List<ArmorTrims.Material> mats, ItemStack addition) {
            this.bases = bases;
            this.mats = mats;
            this.addition = addition;
        }

        @Override
        int size() {
            return TrimRecipes.size(this.bases, this.mats);
        }

        @Override
        Combo get(int index) {
            TrimRecipes.Combination c = TrimRecipes.combination(TrimRecipe.this.pattern, this.bases, this.mats, this.addition, index);
            return new Combo(c.template, c.base, c.addition, c.result);
        }
    }
}
