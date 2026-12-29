package com.exiledradio.backportcore.emulated.dialog.client;

import com.exiledradio.backportcore.emulated.EntityDisplay;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.emulated.dialog.Dialogs;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.GuiUtilRenderComponents;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.event.ClickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Mouse;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 1.21.6's dialog screen: the title, the body (plain messages and items), the inputs (text, boolean, single option,
 * number range) and the buttons of a {@code notice}, {@code confirmation}, {@code multi_action}, {@code dialog_list}
 * or {@code server_links} dialog. The middle scrolls when it is taller than the screen.
 *
 * <p>Actions: {@code open_url}, {@code run_command} (as the player, as a chat click runs one), {@code suggest_command},
 * {@code copy_to_clipboard}, {@code show_dialog}, {@code custom}, {@code dynamic/run_command} and
 * {@code dynamic/custom} (with each input's {@code $(key)}). Then {@code after_action}: {@code close},
 * {@code none} or {@code wait_for_response}. A multi-line text input is one line.
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public class GuiDialog extends GuiScreen {

    private static final int GAP = 4;
    private static final int TOP = 30;

    private final JsonObject dialog;
    private final String type;
    private final List<Part> middle = new ArrayList<Part>();
    private final List<Part> footer = new ArrayList<Part>();
    private final List<Input> inputs = new ArrayList<Input>();
    private ITextComponent title;
    private boolean waiting;
    private int scroll;
    private int contentHeight;

    public GuiDialog(JsonObject dialog) {
        this.dialog = dialog;
        this.type = Dialogs.type(dialog);
    }

    @Override
    public void initGui() {
        this.middle.clear();
        this.footer.clear();
        this.inputs.clear();
        this.title = Texts.build(this.dialog.get("title"));
        JsonElement body = this.dialog.get("body");
        if (body != null) {
            for (JsonElement b : body.isJsonArray() ? body.getAsJsonArray() : one(body)) {
                if (b.isJsonObject()) {
                    body(b.getAsJsonObject());
                }
            }
        }
        if (this.dialog.has("inputs")) {
            for (JsonElement i : this.dialog.getAsJsonArray("inputs")) {
                if (i.isJsonObject()) {
                    input(i.getAsJsonObject());
                }
            }
        }
        int columns = this.dialog.has("columns") ? Math.max(1, this.dialog.get("columns").getAsInt()) : 2;
        switch (this.type) {
            case "notice":
                this.footer.add(new Row(button(this.dialog.has("action") ? this.dialog.getAsJsonObject("action") : Dialogs.okButton(), 150)));
                break;
            case "confirmation":
                this.footer.add(new Row(button(object("yes"), 150), button(object("no"), 150)));
                break;
            case "multi_action": {
                List<Button> grid = new ArrayList<Button>();
                if (this.dialog.has("actions")) {
                    for (JsonElement a : this.dialog.getAsJsonArray("actions")) {
                        grid.add(button(a.getAsJsonObject(), 150));
                    }
                }
                grid(grid, columns);
                exit();
                break;
            }
            case "dialog_list": {
                int w = this.dialog.has("button_width") ? this.dialog.get("button_width").getAsInt() : 150;
                List<Button> grid = new ArrayList<Button>();
                if (this.dialog.has("dialogs") && this.dialog.get("dialogs").isJsonArray()) {
                    for (JsonElement d : this.dialog.getAsJsonArray("dialogs")) {
                        JsonObject o = Dialogs.open(this.dialog, d);
                        if (o == null) {
                            continue;
                        }
                        JsonObject b = new JsonObject();
                        b.add("label", o.has("external_title") ? o.get("external_title") : o.get("title"));
                        JsonObject action = new JsonObject();
                        action.addProperty("type", "show_dialog");
                        action.add("dialog", o);
                        b.add("action", action);
                        grid.add(button(b, w));
                    }
                }
                grid(grid, columns);
                exit();
                break;
            }
            default:
                // server_links: 1.12.2 has none to list.
                exit();
                break;
        }
        place();
    }

    private static List<JsonElement> one(JsonElement e) {
        List<JsonElement> l = new ArrayList<JsonElement>();
        l.add(e);
        return l;
    }

    private JsonObject object(String key) {
        JsonElement e = this.dialog.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : Dialogs.okButton();
    }

    private void exit() {
        JsonElement e = this.dialog.get("exit_action");
        if (e != null && e.isJsonObject()) {
            this.footer.add(new Row(button(e.getAsJsonObject(), 200)));
        }
    }

    private void grid(List<Button> buttons, int columns) {
        for (int i = 0; i < buttons.size(); i += columns) {
            this.middle.add(new Row(buttons.subList(i, Math.min(buttons.size(), i + columns)).toArray(new Button[0])));
        }
    }

    private void body(JsonObject b) {
        String t = Dialogs.type(b);
        if ("plain_message".equals(t)) {
            this.middle.add(new Text(Texts.build(b.get("contents")), b.has("width") ? b.get("width").getAsInt() : 200));
        } else if ("item".equals(t)) {
            ItemStack stack = ItemStack.EMPTY;
            try {
                NBTTagCompound tag = JsonToNBT.getTagFromJson(b.get("item").toString());
                stack = EntityDisplay.ItemDisplay.stack(tag);
            } catch (Exception ignored) {
                // left empty, as an unknown item draws nothing
            }
            Text description = null;
            if (b.has("description")) {
                JsonElement d = b.get("description");
                JsonElement contents = d.isJsonObject() && d.getAsJsonObject().has("contents") ? d.getAsJsonObject().get("contents") : d;
                int w = d.isJsonObject() && d.getAsJsonObject().has("width") ? d.getAsJsonObject().get("width").getAsInt() : 200;
                description = new Text(Texts.build(contents), w);
            }
            this.middle.add(new Item(stack, description, !b.has("show_decorations") || b.get("show_decorations").getAsBoolean(),
                    !b.has("show_tooltip") || b.get("show_tooltip").getAsBoolean(), b.has("width") ? b.get("width").getAsInt() : 16,
                    b.has("height") ? b.get("height").getAsInt() : 16));
        }
    }

    private void input(JsonObject i) {
        String key = i.has("key") ? i.get("key").getAsString() : "";
        ITextComponent label = Texts.build(i.get("label"));
        int width = i.has("width") ? i.get("width").getAsInt() : 200;
        boolean labelVisible = !i.has("label_visible") || i.get("label_visible").getAsBoolean();
        Input input;
        switch (Dialogs.type(i)) {
            case "text":
                input = new TextInput(key, labelVisible ? label : null, width, i.has("initial") ? i.get("initial").getAsString() : "",
                        i.has("max_length") ? i.get("max_length").getAsInt() : 32);
                break;
            case "boolean":
                input = new BoolInput(key, label, i.has("initial") && i.get("initial").getAsBoolean(),
                        i.has("on_true") ? i.get("on_true").getAsString() : "true", i.has("on_false") ? i.get("on_false").getAsString() : "false");
                break;
            case "single_option":
                input = new OptionInput(key, labelVisible ? label : null, width, i.has("options") ? i.getAsJsonArray("options") : new JsonArray());
                break;
            case "number_range":
                input = new RangeInput(key, label, i.has("label_format") ? i.get("label_format").getAsString() : "options.generic_value", width,
                        i.get("start").getAsFloat(), i.get("end").getAsFloat(), i.has("step") ? i.get("step").getAsFloat() : 0.0F,
                        i.has("initial") ? i.get("initial").getAsFloat() : Float.NaN);
                break;
            default:
                return;
        }
        this.inputs.add(input);
        this.middle.add(input);
    }

    private Button button(JsonObject b, int defaultWidth) {
        int w = b.has("width") ? b.get("width").getAsInt() : defaultWidth;
        return new Button(b, Math.max(1, Math.min(1024, w)));
    }

    // ---- layout

    private int footerTop() {
        int h = 0;
        for (Part p : this.footer) {
            h += p.height() + GAP;
        }
        return this.height - h - 6;
    }

    private void place() {
        int y = TOP - this.scroll;
        this.contentHeight = 0;
        for (Part p : this.middle) {
            p.place((this.width - p.width()) / 2, y);
            y += p.height() + GAP;
            this.contentHeight += p.height() + GAP;
        }
        int fy = footerTop();
        for (Part p : this.footer) {
            p.place((this.width - p.width()) / 2, fy);
            fy += p.height() + GAP;
        }
    }

    private int maxScroll() {
        return Math.max(0, this.contentHeight - (footerTop() - TOP - GAP));
    }

    private boolean inMiddle(int y) {
        return y >= TOP - 2 && y < footerTop() - 2;
    }

    // ---- drawing and input

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(this.fontRenderer, this.title.getFormattedText(), this.width / 2, 12, 0xFFFFFF);
        place();
        Runnable hover = null;
        for (Part p : this.middle) {
            if (p.y + p.height() > TOP - 2 && p.y < footerTop() - 2) {
                Runnable h = p.draw(mouseX, mouseY, partialTicks, inMiddle(mouseY));
                hover = h != null ? h : hover;
            }
        }
        for (Part p : this.footer) {
            Runnable h = p.draw(mouseX, mouseY, partialTicks, true);
            hover = h != null ? h : hover;
        }
        if (this.waiting) {
            drawCenteredString(this.fontRenderer, I18n.format("gui.waiting_for_response"), this.width / 2, 22, 0xA0A0A0);
        }
        if (hover != null) {
            hover.run();
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            // Cleanroom's lwjglx gives 1 a notch, LWJGL 2 gives 120: only the sign counts.
            this.scroll = Math.max(0, Math.min(maxScroll(), this.scroll - Integer.signum(wheel) * 20));
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (this.waiting) {
            return;
        }
        for (Part p : this.footer) {
            if (p.click(mouseX, mouseY, mouseButton)) {
                return;
            }
        }
        boolean in = inMiddle(mouseY);
        for (Part p : new ArrayList<Part>(this.middle)) {
            if (p instanceof TextInput) {
                ((TextInput) p).field.mouseClicked(mouseX, mouseY, mouseButton);
            }
            if (in && p.click(mouseX, mouseY, mouseButton)) {
                return;
            }
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        for (Input i : this.inputs) {
            if (i instanceof RangeInput) {
                ((RangeInput) i).dragging = false;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        for (Input i : this.inputs) {
            if (i instanceof RangeInput && ((RangeInput) i).dragging) {
                ((RangeInput) i).set(mouseX);
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == 1) {
            if (!this.dialog.has("can_close_with_escape") || this.dialog.get("can_close_with_escape").getAsBoolean()) {
                escape();
            }
            return;
        }
        for (Input i : this.inputs) {
            if (i instanceof TextInput && ((TextInput) i).field.textboxKeyTyped(typedChar, keyCode)) {
                return;
            }
        }
    }

    @Override
    public void updateScreen() {
        for (Input i : this.inputs) {
            if (i instanceof TextInput) {
                ((TextInput) i).field.updateCursorCounter();
            }
        }
    }

    /** Escape: the {@code no} button's action of a confirmation, the exit button's of the others, else close. */
    private void escape() {
        JsonElement exit = "confirmation".equals(this.type) ? this.dialog.get("no") : this.dialog.get("exit_action");
        if (exit != null && exit.isJsonObject() && exit.getAsJsonObject().has("action")) {
            run(exit.getAsJsonObject().get("action"));
        } else {
            this.mc.displayGuiScreen(null);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return !this.dialog.has("pause") || this.dialog.get("pause").getAsBoolean();
    }

    /** @return each input's value by key, as {@code $(key)} reads it */
    public Map<String, String> values() {
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (Input i : this.inputs) {
            out.put(i.key, i.value());
        }
        return out;
    }

    /** Runs a button's action, then the dialog's {@code after_action}. */
    void run(@Nullable JsonElement action) {
        if (action != null && action.isJsonObject()) {
            JsonObject a = action.getAsJsonObject();
            String t = Dialogs.type(a);
            switch (t) {
                case "show_dialog": {
                    JsonObject next = Dialogs.open(this.dialog, a.get("dialog"));
                    if (next != null) {
                        this.mc.displayGuiScreen(new GuiDialog(next));
                        return;
                    }
                    break;
                }
                case "suggest_command": {
                    String command = a.has("command") ? a.get("command").getAsString() : "";
                    this.mc.displayGuiScreen(new GuiChat(command));
                    return;
                }
                case "open_url":
                case "change_page":
                    handle(Dialogs.chatClick(a));
                    if ("open_url".equals(t)) {
                        // The link's confirm screen is up; it comes back here.
                        return;
                    }
                    break;
                case "run_command":
                    handle(Dialogs.chatClick(a));
                    break;
                case "copy_to_clipboard":
                    setClipboardString(a.has("value") ? a.get("value").getAsString() : "");
                    break;
                case "custom":
                    Dialogs.sendCustom(a.has("id") ? a.get("id").getAsString() : "", a.has("payload") ? a.get("payload").toString() : "");
                    break;
                case "dynamic/run_command": {
                    String command = Dialogs.fill(a.has("template") ? a.get("template").getAsString() : "", values());
                    sendChatMessage(command.startsWith("/") ? command : "/" + command, false);
                    break;
                }
                case "dynamic/custom": {
                    JsonObject payload = new JsonObject();
                    for (Map.Entry<String, String> e : values().entrySet()) {
                        payload.addProperty(e.getKey(), e.getValue());
                    }
                    if (a.has("additions") && a.get("additions").isJsonObject()) {
                        for (Map.Entry<String, JsonElement> e : a.getAsJsonObject("additions").entrySet()) {
                            payload.add(e.getKey(), e.getValue());
                        }
                    }
                    Dialogs.sendCustom(a.has("id") ? a.get("id").getAsString() : "", payload.toString());
                    break;
                }
                default:
                    break;
            }
        }
        String after = this.dialog.has("after_action") ? this.dialog.get("after_action").getAsString() : "close";
        if ("wait_for_response".equals(after)) {
            this.waiting = true;
        } else if (!"none".equals(after) && this.mc.currentScreen == this) {
            this.mc.displayGuiScreen(null);
        }
    }

    private void handle(@Nullable ClickEvent click) {
        if (click != null) {
            handleComponentClick(new TextComponentString("").setStyle(new Style().setClickEvent(click)));
        }
    }

    // ---- parts

    /** One thing in the column. */
    abstract class Part {
        int x;
        int y;

        abstract int width();

        abstract int height();

        void place(int x, int y) {
            this.x = x;
            this.y = y;
        }

        /** @return what to draw on top when the mouse is over it (a tooltip), or null */
        @Nullable
        abstract Runnable draw(int mouseX, int mouseY, float partialTicks, boolean hoverable);

        boolean click(int mouseX, int mouseY, int button) {
            return false;
        }

        boolean over(int mouseX, int mouseY) {
            return mouseX >= this.x && mouseX < this.x + width() && mouseY >= this.y && mouseY < this.y + height();
        }
    }

    /** A plain message: wrapped, centered, its click and hover events working. */
    final class Text extends Part {
        final List<ITextComponent> lines;
        final int w;

        Text(ITextComponent text, int width) {
            this.w = Math.max(1, Math.min(1024, width));
            this.lines = GuiUtilRenderComponents.splitText(text, this.w, GuiDialog.this.fontRenderer, true, true);
        }

        @Override
        int width() {
            return this.w;
        }

        @Override
        int height() {
            return this.lines.size() * 9;
        }

        @Override
        Runnable draw(int mouseX, int mouseY, float pt, boolean hoverable) {
            for (int i = 0; i < this.lines.size(); i++) {
                String s = this.lines.get(i).getFormattedText();
                GuiDialog.this.fontRenderer.drawStringWithShadow(s,
                        this.x + (this.w - GuiDialog.this.fontRenderer.getStringWidth(s)) / 2, this.y + i * 9, 0xFFFFFF);
            }
            final ITextComponent at = hoverable ? at(mouseX, mouseY) : null;
            return at == null || at.getStyle().getHoverEvent() == null ? null : () -> handleComponentHover(at, mouseX, mouseY);
        }

        @Override
        boolean click(int mouseX, int mouseY, int button) {
            ITextComponent at = at(mouseX, mouseY);
            return at != null && handleComponentClick(at);
        }

        @Nullable
        ITextComponent at(int mouseX, int mouseY) {
            int line = (mouseY - this.y) / 9;
            if (mouseY < this.y || line >= this.lines.size()) {
                return null;
            }
            ITextComponent l = this.lines.get(line);
            int cx = this.x + (this.w - GuiDialog.this.fontRenderer.getStringWidth(l.getFormattedText())) / 2;
            for (ITextComponent c : l) {
                if (c instanceof TextComponentString) {
                    cx += GuiDialog.this.fontRenderer.getStringWidth(
                            GuiUtilRenderComponents.removeTextColorsIfConfigured(((TextComponentString) c).getText(), false));
                    if (cx > mouseX) {
                        return c;
                    }
                }
            }
            return null;
        }
    }

    /** An item body: the stack in its box, its description beside it. */
    final class Item extends Part {
        final ItemStack stack;
        @Nullable
        final Text description;
        final boolean decorations;
        final boolean tooltip;
        final int w;
        final int h;

        Item(ItemStack stack, @Nullable Text description, boolean decorations, boolean tooltip, int w, int h) {
            this.stack = stack;
            this.description = description;
            this.decorations = decorations;
            this.tooltip = tooltip;
            this.w = Math.max(1, Math.min(256, w));
            this.h = Math.max(1, Math.min(256, h));
        }

        @Override
        int width() {
            return this.w + (this.description == null ? 0 : 2 + this.description.width());
        }

        @Override
        int height() {
            return Math.max(this.h, this.description == null ? 0 : this.description.height());
        }

        @Override
        void place(int x, int y) {
            super.place(x, y);
            if (this.description != null) {
                this.description.place(x + this.w + 2, y);
            }
        }

        @Override
        Runnable draw(int mouseX, int mouseY, float pt, boolean hoverable) {
            int ix = this.x + (this.w - 16) / 2;
            int iy = this.y + (this.h - 16) / 2;
            RenderHelper.enableGUIStandardItemLighting();
            GlStateManager.enableDepth();
            GuiDialog.this.itemRender.renderItemAndEffectIntoGUI(this.stack, ix, iy);
            if (this.decorations) {
                GuiDialog.this.itemRender.renderItemOverlays(GuiDialog.this.fontRenderer, this.stack, ix, iy);
            }
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableDepth();
            Runnable hover = this.description == null ? null : this.description.draw(mouseX, mouseY, pt, hoverable);
            if (hover == null && hoverable && this.tooltip && !this.stack.isEmpty() && mouseX >= this.x && mouseX < this.x + this.w
                    && mouseY >= this.y && mouseY < this.y + this.h) {
                return () -> renderToolTip(this.stack, mouseX, mouseY);
            }
            return hover;
        }

        @Override
        boolean click(int mouseX, int mouseY, int button) {
            return this.description != null && this.description.click(mouseX, mouseY, button);
        }
    }

    /** A dialog button. */
    final class Button extends Part {
        final JsonObject json;
        final GuiButton button;

        Button(JsonObject json, int w) {
            this.json = json;
            this.button = new GuiButton(0, 0, 0, w, 20, Texts.build(json.get("label")).getFormattedText());
        }

        @Override
        int width() {
            return this.button.width;
        }

        @Override
        int height() {
            return 20;
        }

        @Override
        void place(int x, int y) {
            super.place(x, y);
            this.button.x = x;
            this.button.y = y;
        }

        @Override
        Runnable draw(int mouseX, int mouseY, float pt, boolean hoverable) {
            this.button.enabled = !GuiDialog.this.waiting;
            this.button.drawButton(GuiDialog.this.mc, hoverable ? mouseX : -1, hoverable ? mouseY : -1, pt);
            if (hoverable && this.json.has("tooltip") && over(mouseX, mouseY)) {
                ITextComponent tip = Texts.build(this.json.get("tooltip"));
                return () -> drawHoveringText(GuiDialog.this.fontRenderer.listFormattedStringToWidth(tip.getFormattedText(), 200), mouseX, mouseY);
            }
            return null;
        }

        @Override
        boolean click(int mouseX, int mouseY, int b) {
            if (b != 0 || !this.button.mousePressed(GuiDialog.this.mc, mouseX, mouseY)) {
                return false;
            }
            this.button.playPressSound(GuiDialog.this.mc.getSoundHandler());
            run(this.json.get("action"));
            return true;
        }
    }

    /** Buttons side by side. */
    final class Row extends Part {
        final Button[] buttons;

        Row(Button... buttons) {
            this.buttons = buttons;
        }

        @Override
        int width() {
            int w = 0;
            for (Button b : this.buttons) {
                w += b.width() + GAP;
            }
            return Math.max(0, w - GAP);
        }

        @Override
        int height() {
            return 20;
        }

        @Override
        void place(int x, int y) {
            super.place(x, y);
            for (Button b : this.buttons) {
                b.place(x, y);
                x += b.width() + GAP;
            }
        }

        @Override
        Runnable draw(int mouseX, int mouseY, float pt, boolean hoverable) {
            Runnable hover = null;
            for (Button b : this.buttons) {
                Runnable h = b.draw(mouseX, mouseY, pt, hoverable);
                hover = h != null ? h : hover;
            }
            return hover;
        }

        @Override
        boolean click(int mouseX, int mouseY, int button) {
            for (Button b : this.buttons) {
                if (b.click(mouseX, mouseY, button)) {
                    return true;
                }
            }
            return false;
        }
    }

    abstract class Input extends Part {
        final String key;

        Input(String key) {
            this.key = key;
        }

        abstract String value();
    }

    final class TextInput extends Input {
        @Nullable
        final ITextComponent label;
        final GuiTextField field;

        TextInput(String key, @Nullable ITextComponent label, int w, String initial, int maxLength) {
            super(key);
            this.label = label;
            this.field = new GuiTextField(0, GuiDialog.this.fontRenderer, 0, 0, Math.max(1, Math.min(1024, w)), 20);
            this.field.setMaxStringLength(Math.max(1, maxLength));
            this.field.setText(initial);
        }

        @Override
        int width() {
            return this.field.width;
        }

        @Override
        int height() {
            return (this.label == null ? 0 : 11) + 20;
        }

        @Override
        void place(int x, int y) {
            super.place(x, y);
            this.field.x = x;
            this.field.y = y + (this.label == null ? 0 : 11);
        }

        @Override
        Runnable draw(int mouseX, int mouseY, float pt, boolean hoverable) {
            if (this.label != null) {
                GuiDialog.this.fontRenderer.drawStringWithShadow(this.label.getFormattedText(), this.x, this.y, 0xE0E0E0);
            }
            this.field.drawTextBox();
            return null;
        }

        @Override
        String value() {
            return this.field.getText();
        }
    }

    final class BoolInput extends Input {
        final ITextComponent label;
        final String onTrue;
        final String onFalse;
        boolean on;

        BoolInput(String key, ITextComponent label, boolean initial, String onTrue, String onFalse) {
            super(key);
            this.label = label;
            this.on = initial;
            this.onTrue = onTrue;
            this.onFalse = onFalse;
        }

        @Override
        int width() {
            return 21 + GuiDialog.this.fontRenderer.getStringWidth(this.label.getFormattedText());
        }

        @Override
        int height() {
            return 17;
        }

        @Override
        Runnable draw(int mouseX, int mouseY, float pt, boolean hoverable) {
            boolean over = hoverable && over(mouseX, mouseY);
            drawRect(this.x, this.y, this.x + 17, this.y + 17, over ? 0xFFFFFFFF : 0xFFA0A0A0);
            drawRect(this.x + 1, this.y + 1, this.x + 16, this.y + 16, 0xFF000000);
            if (this.on) {
                drawCenteredString(GuiDialog.this.fontRenderer, "✔", this.x + 9, this.y + 5, 0xFFFFFF);
            }
            GuiDialog.this.fontRenderer.drawStringWithShadow(this.label.getFormattedText(), this.x + 21, this.y + 5, 0xE0E0E0);
            return null;
        }

        @Override
        boolean click(int mouseX, int mouseY, int button) {
            if (button == 0 && over(mouseX, mouseY)) {
                this.on = !this.on;
                return true;
            }
            return false;
        }

        @Override
        String value() {
            return this.on ? this.onTrue : this.onFalse;
        }
    }

    final class OptionInput extends Input {
        @Nullable
        final ITextComponent label;
        final List<String> ids = new ArrayList<String>();
        final List<ITextComponent> names = new ArrayList<ITextComponent>();
        final GuiButton button;
        int index;

        OptionInput(String key, @Nullable ITextComponent label, int w, JsonArray options) {
            super(key);
            this.label = label;
            for (JsonElement o : options) {
                String id = o.isJsonObject() ? o.getAsJsonObject().get("id").getAsString() : o.getAsString();
                if (o.isJsonObject() && o.getAsJsonObject().has("initial") && o.getAsJsonObject().get("initial").getAsBoolean()) {
                    this.index = this.ids.size();
                }
                this.ids.add(id);
                this.names.add(o.isJsonObject() && o.getAsJsonObject().has("display") ? Texts.build(o.getAsJsonObject().get("display"))
                        : new TextComponentString(id));
            }
            this.button = new GuiButton(0, 0, 0, Math.max(1, Math.min(1024, w)), 20, "");
        }

        @Override
        int width() {
            return this.button.width;
        }

        @Override
        int height() {
            return 20;
        }

        @Override
        void place(int x, int y) {
            super.place(x, y);
            this.button.x = x;
            this.button.y = y;
        }

        @Override
        Runnable draw(int mouseX, int mouseY, float pt, boolean hoverable) {
            String shown = this.names.isEmpty() ? "" : this.names.get(this.index).getFormattedText();
            this.button.displayString = this.label == null ? shown : I18n.format("options.generic_value", this.label.getFormattedText(), shown);
            this.button.drawButton(GuiDialog.this.mc, hoverable ? mouseX : -1, hoverable ? mouseY : -1, pt);
            return null;
        }

        @Override
        boolean click(int mouseX, int mouseY, int b) {
            if (this.ids.isEmpty() || !this.button.mousePressed(GuiDialog.this.mc, mouseX, mouseY)) {
                return false;
            }
            this.button.playPressSound(GuiDialog.this.mc.getSoundHandler());
            this.index = (this.index + (b == 1 || isShiftKeyDown() ? this.ids.size() - 1 : 1)) % this.ids.size();
            return true;
        }

        @Override
        String value() {
            return this.ids.isEmpty() ? "" : this.ids.get(this.index);
        }
    }

    final class RangeInput extends Input {
        final ITextComponent label;
        final String format;
        final int w;
        final float start;
        final float end;
        final float step;
        float value;
        boolean dragging;

        RangeInput(String key, ITextComponent label, String format, int w, float start, float end, float step, float initial) {
            super(key);
            this.label = label;
            this.format = format;
            this.w = Math.max(1, Math.min(1024, w));
            this.start = start;
            this.end = end;
            this.step = step;
            this.value = snap(Float.isNaN(initial) ? (start + end) / 2.0F : initial);
        }

        float snap(float v) {
            float lo = Math.min(this.start, this.end);
            float hi = Math.max(this.start, this.end);
            if (this.step > 0.0F) {
                v = this.start + Math.round((v - this.start) / this.step) * this.step;
            }
            return Math.max(lo, Math.min(hi, v));
        }

        void set(int mouseX) {
            float t = Math.max(0.0F, Math.min(1.0F, (mouseX - (this.x + 4)) / (float) (this.w - 8)));
            this.value = snap(this.start + (this.end - this.start) * t);
        }

        @Override
        int width() {
            return this.w;
        }

        @Override
        int height() {
            return 20;
        }

        @Override
        Runnable draw(int mouseX, int mouseY, float pt, boolean hoverable) {
            GuiButton look = new GuiButton(0, this.x, this.y, this.w, 20, "");
            look.enabled = false;
            look.drawButton(GuiDialog.this.mc, -1, -1, pt);
            float t = this.end == this.start ? 0.0F : (this.value - this.start) / (this.end - this.start);
            int kx = this.x + (int) (t * (this.w - 8));
            drawRect(kx, this.y, kx + 8, this.y + 20, 0xFF808080);
            drawRect(kx + 1, this.y + 1, kx + 7, this.y + 19, hoverable && over(mouseX, mouseY) ? 0xFFE0E0E0 : 0xFFC0C0C0);
            String text = I18n.format(this.format, this.label.getFormattedText(), value());
            drawCenteredString(GuiDialog.this.fontRenderer, text, this.x + this.w / 2, this.y + 6, 0xFFFFFF);
            return null;
        }

        @Override
        boolean click(int mouseX, int mouseY, int button) {
            if (button == 0 && over(mouseX, mouseY)) {
                this.dragging = true;
                set(mouseX);
                return true;
            }
            return false;
        }

        @Override
        String value() {
            return number(this.value);
        }
    }

    /** @return a number as today's dialogs write it into {@code $(key)}: whole numbers with no point */
    public static String number(float v) {
        return v == Math.rint(v) && Math.abs(v) < 1.0E9F ? Integer.toString((int) v) : Float.toString(v);
    }
}
