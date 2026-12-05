package com.exiledradio.backportcore.smithing.client.jei;

import com.exiledradio.backportcore.BackportCore;

import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IDrawableStatic;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The Smithing page: 1.20's smithing table row (template, base, addition, arrow, result) on the left and the armor
 * stand preview of the result on the right, as on 1.20's smithing screen.
 */
@SideOnly(Side.CLIENT)
final class SmithingCategory implements IRecipeCategory<IRecipeWrapper> {

    static final int TEMPLATE = 0;
    static final int BASE = 1;
    static final int ADDITION = 2;
    static final int RESULT = 3;

    static final int WIDTH = 150;
    static final int HEIGHT = 64;
    /** The slot row's top. */
    static final int ROW_Y = 23;
    static final int RESULT_X = 82;
    /** The stand's feet and size, in the space right of the row (1.20's screen: scale 25). */
    static final int STAND_X = 128;
    static final int STAND_Y = 60;
    static final int STAND_SCALE = 25;

    private static final ResourceLocation CRAFTING = new ResourceLocation("minecraft", "textures/gui/container/crafting_table.png");

    private final IDrawable background;
    private final IDrawable icon;
    private final IDrawableStatic slot;
    private final IDrawableStatic arrow;

    SmithingCategory(IGuiHelper gui, ItemStack table) {
        this.background = gui.createBlankDrawable(WIDTH, HEIGHT);
        this.icon = gui.createDrawableIngredient(table);
        this.slot = gui.getSlotDrawable();
        // The crafting table's arrow, 22 by 15 inside its gray.
        this.arrow = gui.createDrawable(CRAFTING, 89, 34, 24, 17);
    }

    @Override
    public String getUid() {
        return SmithingJei.UID;
    }

    @Override
    public String getTitle() {
        return I18n.format("jei.backportcore.smithing");
    }

    @Override
    public String getModName() {
        // Smithing templates and trims are 1.20 content: credit Trails & Tales, whose templates make this page show.
        ModContainer tt = Loader.instance().getIndexedModList().get("trailsandtalesbackport");
        return tt != null ? tt.getName() : BackportCore.MOD_NAME;
    }

    @Override
    public IDrawable getBackground() {
        return this.background;
    }

    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public void drawExtras(Minecraft minecraft) {
        this.slot.draw(minecraft, 0, ROW_Y);
        this.slot.draw(minecraft, 18, ROW_Y);
        this.slot.draw(minecraft, 36, ROW_Y);
        this.arrow.draw(minecraft, 56, ROW_Y);
        this.slot.draw(minecraft, RESULT_X, ROW_Y);
    }

    @Override
    public void setRecipe(IRecipeLayout layout, IRecipeWrapper recipe, IIngredients ingredients) {
        IGuiItemStackGroup stacks = layout.getItemStacks();
        stacks.init(TEMPLATE, true, 0, ROW_Y);
        stacks.init(BASE, true, 18, ROW_Y);
        stacks.init(ADDITION, true, 36, ROW_Y);
        stacks.init(RESULT, false, RESULT_X, ROW_Y);
        IFocus<?> focus = layout.getFocus();
        if (recipe instanceof Page) {
            ((Page) recipe).show(stacks, focus);
        } else {
            stacks.set(ingredients);
        }
    }

    /** A recipe that fills its own slots and draws the stand. */
    interface Page extends IRecipeWrapper {
        void show(IGuiItemStackGroup stacks, IFocus<?> focus);
    }
}
