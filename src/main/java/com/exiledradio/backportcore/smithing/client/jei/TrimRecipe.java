package com.exiledradio.backportcore.smithing.client.jei;

import com.exiledradio.backportcore.smithing.ArmorTrims;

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
 * One trim pattern's page: its template, every trimmable armor piece, every material. Steps through each piece in
 * each material: the piece changes every second and the material with it, so a full round shows every pairing.
 *
 * <p>A look-up narrows it: an armor piece (or a trimmed piece as the result) to that piece, a material to that
 * material, a trimmed piece in this pattern to its own trim.
 */
@SideOnly(Side.CLIENT)
final class TrimRecipe extends CyclingPage {

    final ArmorTrims.Pattern pattern;
    private final ItemStack template;
    private final List<ItemStack> armor;
    private final List<ArmorTrims.Material> materials;

    TrimRecipe(ArmorTrims.Pattern pattern, List<ItemStack> armor, List<ArmorTrims.Material> materials) {
        this.pattern = pattern;
        this.template = new ItemStack(pattern.template());
        this.armor = armor;
        this.materials = materials;
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        List<List<ItemStack>> inputs = new ArrayList<List<ItemStack>>();
        inputs.add(SmithingJei.one(this.template));
        inputs.add(this.armor);
        List<ItemStack> additions = new ArrayList<ItemStack>();
        for (ArmorTrims.Material m : this.materials) {
            additions.addAll(m.examples());
        }
        inputs.add(additions);
        ingredients.setInputLists(VanillaTypes.ITEM, inputs);
        // One result per piece for look-ups (JEI tells items apart by item and damage, not by the trim).
        List<ItemStack> outputs = new ArrayList<ItemStack>(this.armor.size());
        ArmorTrims.Material first = this.materials.get(0);
        for (ItemStack a : this.armor) {
            outputs.add(ArmorTrims.apply(a, this.pattern, first));
        }
        ingredients.setOutputLists(VanillaTypes.ITEM, SmithingJei.one(outputs));
    }

    @Override
    Combos combos(IFocus<?> focus) {
        List<ItemStack> bases = new ArrayList<ItemStack>();
        for (ItemStack a : this.armor) {
            if (!SmithingJei.hidden(a)) {
                bases.add(a);
            }
        }
        List<ArmorTrims.Material> mats = new ArrayList<ArmorTrims.Material>(this.materials);
        ItemStack addition = null;
        Object value = focus == null ? null : focus.getValue();
        if (value instanceof ItemStack && !((ItemStack) value).isEmpty()) {
            ItemStack f = (ItemStack) value;
            if (f.getItem() instanceof ItemArmor) {
                List<ItemStack> same = new ArrayList<ItemStack>();
                for (ItemStack b : this.armor) {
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
                ArmorTrims.Material m = ArmorTrims.material(f);
                if (m != null && mats.contains(m)) {
                    mats.clear();
                    mats.add(m);
                    addition = f.copy();
                    addition.setCount(1);
                }
            }
        }
        return new Pairs(bases, mats, addition);
    }

    /** Every base with every material: entry i is base i mod n, in the material (round + base) mod m. */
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
            return this.bases.size() * this.mats.size();
        }

        @Override
        Combo get(int index) {
            int n = this.bases.size();
            int round = index / n;
            int b = index % n;
            ArmorTrims.Material m = this.mats.get((round + b) % this.mats.size());
            ItemStack base = this.bases.get(b);
            ItemStack add = this.addition;
            if (add == null) {
                List<ItemStack> examples = m.examples();
                add = examples.get(round % examples.size()).copy();
                add.setCount(1);
            }
            return new Combo(TrimRecipe.this.template, base, add, ArmorTrims.apply(base, TrimRecipe.this.pattern, m));
        }
    }
}
