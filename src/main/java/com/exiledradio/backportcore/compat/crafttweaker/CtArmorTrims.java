package com.exiledradio.backportcore.compat.crafttweaker;

import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.tweak.RecipeTweaks;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.item.IIngredient;
import crafttweaker.api.item.IItemStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.ArrayList;
import java.util.Arrays;

import javax.annotation.Nullable;

/**
 * {@code mods.backport.ArmorTrims}: Core's trim patterns and materials, which Trails &amp; Tales and Tricky Trials
 * Backport register. Changes apply as the script runs, before the first resource load stitches the palettes.
 */
@ZenRegister
@ZenClass("mods.backport.ArmorTrims")
public final class CtArmorTrims {

    private static final String SYSTEM = RecipeTweaks.ARMOR_TRIMS;

    private CtArmorTrims() {
    }

    /**
     * A material: {@code item} in the addition slot trims in it.
     *
     * @param palette its palette, {@code <ns>:<path>} for {@code <ns>:textures/trims/color_palettes/<path>.png}
     * @param color   the tooltip color, 0xRRGGBB
     */
    @ZenMethod
    public static void addMaterial(String id, final IIngredient item, String palette, int color) {
        final ResourceLocation name = id(id);
        final ResourceLocation paletteId = id(palette);
        if (name == null || paletteId == null || item == null) {
            Ct.error(SYSTEM, "addMaterial needs an id, an item, a palette and a color.");
            return;
        }
        final Ingredient ingredient = Ct.ingredient(item);
        final int rgb = color & 0xFFFFFF;
        Ct.now(SYSTEM, "add material " + name + " from " + item.toCommandString(), () -> {
            ArmorTrims.removeMaterial(name);
            ArmorTrims.registerMaterial(name, stack -> Ct.matches(item, stack),
                    () -> new ArrayList<ItemStack>(Arrays.asList(ingredient.getMatchingStacks())), paletteId, rgb);
        });
    }

    @ZenMethod
    public static void removeMaterial(String id) {
        final ResourceLocation name = id(id);
        if (name == null) {
            Ct.error(SYSTEM, "removeMaterial needs an id.");
            return;
        }
        Ct.now(SYSTEM, "remove material " + name, () -> {
            if (!ArmorTrims.removeMaterial(name)) {
                Ct.error(SYSTEM, "no material " + name + ". Run /backporttweaks armortrims for the list.");
            }
        });
    }

    /**
     * A pattern: {@code template} in the template slot trims with it. Its textures are
     * {@code <ns>:textures/trims/models/armor/<path>.png} and {@code <path>_leggings.png}, from a resource pack.
     */
    @ZenMethod
    public static void addPattern(String id, IItemStack template) {
        final ResourceLocation name = id(id);
        final ItemStack stack = Ct.stack(template);
        if (name == null || stack.isEmpty()) {
            Ct.error(SYSTEM, "addPattern needs an id and a template item.");
            return;
        }
        final Item item = stack.getItem();
        Ct.now(SYSTEM, "add pattern " + name + " from " + template.toCommandString(), () -> {
            ArmorTrims.removePattern(name);
            ArmorTrims.registerPattern(name, () -> item, name, false);
        });
    }

    @ZenMethod
    public static void removePattern(String id) {
        final ResourceLocation name = id(id);
        if (name == null) {
            Ct.error(SYSTEM, "removePattern needs an id.");
            return;
        }
        Ct.now(SYSTEM, "remove pattern " + name, () -> {
            if (!ArmorTrims.removePattern(name)) {
                Ct.error(SYSTEM, "no pattern " + name + ". Run /backporttweaks armortrims for the list.");
            }
        });
    }

    @Nullable
    private static ResourceLocation id(String id) {
        return id == null || id.isEmpty() || id.indexOf(':') <= 0 ? null : new ResourceLocation(id);
    }
}
