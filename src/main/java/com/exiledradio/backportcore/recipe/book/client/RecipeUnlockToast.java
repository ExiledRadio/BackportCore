package com.exiledradio.backportcore.recipe.book.client;

import com.exiledradio.backportcore.presentation.VanillaRevisions;

import net.minecraft.client.gui.toasts.GuiToast;
import net.minecraft.client.gui.toasts.IToast;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.13's one "New Recipes Unlocked!" toast for every recipe: crafting recipes (vanilla's {@code RecipeToast.addOrUpdate}
 * comes here, P94) and every smelting book's (the furnace, 1.14's smoker, blast furnace and campfire). Each recipe
 * keeps its block, drawn small behind its output as 1.13 and 1.14 draw {@code getToastSymbol()}: the crafting table,
 * or the book's {@code toastIcon}. Recipes unlocked while it shows join it, and it cycles through them (1.14's
 * {@code RecipeToast}). Under the toasts' 1.12.2 look it is 1.12.2's toast: the outputs only.
 */
@SideOnly(Side.CLIENT)
public final class RecipeUnlockToast implements IToast {

    /** A crafting recipe's block (1.14's {@code IRecipe.getIcon}). */
    public static final ItemStack CRAFTING_TABLE = new ItemStack(Blocks.CRAFTING_TABLE);

    /** Self-tests: the block and output last drawn (the block empty when the toasts' look draws none), and how many
     * recipes the toast held. */
    private static ItemStack lastIcon = ItemStack.EMPTY;
    private static ItemStack lastOutput = ItemStack.EMPTY;
    private static int lastCount;

    private final List<ItemStack[]> shown = new ArrayList<ItemStack[]>();
    private long firstDrawTime;
    private boolean hasNew;

    private RecipeUnlockToast(ItemStack icon, ItemStack output) {
        this.shown.add(new ItemStack[] {icon, output});
    }

    @Override
    public Visibility draw(GuiToast toastGui, long delta) {
        if (this.hasNew) {
            this.firstDrawTime = delta;
            this.hasNew = false;
        }
        if (this.shown.isEmpty()) {
            return Visibility.HIDE;
        }
        toastGui.getMinecraft().getTextureManager().bindTexture(TEXTURE_TOASTS);
        GlStateManager.color(1.0F, 1.0F, 1.0F);
        toastGui.drawTexturedModalRect(0, 0, 0, 32, 160, 32);
        toastGui.getMinecraft().fontRenderer.drawString(I18n.format("recipe.toast.title"), 30, 7, -11534256);
        toastGui.getMinecraft().fontRenderer.drawString(I18n.format("recipe.toast.description"), 30, 18, -16777216);
        // 1.14: delta / (5000 / size) % size; Forge's 1.12.2 form, which cannot divide by 0.
        ItemStack[] pair = this.shown.get((int) (delta * (long) this.shown.size() / 5000L % (long) this.shown.size()));
        RenderHelper.enableGUIStandardItemLighting();
        // The block, from the toasts' 1.13 look (a 1.12.2 toast draws the output only).
        if (VanillaRevisions.recipeToastIcon()) {
            GlStateManager.pushMatrix();
            GlStateManager.scale(0.6F, 0.6F, 1.0F);
            toastGui.getMinecraft().getRenderItem().renderItemAndEffectIntoGUI((EntityLivingBase) null, pair[0], 3, 3);
            GlStateManager.popMatrix();
            lastIcon = pair[0];
        } else {
            lastIcon = ItemStack.EMPTY;
        }
        lastOutput = pair[1];
        lastCount = this.shown.size();
        toastGui.getMinecraft().getRenderItem().renderItemAndEffectIntoGUI((EntityLivingBase) null, pair[1], 8, 8);
        return delta - this.firstDrawTime >= 5000L ? Visibility.HIDE : Visibility.SHOW;
    }

    /** Adds a recipe to the toast showing or queued, or shows a new one (1.14's {@code RecipeToast.addOrUpdate}). */
    public static void addOrUpdate(GuiToast toasts, ItemStack icon, ItemStack output) {
        RecipeUnlockToast toast = toasts.getToast(RecipeUnlockToast.class, NO_TOKEN);
        if (toast == null) {
            toasts.add(new RecipeUnlockToast(icon, output));
        } else {
            toast.shown.add(new ItemStack[] {icon, output});
            toast.hasNew = true;
        }
    }

    public static ItemStack lastIcon() {
        return lastIcon;
    }

    public static void setLastIcon(ItemStack value) {
        lastIcon = value;
    }

    public static ItemStack lastOutput() {
        return lastOutput;
    }

    public static void setLastOutput(ItemStack value) {
        lastOutput = value;
    }

    public static int lastCount() {
        return lastCount;
    }

    public static void setLastCount(int value) {
        lastCount = value;
    }
}
