package com.exiledradio.backportcore.smithing.client.jei;

import com.exiledradio.backportcore.smithing.client.ArmorStandPreview;

import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.recipe.IFocus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A page that steps through its combinations itself, one a second as JEI cycles a slot, with all four slots in step
 * and the stand wearing the result. JEI's own cycling keeps each slot apart (and a slot to its first hundred
 * entries), which cannot pair a base and an addition with their result; so each slot holds one stack and the page
 * sets the next ones. Holding shift stops it, as it stops JEI's.
 */
@SideOnly(Side.CLIENT)
abstract class CyclingPage implements SmithingCategory.Page {

    /** JEI's cycle time. */
    private static final long CYCLE_MS = 1000L;
    /** One turn of the stand, in milliseconds. */
    private static final float TURN_MS = 16000.0F;

    /** One combination: what each slot holds. */
    static final class Combo {
        final ItemStack template;
        final ItemStack base;
        final ItemStack addition;
        final ItemStack result;

        Combo(ItemStack template, ItemStack base, ItemStack addition, ItemStack result) {
            this.template = template;
            this.base = base;
            this.addition = addition;
            this.result = result;
        }
    }

    /** What one shown copy of the page steps through. */
    abstract static class Combos {
        abstract int size();

        abstract Combo get(int index);
    }

    /** The page as last laid out: JEI lays out a page again each time it is shown. */
    private IGuiItemStackGroup stacks;
    private Combos combos;
    private long start;
    private long paused;
    private long pausedAt = -1L;
    private int index = -1;
    private Combo shown;
    private final ArmorStandPreview stand = new ArmorStandPreview();

    /** @return the combinations to step through with this focus (from a look-up), or none */
    abstract Combos combos(IFocus<?> focus);

    @Override
    public final void show(IGuiItemStackGroup stacks, IFocus<?> focus) {
        this.stacks = stacks;
        this.combos = combos(focus);
        this.start = System.currentTimeMillis();
        this.paused = 0L;
        this.pausedAt = -1L;
        this.index = -1;
        this.shown = null;
        step(this.start);
    }

    /** @return the combination now shown, or null before the page is laid out (for tests) */
    Combo shown() {
        return this.shown;
    }

    private void step(long now) {
        if (this.stacks == null || this.combos == null || this.combos.size() == 0) {
            return;
        }
        int i = (int) (((now - this.start - this.paused) / CYCLE_MS) % this.combos.size());
        if (i == this.index) {
            return;
        }
        this.index = i;
        Combo c = this.combos.get(i);
        this.shown = c;
        this.stacks.set(SmithingCategory.TEMPLATE, c.template);
        this.stacks.set(SmithingCategory.BASE, c.base);
        this.stacks.set(SmithingCategory.ADDITION, c.addition);
        this.stacks.set(SmithingCategory.RESULT, c.result);
        this.stand.dress(c.result);
    }

    @Override
    public void drawInfo(Minecraft minecraft, int recipeWidth, int recipeHeight, int mouseX, int mouseY) {
        long now = System.currentTimeMillis();
        if (GuiScreen.isShiftKeyDown()) {
            if (this.pausedAt < 0L) {
                this.pausedAt = now;
            }
        } else if (this.pausedAt >= 0L) {
            this.paused += now - this.pausedAt;
            this.pausedAt = -1L;
        }
        long t = this.pausedAt >= 0L ? this.pausedAt : now;
        step(t);
        float yaw = ArmorStandPreview.VANILLA_YAW + ((t - this.start - this.paused) % (long) TURN_MS) * 360.0F / TURN_MS;
        this.stand.draw(SmithingCategory.STAND_X, SmithingCategory.STAND_Y, SmithingCategory.STAND_SCALE, yaw);
    }
}
