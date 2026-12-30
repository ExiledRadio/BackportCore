package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.asm.CursorShapesTransformer;
import com.exiledradio.backportcore.presentation.GameVersion;
import com.exiledradio.backportcore.presentation.client.CursorShapes;
import com.exiledradio.backportcore.presentation.client.CursorShapes.Shape;
import com.exiledradio.backportcore.presentation.option.OptionScreen;
import com.exiledradio.backportcore.presentation.versions.Look121;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiGameOver;
import net.minecraft.client.gui.GuiOptionSlider;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.recipebook.GuiButtonRecipe;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * 1.21.9's cursor shapes (patch P92, {@code CursorShapes}): the option and its look gate, which shape each widget asks
 * for (26.3's {@code requestCursor} callers), the hooks in the real draw methods, and the window's cursor really
 * changing and coming back (the system cursors on LWJGL 2's Windows, GLFW's on Cleanroom). The suite's look is the
 * dummy 1.16, where the shapes are off; the frames here ask regardless, as a 1.21.9 look would.
 */
@SideOnly(Side.CLIENT)
public final class ClientCursorTests {

    private ClientCursorTests() {
    }

    static void run(Minecraft mc) {
        try {
            // Load the hooked classes through the transformers now (the title screen has no text field or list).
            Class.forName("net.minecraft.client.gui.GuiTextField", true, Minecraft.class.getClassLoader());
            Class.forName("net.minecraft.client.gui.GuiSlot", true, Minecraft.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            check("cursor: load GuiTextField and GuiSlot", false, e);
        }
        for (String p : new String[] {"P92", "P92-text", "P92-list"}) {
            check("cursor: " + p + " applied", "applied".equals(Asm.state(p)), Asm.state(p));
        }
        check("cursor: P92 hooked drawButton in more classes than GuiButton (overrides)", CursorShapesTransformer.buttonClasses() > 1,
                CursorShapesTransformer.buttonClasses());

        // The option: 1.21.9's Allow Cursor Changes, Mouse Settings, on by default; off below 1.21.9 (the suite's 1.16).
        check("cursor: Allow Cursor Changes is 1.21.9's, in Mouse Settings, on by default",
                "1.21.9".equals(String.valueOf(Look121.ALLOW_CURSOR_CHANGES.since())) && Look121.ALLOW_CURSOR_CHANGES.screen() == OptionScreen.MOUSE
                        && Look121.ALLOW_CURSOR_CHANGES.defaultValue(), Look121.ALLOW_CURSOR_CHANGES.since());
        check("cursor: shown at 1.21.9, not at 1.21.8", Look121.ALLOW_CURSOR_CHANGES.isShownAt(GameVersion.parse("1.21.9"))
                && !Look121.ALLOW_CURSOR_CHANGES.isShownAt(GameVersion.parse("1.21.8")));
        check("cursor: off in the suite's 1.16 look", !CursorShapes.enabled(), Look121.ALLOW_CURSOR_CHANGES.isShown());
        check("cursor: frames so far ended with the arrow", CursorShapes.lastFrameForTests() == Shape.ARROW && CursorShapes.current() == Shape.ARROW,
                CursorShapes.lastFrameForTests() + "/" + CursorShapes.current());

        // What each widget asks for (26.3's AbstractWidget, AbstractSliderButton, RecipeButton).
        GuiButton b = new GuiButton(900, 10, 10, 100, 20, "cursor test");
        check("cursor: button under the mouse: pointing hand", CursorShapes.buttonShape(b, 10, 10) == Shape.POINTING_HAND
                && CursorShapes.buttonShape(b, 109, 29) == Shape.POINTING_HAND, CursorShapes.buttonShape(b, 10, 10));
        check("cursor: beside it: nothing asked", CursorShapes.buttonShape(b, 110, 10) == null && CursorShapes.buttonShape(b, 9, 10) == null
                && CursorShapes.buttonShape(b, 10, 30) == null);
        b.enabled = false;
        check("cursor: disabled button: not allowed", CursorShapes.buttonShape(b, 20, 20) == Shape.NOT_ALLOWED, CursorShapes.buttonShape(b, 20, 20));
        b.enabled = true;
        b.visible = false;
        check("cursor: hidden button: nothing asked", CursorShapes.buttonShape(b, 20, 20) == null);
        b.visible = true;
        GuiOptionSlider slider = new GuiOptionSlider(901, 10, 40, GameSettings.Options.SENSITIVITY);
        check("cursor: slider: pointing hand", CursorShapes.buttonShape(slider, 20, 45) == Shape.POINTING_HAND, CursorShapes.buttonShape(slider, 20, 45));
        slider.dragging = true;
        check("cursor: slider while dragged: left-right arrow", CursorShapes.buttonShape(slider, 20, 45) == Shape.RESIZE_EW,
                CursorShapes.buttonShape(slider, 20, 45));
        slider.dragging = false;
        GuiButtonRecipe recipe = new GuiButtonRecipe();
        check("cursor: a recipe book slot keeps the arrow (26.3's RecipeButton)", CursorShapes.buttonShape(recipe, recipe.x + 1, recipe.y + 1) == null);
        check("cursor: chat text: a click event asks, an insertion only with Shift",
                clickable(new Style().setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, "https://example.com")), false)
                        && !clickable(new Style().setInsertion("x"), false) && clickable(new Style().setInsertion("x"), true)
                        && !clickable(new Style(), true));

        // The hooks in the real draw methods, and the window's own cursor.
        int changes = CursorShapes.changesForTests();
        CursorShapes.beginFrame(true);
        b.drawButton(mc, 20, 20, 0.0F);
        CursorShapes.endFrame();
        BackportCore.LOGGER.info("CURSOR backend: {}", CursorShapes.backend());
        check("cursor: drawing a button under the mouse gives the window the pointing hand",
                CursorShapes.lastFrameForTests() == Shape.POINTING_HAND && CursorShapes.current() == Shape.POINTING_HAND && CursorShapes.changesForTests() == changes + 1,
                CursorShapes.lastFrameForTests() + "/" + CursorShapes.current() + " via " + CursorShapes.backend());
        check("cursor: the system's own cursors are used (Windows' on LWJGL 2, GLFW's on LWJGL 3)",
                CursorShapes.backend().contains("system") || CursorShapes.backend().contains("GLFW") || !windows(), CursorShapes.backend());
        CursorShapes.beginFrame(true);
        b.drawButton(mc, 200, 200, 0.0F);
        CursorShapes.endFrame();
        check("cursor: off the button the arrow comes back", CursorShapes.current() == Shape.ARROW, CursorShapes.current());

        GuiScreen screen = mc.currentScreen;
        if (screen != null) {
            GuiTextField field = new GuiTextField(902, mc.fontRenderer, 0, 0, screen.width, screen.height);
            CursorShapes.beginFrame(true);
            field.drawTextBox();
            CursorShapes.endFrame();
            check("cursor: a text field under the mouse: I-beam", CursorShapes.lastFrameForTests() == Shape.IBEAM && CursorShapes.current() == Shape.IBEAM,
                    CursorShapes.lastFrameForTests() + "/" + CursorShapes.current());
            field.setEnabled(false);
            CursorShapes.beginFrame(true);
            field.drawTextBox();
            CursorShapes.endFrame();
            check("cursor: a text field that cannot be edited: not allowed", CursorShapes.lastFrameForTests() == Shape.NOT_ALLOWED, CursorShapes.lastFrameForTests());
            field.setVisible(false);
            CursorShapes.beginFrame(true);
            field.drawTextBox();
            CursorShapes.endFrame();
            check("cursor: a hidden text field: the arrow", CursorShapes.lastFrameForTests() == Shape.ARROW && CursorShapes.current() == Shape.ARROW, CursorShapes.lastFrameForTests());
        }
        // Every shape the window can be given, then the arrow (a frame where nothing asks, as with no screen open).
        for (Shape s : Shape.values()) {
            CursorShapes.beginFrame(true);
            CursorShapes.request(s);
            CursorShapes.endFrame();
            check("cursor: the window takes " + s, CursorShapes.current() == s, CursorShapes.current());
        }
        CursorShapes.beginFrame(false);
        CursorShapes.request(Shape.POINTING_HAND);
        CursorShapes.endFrame();
        check("cursor: a frame that does not ask (option off, look below 1.21.9) gives the arrow", CursorShapes.current() == Shape.ARROW,
                CursorShapes.current());
        Look121.ALLOW_CURSOR_CHANGES.set(false);
        check("cursor: Allow Cursor Changes off: no frame asks", !CursorShapes.enabled());
        Look121.ALLOW_CURSOR_CHANGES.set(true);
        CursorShapes.reset();
    }

    /** In a world: the death screen (the CurseForge request): greyed-out buttons for the first second, then hands. */
    static void deathScreen(Minecraft mc) {
        GuiGameOver death = new GuiGameOver(null);
        ScaledResolution sr = new ScaledResolution(mc);
        death.setWorldAndResolution(mc, sr.getScaledWidth(), sr.getScaledHeight());
        java.util.List<GuiButton> buttons = net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(GuiScreen.class, death,
                "buttonList", "field_146292_n");
        GuiButton respawn = buttons.isEmpty() ? null : buttons.get(0);
        if (check("cursor: the death screen has its buttons", respawn != null)) {
            check("cursor: death screen at first: not allowed (buttons greyed out)",
                    CursorShapes.buttonShape(respawn, respawn.x + 2, respawn.y + 2) == Shape.NOT_ALLOWED, respawn.enabled);
            for (GuiButton g : buttons) {
                g.enabled = true;
            }
            check("cursor: death screen a second later: pointing hand", CursorShapes.buttonShape(respawn, respawn.x + 2, respawn.y + 2) == Shape.POINTING_HAND);
        }
    }

    private static boolean clickable(Style style, boolean shift) {
        try {
            java.lang.reflect.Method m = CursorShapes.class.getDeclaredMethod("clickable", Style.class, boolean.class);
            m.setAccessible(true);
            return (Boolean) m.invoke(null, style, shift);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean windows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows");
    }
}
