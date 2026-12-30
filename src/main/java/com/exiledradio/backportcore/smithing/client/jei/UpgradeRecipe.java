package com.exiledradio.backportcore.smithing.client.jei;

import com.exiledradio.backportcore.smithing.SmithingTemplates;

import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IFocus;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.oredict.OreDictionary;

import java.util.ArrayList;
import java.util.List;

/** A transform with its template (the netherite upgrade): one page, the stand wearing the result. */
@SideOnly(Side.CLIENT)
final class UpgradeRecipe extends CyclingPage {

    private final SmithingTemplates.Recipe recipe;

    UpgradeRecipe(SmithingTemplates.Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        List<List<ItemStack>> inputs = new ArrayList<List<ItemStack>>();
        inputs.add(this.recipe.templates);
        inputs.add(this.recipe.bases);
        inputs.add(this.recipe.additions);
        ingredients.setInputLists(VanillaTypes.ITEM, inputs);
        List<ItemStack> outputs = new ArrayList<ItemStack>();
        for (ItemStack base : this.recipe.bases) {
            ItemStack out = result(base, this.recipe.additions.get(0));
            if (!out.isEmpty()) {
                outputs.add(out);
            }
        }
        if (outputs.isEmpty() && !this.recipe.example.isEmpty()) {
            outputs.add(this.recipe.example);
        }
        ingredients.setOutputLists(VanillaTypes.ITEM, SmithingJei.one(outputs));
    }

    private ItemStack result(ItemStack base, ItemStack addition) {
        SmithingTemplates.Result r = SmithingTemplates.find(this.recipe.templates.get(0), base, addition);
        return r == null ? this.recipe.example.copy() : r.result();
    }

    @Override
    Combos combos(IFocus<?> focus) {
        List<ItemStack> bases = new ArrayList<ItemStack>(this.recipe.bases);
        List<ItemStack> additions = new ArrayList<ItemStack>(this.recipe.additions);
        Object value = focus == null ? null : focus.getValue();
        if (value instanceof ItemStack && focus.getMode() == IFocus.Mode.INPUT) {
            ItemStack f = (ItemStack) value;
            List<ItemStack> b = matching(bases, f);
            List<ItemStack> a = matching(additions, f);
            if (!b.isEmpty()) {
                bases = b;
            }
            if (!a.isEmpty()) {
                additions = a;
            }
        }
        final List<ItemStack> fb = bases;
        final List<ItemStack> fa = additions;
        final List<ItemStack> templates = this.recipe.templates;
        return new Combos() {
            @Override
            int size() {
                return fb.size() * fa.size();
            }

            @Override
            Combo get(int index) {
                int n = fb.size();
                int round = index / n;
                ItemStack base = fb.get(index % n);
                ItemStack add = fa.get((round + index % n) % fa.size());
                return new Combo(templates.get(round % templates.size()), base, add, result(base, add));
            }
        };
    }

    private static List<ItemStack> matching(List<ItemStack> list, ItemStack f) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack s : list) {
            if (s.getItem() == f.getItem() && (s.getMetadata() == f.getMetadata()
                    || s.getMetadata() == OreDictionary.WILDCARD_VALUE)) {
                out.add(s);
            }
        }
        return out;
    }
}
