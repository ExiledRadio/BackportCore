package com.exiledradio.backportcore.settings.client;

import org.lwjgl.input.Keyboard;

import java.util.Arrays;

import com.exiledradio.backportcore.presentation.client.PresentationHooks;
import com.exiledradio.backportcore.settings.SettingsModel.Entry;
import com.exiledradio.backportcore.settings.SettingsModel;
import com.exiledradio.backportcore.settings.SliderStops;
import com.exiledradio.backportcore.worldgen.BiomeWeights;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.client.config.GuiUnicodeGlyphButton;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** What changes a setting in its row of the {@link SettingsScreen}: a button, a slider or a text field. Nested here is one class for each kind. */
@SideOnly(Side.CLIENT)
abstract class SettingsControl {

    /** The height of every control: a vanilla button's. */
    static final int HEIGHT = 20;
    private static final int NUMBER_FIELD_WIDTH = 70;
    private static final int TEXT_FIELD_WIDTH = 110;
    /** The most steps a whole number's range may have to be a slider: more would be too fine for its 100 pixels. */
    private static final int MAX_SLIDER_STEPS = 1000;

    final SettingsScreen screen;
    final FontRenderer font;
    final Entry e;
    int x;
    int y;
    final int w;
    boolean visible = true;

    SettingsControl(SettingsScreen screen, Entry e, int w) {
        this.screen = screen;
        this.font = screen.font();
        this.e = e;
        this.w = w;
    }

    /** @return the control for a setting, by its type and range */
    static SettingsControl of(SettingsScreen screen, Entry e) {
        if (e.bound != null && e.bound.sliderMax() > 0.0D) {
            return new SliderControl(screen, e, e.bound.sliderStops());
        }
        switch (e.type) {
            case BOOL:
                return new ToggleControl(screen, e);
            case ENUM:
                return new CycleControl(screen, e);
            case LIST:
                return new ListControl(screen, e);
            case INT:
                if (sliderFits(e)) {
                    return new SliderControl(screen, e, Integer.parseInt(e.min()), Integer.parseInt(e.max()), 1.0D);
                }
                return new FieldControl(screen, e, NUMBER_FIELD_WIDTH);
            case DOUBLE:
                return new FieldControl(screen, e, NUMBER_FIELD_WIDTH);
            default:
                return new FieldControl(screen, e, TEXT_FIELD_WIDTH);
        }
    }

    /** @return whether an integer's range is small enough for a slider */
    private static boolean sliderFits(Entry e) {
        try {
            long min = Long.parseLong(e.min());
            long max = Long.parseLong(e.max());
            return max > min && max - min <= MAX_SLIDER_STEPS;
        } catch (NumberFormatException | NullPointerException ex) {
            return false; // no range, or not one of whole numbers
        }
    }

    boolean inside(int mouseX, int mouseY) {
        return mouseX >= this.x && mouseX < this.x + this.w && mouseY >= this.y && mouseY < this.y + HEIGHT;
    }

    boolean enabled() {
        return this.screen.lockReason(this.e) == null;
    }

    abstract void draw(int mouseX, int mouseY, float partialTicks);

    abstract void click(int mouseX, int mouseY);

    /** A control drawn as one of vanilla's buttons. */
    abstract static class ButtonControl extends SettingsControl {
        final GuiButton button;

        ButtonControl(SettingsScreen screen, Entry e, int w) {
            this(screen, e, w, new GuiButton(-1, 0, 0, w, 20, ""));
        }

        ButtonControl(SettingsScreen screen, Entry e, int w, GuiButton button) {
            super(screen, e, w);
            this.button = button;
        }

        abstract String label();

        abstract void press();

        @Override
        void draw(int mouseX, int mouseY, float partialTicks) {
            this.button.x = this.x;
            this.button.y = this.y;
            this.button.enabled = enabled();
            this.button.displayString = label();
            this.button.drawButton(this.screen.mc, mouseX, mouseY, partialTicks);
        }

        @Override
        void click(int mouseX, int mouseY) {
            if (enabled()) {
                this.button.playPressSound(this.screen.mc.getSoundHandler());
                press();
            }
        }
    }

    /** On or off. */
    static final class ToggleControl extends ButtonControl {
        ToggleControl(SettingsScreen screen, Entry e) {
            super(screen, e, 44);
        }

        @Override
        String label() {
            return SettingsStyle.value(this.e, this.screen.value(this.e));
        }

        @Override
        void press() {
            this.screen.stage(this.e, new String[]{Boolean.toString(!"true".equals(this.screen.value(this.e)[0]))});
            this.screen.updateButtons();
        }
    }

    /** The next of a few values with each click, the one before with Shift. */
    static final class CycleControl extends ButtonControl {
        CycleControl(SettingsScreen screen, Entry e) {
            super(screen, e, 100);
        }

        @Override
        String label() {
            return SettingsStyle.trim(this.font, SettingsStyle.value(this.e, this.screen.value(this.e)), this.w - 8);
        }

        @Override
        void press() {
            String[] values = this.e.validValues();
            int i = Arrays.asList(values).indexOf(this.screen.value(this.e)[0]);
            i = (i + (GuiScreen.isShiftKeyDown() ? values.length - 1 : 1)) % values.length;
            this.screen.stage(this.e, new String[]{values[i]});
            this.screen.updateButtons();
        }
    }

    /** Opens the list's editor. */
    static final class ListControl extends ButtonControl {
        ListControl(SettingsScreen screen, Entry e) {
            super(screen, e, 70);
        }

        @Override
        String label() {
            return I18n.format("backportcore.settings.list.edit", this.screen.value(this.e).length);
        }

        @Override
        void press() {
            this.screen.mc.displayGuiScreen(new ListEditScreen(this.screen, this.e, this.screen.value(this.e), enabled()));
        }

        @Override
        void click(int mouseX, int mouseY) {
            // Opens read-only when locked, so the list can still be read.
            this.button.playPressSound(this.screen.mc.getSoundHandler());
            press();
        }

        @Override
        void draw(int mouseX, int mouseY, float partialTicks) {
            super.draw(mouseX, mouseY, partialTicks);
            this.button.enabled = true;
        }
    }

    /** "Reset to default", shown only while the value is not the default: Forge's undo arrow, as its config screen draws it. */
    static final class ResetControl extends ButtonControl {
        ResetControl(SettingsScreen screen, Entry e) {
            super(screen, e, 20, new GuiUnicodeGlyphButton(-1, 0, 0, 20, 20, "",
                    GuiUtils.UNDO_CHAR, 2.0F));
        }

        @Override
        String label() {
            return "";
        }

        @Override
        void draw(int mouseX, int mouseY, float partialTicks) {
            if (this.e.isDefault(this.screen.value(this.e)) || !enabled()) {
                return;
            }
            super.draw(mouseX, mouseY, partialTicks);
            if (inside(mouseX, mouseY)) {
                this.screen.info(I18n.format("backportcore.settings.resetOne", SettingsStyle.value(this.e, this.e.defaults())), SettingsStyle.TEXT);
            }
        }

        @Override
        boolean inside(int mouseX, int mouseY) {
            return !this.e.isDefault(this.screen.value(this.e)) && enabled() && super.inside(mouseX, mouseY);
        }

        @Override
        void press() {
            this.screen.stage(this.e, this.e.defaults());
            this.screen.rebuildFieldsOf(this.e);
            this.screen.updateButtons();
        }
    }

    /**
     * An integer with a small range, or a biome weight in steps, as a vanilla slider. A tick marks vanilla's value.
     * A value past the end (typed in the file) shows as it is, with the knob at the end, until the slider is moved.
     */
    static final class SliderControl extends SettingsControl {
        final double min;
        final double max;
        final double step;
        /** The values it stops at, spread evenly along it ({@link SliderStops}), or null: every step. */
        final double[] stops;
        final GuiButton button;
        boolean drag;

        SliderControl(SettingsScreen screen, Entry e, double[] stops) {
            this(screen, e, stops[0], stops[stops.length - 1], 0.0D, stops);
        }

        SliderControl(SettingsScreen screen, Entry e, double min, double max, double step) {
            this(screen, e, min, max, step, null);
        }

        private SliderControl(SettingsScreen screen, Entry e, double min, double max, double step, double[] stops) {
            super(screen, e, 100);
            this.min = min;
            this.max = max;
            this.step = step;
            this.stops = stops;
            this.button = new GuiButton(-1, 0, 0, 100, 20, "") {
                @Override
                protected int getHoverState(boolean mouseOver) {
                    return 0;
                }

                @Override
                protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
                    if (this.visible) {
                        if (SliderControl.this.drag) {
                            setFrom(mouseX);
                        }
                        mc.getTextureManager().bindTexture(BUTTON_TEXTURES);
                        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                        int knob = this.x + (int) (fraction() * (double) (this.width - 8));
                        drawTexturedModalRect(knob, this.y, 0, PresentationHooks.sliderHandleRow(this, 66), 4, 20);
                        drawTexturedModalRect(knob + 4, this.y, 196, PresentationHooks.sliderHandleRow(this, 66), 4, 20);
                    }
                }

                @Override
                public void mouseReleased(int mouseX, int mouseY) {
                    SliderControl.this.drag = false;
                }
            };
        }

        double current() {
            try {
                return Double.parseDouble(this.screen.value(this.e)[0].trim());
            } catch (NumberFormatException ex) {
                return this.min;
            }
        }

        double fraction() {
            return fractionOf(current());
        }

        /** @return where a value sits along the slider, 0 to 1 */
        double fractionOf(double v) {
            if (this.stops != null) {
                return SliderStops.fraction(this.stops, v);
            }
            return MathHelper.clamp((v - this.min) / (this.max - this.min), 0.0D, 1.0D);
        }

        String text(double v) {
            return this.e.bound != null ? BiomeWeights.format(v) : Long.toString(Math.round(v));
        }

        void setFrom(int mouseX) {
            double f = MathHelper.clamp((double) (mouseX - (this.button.x + 4)) / (double) (this.button.width - 8), 0.0D, 1.0D);
            double v = this.stops != null ? SliderStops.value(this.stops, f)
                    : this.min + Math.round(f * (this.max - this.min) / this.step) * this.step;
            if (v != current()) {
                this.screen.stage(this.e, new String[]{text(v)});
                this.screen.updateButtons();
            }
        }

        @Override
        void draw(int mouseX, int mouseY, float partialTicks) {
            this.button.x = this.x;
            this.button.y = this.y;
            this.button.enabled = enabled();
            this.button.displayString = SettingsStyle.value(this.e, this.screen.value(this.e));
            this.button.drawButton(this.screen.mc, mouseX, mouseY, partialTicks);
            String mark = this.e.vanilla != null ? this.e.vanilla : this.e.defaults()[0];
            try {
                double v = Double.parseDouble(mark.trim());
                double f = fractionOf(v);
                int tx = this.x + 4 + (int) (f * (this.w - 8));
                Gui.drawRect(tx - 1, this.y + 17, tx + 1, this.y + 20, 0xFF000000 | SettingsStyle.CHANGED);
            } catch (NumberFormatException ignored) {
                // No vanilla value to mark: it is not a number.
            }
        }

        @Override
        void click(int mouseX, int mouseY) {
            if (!enabled()) {
                return;
            }
            this.drag = true;
            this.screen.dragging = this;
            setFrom(mouseX);
        }
    }

    /** A number or a line of text. Red while it is not a value the setting takes. */
    static final class FieldControl extends SettingsControl {
        final GuiTextField field;
        private boolean valid = true;

        FieldControl(SettingsScreen screen, Entry e, int w) {
            super(screen, e, w);
            this.field = new GuiTextField(-1, this.font, 0, 0, w - 2, 18);
            this.field.setMaxStringLength(e.type == SettingsModel.Type.STRING ? 512 : 32);
            this.field.setText(this.screen.value(e)[0]);
            this.field.setCursorPositionZero();
        }

        @Override
        void draw(int mouseX, int mouseY, float partialTicks) {
            this.field.x = this.x + 1;
            this.field.y = this.y + 1;
            this.field.setEnabled(enabled());
            this.field.setTextColor(!this.valid ? SettingsStyle.ERROR : enabled() ? 0xE0E0E0 : 0x707070);
            if (!this.field.isFocused() && !this.field.getText().equals(this.screen.value(this.e)[0]) && this.valid) {
                this.field.setText(this.screen.value(this.e)[0]);
            }
            this.field.drawTextBox();
        }

        @Override
        void click(int mouseX, int mouseY) {
            // Focus is handled by the screen's click pass.
        }

        void key(char typedChar, int keyCode) {
            if (!enabled()) {
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_TAB) {
                this.field.setFocused(false);
                this.screen.focused = null;
                return;
            }
            this.field.textboxKeyTyped(typedChar, keyCode);
            String[] v = {this.field.getText()};
            this.valid = this.e.check(v) == null;
            if (this.valid) {
                this.screen.stage(this.e, v);
                this.screen.updateButtons();
            }
        }
    }
}
