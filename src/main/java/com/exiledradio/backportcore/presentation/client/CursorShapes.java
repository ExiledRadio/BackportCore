package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.versions.Look121;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiEnchantment;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenBook;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.gui.recipebook.GuiButtonRecipe;
import net.minecraft.client.gui.recipebook.GuiButtonRecipeTab;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ContainerEnchantment;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 1.21.9's cursor shapes (25w35a; Mouse Settings' Allow Cursor Changes, {@link Look121#ALLOW_CURSOR_CHANGES}): the
 * mouse pointer becomes a pointing hand over buttons and other clickable parts of a screen, an I-beam over text fields,
 * a left-right arrow while a slider is dragged, and "not allowed" over a greyed-out widget. 26.3's model, frame by frame:
 * {@code GuiGraphicsExtractor} starts each frame at the default cursor, the widgets drawn under the mouse call
 * {@code requestCursor} (the last one wins), and {@code Gui} hands the result to {@code Window.selectCursor}, which
 * changes the OS cursor only when it differs. With no screen open nothing asks, so the game gets the arrow back (hidden
 * while the mouse is grabbed). The shapes are the system's own ({@link CursorBackend}).
 *
 * <p>What asks, as in 26.3 ({@code requestCursor} callers):
 * <ul>
 * <li>{@code AbstractButton}: every {@link GuiButton} under the mouse, mods' subclasses included (patch P92 puts the
 * call at the start of each {@code drawButton}): hand, "not allowed" when disabled. Recipe slots (26.3's
 * {@code RecipeButton} is a plain widget) and the selected recipe book tab ({@code RecipeBookTabButton}) keep the
 * arrow.</li>
 * <li>{@code AbstractSliderButton}: a button with a slider's dragging flag: hand, left-right arrow while dragged.</li>
 * <li>{@code EditBox}: a visible {@link GuiTextField}: I-beam, "not allowed" when not editable (P92).</li>
 * <li>{@code AbstractScrollArea}: a {@link GuiSlot}'s scroll bar: hand, up-down arrow while dragged (P92).</li>
 * <li>Text with a click event: chat (with Shift, text with an insertion too) and written books.</li>
 * <li>{@code CreativeModeInventoryScreen}: the tabs not selected; the scroll bar (hand, up-down arrow while dragged,
 * "not allowed" when the tab cannot scroll).</li>
 * <li>{@code EnchantmentScreen}: an enchantment the player can take.</li>
 * </ul>
 * Screens that draw their own clickable parts ask through {@link #request(Shape)}.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class CursorShapes {

    /** 26.3's {@code CursorTypes}, with each one's GLFW and Windows ({@code IDC_*}) system cursor. */
    public enum Shape {
        ARROW(0x36001, 32512),
        IBEAM(0x36002, 32513),
        CROSSHAIR(0x36003, 32515),
        POINTING_HAND(0x36004, 32649),
        RESIZE_EW(0x36005, 32644),
        RESIZE_NS(0x36006, 32645),
        RESIZE_ALL(0x36009, 32646),
        NOT_ALLOWED(0x3600A, 32648);

        final int glfw;
        final int windows;

        Shape(int glfw, int windows) {
            this.glfw = glfw;
            this.windows = windows;
        }
    }

    /** This frame's cursor so far (26.3's {@code pendingCursor}). */
    private static Shape pending = Shape.ARROW;
    /** Whether this frame asks at all: the option is on and the look has it. Set at the frame's start. */
    private static boolean asking;
    /** The cursor last given to the window (26.3's {@code Window.currentCursor}). */
    private static Shape current = Shape.ARROW;

    /** For the client self-test: the cursor each frame ended with, and how many times the window's cursor changed. */
    private static volatile Shape lastFrame = Shape.ARROW;
    private static volatile int changes;

    private CursorShapes() {
    }

    /** @return true where this frame's widgets change the cursor: Allow Cursor Changes is on, and the look has it (1.21.9) */
    public static boolean enabled() {
        return Look121.ALLOW_CURSOR_CHANGES.isShown() && Look121.ALLOW_CURSOR_CHANGES.get();
    }

    /** For a screen that draws its own clickable parts: this frame's cursor, as 26.3's {@code requestCursor}. */
    public static void request(Shape shape) {
        if (asking) {
            pending = shape;
        }
    }

    /** @return the window's cursor now */
    public static Shape current() {
        return current;
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            beginFrame(enabled());
        } else {
            endFrame();
        }
    }

    /** A frame's start (26.3's new {@code GuiGraphicsExtractor}): the default cursor, and whether widgets ask. */
    public static void beginFrame(boolean ask) {
        pending = Shape.ARROW;
        asking = ask;
    }

    /** A frame's end (26.3's {@code applyCursor}): the window gets what was asked for, the arrow if nothing asked. */
    public static void endFrame() {
        Shape shape = asking ? pending : Shape.ARROW;
        asking = false;
        lastFrame = shape;
        select(shape);
    }

    /** 26.3's {@code Window.selectCursor}: the window's cursor changes only when it differs. */
    static void select(Shape shape) {
        if (shape != current && CursorBackend.select(shape)) {
            current = shape;
            changes++;
        }
    }

    /** Puts the arrow back now (the self-test's end, the backend giving up). */
    public static void reset() {
        pending = Shape.ARROW;
        select(Shape.ARROW);
    }

    // ---- P92's hooks ----

    /** P92: the start of every {@code drawButton(Minecraft, int, int, float)}, {@code this} and the mouse first. */
    public static void button(Object self, int mouseX, int mouseY) {
        if (!asking || !(self instanceof GuiButton)) {
            return;
        }
        GuiButton b = (GuiButton) self;
        Shape shape = buttonShape(b, mouseX, mouseY);
        if (shape != null) {
            pending = shape;
        }
    }

    /** @return the cursor 26.3 asks for over this button with the mouse here, or null for none */
    public static Shape buttonShape(GuiButton b, int mouseX, int mouseY) {
        if (!b.visible || mouseX < b.x || mouseY < b.y || mouseX >= b.x + b.width || mouseY >= b.y + b.height) {
            return null;
        }
        if (b instanceof GuiButtonRecipe
                || b instanceof GuiButtonRecipeTab && ((GuiButtonRecipeTab) b).isStateTriggered()) {
            return null;
        }
        if (b.getClass().getName().startsWith("net.minecraft.client.gui.recipebook.GuiRecipeOverlay")) {
            return null;
        }
        if (!b.enabled) {
            return Shape.NOT_ALLOWED;
        }
        return Boolean.TRUE.equals(sliderDragging(b)) ? Shape.RESIZE_EW : Shape.POINTING_HAND;
    }

    /** P92: the start of {@code GuiTextField.drawTextBox()}, with its private {@code isEnabled}. */
    public static void textField(GuiTextField field, boolean editable) {
        if (!asking || !field.getVisible()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        GuiScreen screen = mc.currentScreen;
        if (screen == null) {
            return;
        }
        int mouseX = Mouse.getX() * screen.width / mc.displayWidth;
        int mouseY = screen.height - Mouse.getY() * screen.height / mc.displayHeight - 1;
        if (mouseX >= field.x && mouseY >= field.y && mouseX < field.x + field.width && mouseY < field.y + field.height) {
            pending = editable ? Shape.IBEAM : Shape.NOT_ALLOWED;
        }
    }

    /**
     * P92: the start of {@code GuiSlot.drawScreen}: its scroll bar (6 wide at {@code getScrollBarX()}, top to bottom,
     * drawn only when the list scrolls) and whether it is being dragged (a click on the bar sets
     * {@code scrollMultiplier} below 0 and holds {@code initialClickY} at 0 or more).
     */
    public static void list(GuiSlot list, boolean visible, int mouseX, int mouseY, int barX, int initialClickY, float scrollMultiplier) {
        if (!asking || !visible || list.getMaxScroll() <= 0) {
            return;
        }
        if (mouseX >= barX && mouseX <= barX + 6 && mouseY >= list.top && mouseY < list.bottom) {
            pending = initialClickY >= 0 && scrollMultiplier < 0.0F ? Shape.RESIZE_NS : Shape.POINTING_HAND;
        }
    }

    /** After each screen's own drawing: the parts 26.3 asks for that 1.12.2 draws inside a screen's own code. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDrawScreen(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!asking) {
            return;
        }
        GuiScreen screen = event.getGui();
        int mouseX = event.getMouseX();
        int mouseY = event.getMouseY();
        try {
            if (screen instanceof GuiChat) {
                ITextComponent c = Minecraft.getMinecraft().ingameGUI.getChatGUI().getChatComponent(Mouse.getX(), Mouse.getY());
                if (c != null && clickable(c.getStyle(), GuiScreen.isShiftKeyDown())) {
                    pending = Shape.POINTING_HAND;
                }
            } else if (screen instanceof GuiScreenBook) {
                ITextComponent c = ((GuiScreenBook) screen).getClickedComponentAt(mouseX, mouseY);
                if (c != null && clickable(c.getStyle(), false)) {
                    pending = Shape.POINTING_HAND;
                }
            } else if (screen instanceof GuiContainerCreative) {
                creative((GuiContainerCreative) screen, mouseX, mouseY);
            } else if (screen instanceof GuiEnchantment) {
                enchanting((GuiEnchantment) screen, mouseX, mouseY);
            }
        } catch (RuntimeException e) {
            // Another mod's screen in a vanilla class's place: leave this frame's cursor as it is.
        }
    }

    /** 26.3's chat and book text: a click event; with Shift in chat, an insertion. */
    static boolean clickable(Style style, boolean insertions) {
        return style.getClickEvent() != null || insertions && style.getInsertion() != null;
    }

    private static Method overTab;
    private static Field scrolling;
    private static boolean creativeFailed;

    /** 26.3's tabs (not the selected one) and scroll bar ({@code insideScrollbar}: 175, 18, 14 by 112). */
    private static void creative(GuiContainerCreative screen, int mouseX, int mouseY) {
        if (creativeFailed) {
            return;
        }
        try {
            if (overTab == null) {
                overTab = ReflectionHelper.findMethod(GuiContainerCreative.class, "isMouseOverTab",
                        "func_147049_a", CreativeTabs.class, int.class, int.class);
                scrolling = ReflectionHelper.findField(GuiContainerCreative.class, "isScrolling", "field_147066_y");
            }
            int selected = screen.getSelectedTabIndex();
            for (CreativeTabs tab : CreativeTabs.CREATIVE_TAB_ARRAY) {
                if (tab != null && tab.getIndex() != selected && (Boolean) overTab.invoke(screen, tab, mouseX, mouseY)) {
                    pending = Shape.POINTING_HAND;
                    return;
                }
            }
            CreativeTabs tab = selected >= 0 && selected < CreativeTabs.CREATIVE_TAB_ARRAY.length ? CreativeTabs.CREATIVE_TAB_ARRAY[selected] : null;
            if (tab == null || tab == CreativeTabs.INVENTORY || !tab.hasScrollbar()) {
                return;
            }
            int x = screen.getGuiLeft() + 175;
            int y = screen.getGuiTop() + 18;
            if (mouseX >= x && mouseY >= y && mouseX < x + 14 && mouseY < y + 112) {
                boolean canScroll = ((GuiContainerCreative.ContainerCreative) screen.inventorySlots).canScroll();
                pending = !canScroll ? Shape.NOT_ALLOWED : scrolling.getBoolean(screen) ? Shape.RESIZE_NS : Shape.POINTING_HAND;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            creativeFailed = true;
            BackportCore.LOGGER.warn("Cursor shapes: the creative menu's tabs are not reachable ({}); they keep the arrow", e.toString());
        }
    }

    /** 26.3's enchantment rows (108 by 19 from 60, 14), only one the player can take (lapis, levels, or creative). */
    private static void enchanting(GuiEnchantment screen, int mouseX, int mouseY) {
        ContainerEnchantment container = (ContainerEnchantment) screen.inventorySlots;
        EntityPlayer player = Minecraft.getMinecraft().player;
        if (player == null) {
            return;
        }
        int lapis = container.getLapisAmount();
        for (int i = 0; i < 3; i++) {
            int levels = container.enchantLevels[i];
            if (levels == 0 || container.enchantClue[i] == -1
                    || (lapis < i + 1 || player.experienceLevel < levels) && !player.capabilities.isCreativeMode) {
                continue;
            }
            int dx = mouseX - (screen.getGuiLeft() + 60);
            int dy = mouseY - (screen.getGuiTop() + 14 + 19 * i);
            if (dx >= 0 && dy >= 0 && dx < 108 && dy < 19) {
                pending = Shape.POINTING_HAND;
            }
        }
    }

    // ---- sliders ----

    /** The slider's dragging flag by class: vanilla's two, Forge's, Core's and most mods' ({@code dragging}). */
    private static final ClassValue<Field> DRAGGING = new ClassValue<Field>() {
        @Override
        protected Field computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != GuiButton.class && c != Object.class; c = c.getSuperclass()) {
                for (String name : new String[] {"dragging", "field_146135_o", "isMouseDown", "field_175228_o"}) {
                    try {
                        Field f = c.getDeclaredField(name);
                        if (f.getType() == boolean.class) {
                            f.setAccessible(true);
                            return f;
                        }
                    } catch (NoSuchFieldException | SecurityException e) {
                        // Not this class.
                    }
                }
            }
            return null;
        }
    };

    /** @return whether this slider is being dragged, or null when the button is not a slider */
    static Boolean sliderDragging(GuiButton b) {
        Field f = DRAGGING.get(b.getClass());
        if (f == null) {
            return null;
        }
        try {
            return f.getBoolean(b);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** Which system cursors this game draws with: for the log and the self-test. */
    public static String backend() {
        return CursorBackend.describe();
    }

    /** For Core's self-tests: {@link #lastFrame}. */
    public static Shape lastFrameForTests() {
        return lastFrame;
    }

    /** For Core's self-tests: {@link #changes}. */
    public static int changesForTests() {
        return changes;
    }
}
