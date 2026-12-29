package com.exiledradio.backportcore.block.client;

import com.exiledradio.backportcore.block.BlockJigsaw;
import com.exiledradio.backportcore.block.TestBlocksNetwork;
import com.exiledradio.backportcore.block.TileEntityTestInstance;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 1.21.5's {@code TestInstanceBlockEditScreen}, widget for widget and in its places: the Test Instance ID field, the
 * test's description (asked of the server as the id is typed; the last run's error first), the size fields, Rotation,
 * Entities, Reset and Load, Save Structure (only with no rotation and a valid id), Load and Run, Done and Cancel.
 * Export Structure is left out, as outside today's development builds ({@code /test export} does it). Since Core 1.8.0.
 */
@SideOnly(Side.CLIENT)
public class TestInstanceScreen extends GuiScreen {

    static final int LABEL = 0xC0C0C0;
    static final int WIDTH = 316;
    static final int INFO_LINES = 8;

    private final TileEntityTestInstance block;
    @Nullable
    private String[] kept;

    public GuiTextField idEdit;
    public GuiTextField sizeXEdit;
    public GuiTextField sizeYEdit;
    public GuiTextField sizeZEdit;
    private final List<GuiTextField> fields = new ArrayList<GuiTextField>();
    public GuiButton rotationButton;
    public GuiButton entitiesButton;
    public GuiButton resetButton;
    public GuiButton saveButton;
    public GuiButton runButton;
    public GuiButton doneButton;
    public GuiButton cancelButton;
    public Rotation rotation;
    public boolean includeEntities;
    private ITextComponent info = new TextComponentString("");

    public TestInstanceScreen(TileEntityTestInstance block) {
        this.block = block;
        this.rotation = block.getRotation();
        this.includeEntities = !block.ignoreEntities();
    }

    public TileEntityTestInstance block() {
        return this.block;
    }

    private int widgetX(int index, int count) {
        return (int) ((float) (this.width / 2 - 158) + (float) index * (8.0F + exactWidgetSize(count)));
    }

    private static int widgetSize(int count) {
        return (int) exactWidgetSize(count);
    }

    private static float exactWidgetSize(int count) {
        return (float) (WIDTH - (count - 1) * 8) / (float) count;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();
        this.fields.clear();
        int x0 = this.width / 2 - 158;
        this.idEdit = field(x0, 40, WIDTH, 128);
        ResourceLocation test = this.block.test();
        this.idEdit.setText(test != null ? test.toString() : "");
        this.idEdit.setFocused(true);
        this.sizeXEdit = field(widgetX(0, 5), 160, widgetSize(5), 15);
        this.sizeYEdit = field(widgetX(1, 5), 160, widgetSize(5), 15);
        this.sizeZEdit = field(widgetX(2, 5), 160, widgetSize(5), 15);
        setSize(this.block.getSize());
        if (this.kept != null) {
            for (int i = 0; i < this.fields.size(); i++) {
                this.fields.get(i).setText(this.kept[i]);
            }
        }
        this.rotationButton = addButton(new GuiButton(1, widgetX(3, 5), 160, widgetSize(5), 20, rotationDisplay(this.rotation)));
        this.entitiesButton = addButton(new GuiButton(2, widgetX(4, 5), 160, widgetSize(5), 20, entitiesLabel()));
        this.resetButton = addButton(new GuiButton(3, widgetX(0, 2), 185, widgetSize(2), 20, I18n.format("test_instance.action.reset")));
        this.saveButton = addButton(new GuiButton(4, widgetX(1, 2), 185, widgetSize(2), 20, I18n.format("test_instance.action.save")));
        this.runButton = addButton(new GuiButton(5, widgetX(0, 3), 210, widgetSize(3), 20, I18n.format("test_instance.action.run")));
        this.doneButton = addButton(new GuiButton(6, widgetX(1, 3), 210, widgetSize(3), 20, I18n.format("gui.done")));
        this.cancelButton = addButton(new GuiButton(7, widgetX(2, 3), 210, widgetSize(3), 20, I18n.format("gui.cancel")));
        updateTestInfo(this.kept == null);
    }

    private GuiTextField field(int x, int y, int width, int max) {
        GuiTextField f = new GuiTextField(this.fields.size(), this.fontRenderer, x, y, width, 20);
        f.setMaxStringLength(max);
        this.fields.add(f);
        return f;
    }

    static String rotationDisplay(Rotation r) {
        switch (r) {
            case CLOCKWISE_90: return "90";
            case CLOCKWISE_180: return "180";
            case COUNTERCLOCKWISE_90: return "270";
            default: return "0";
        }
    }

    private String entitiesLabel() {
        return I18n.format(this.includeEntities ? "options.on" : "options.off");
    }

    private void setSize(BlockPos size) {
        this.sizeXEdit.setText(Integer.toString(size.getX()));
        this.sizeYEdit.setText(Integer.toString(size.getY()));
        this.sizeZEdit.setText(Integer.toString(size.getZ()));
    }

    /** Today's {@code ResourceLocation.tryParse}. */
    @Nullable
    static ResourceLocation parseId(String text) {
        if (!BlockJigsaw.isValidId(text)) {
            return null;
        }
        int colon = text.indexOf(':');
        return colon < 0 ? new ResourceLocation("minecraft", text) : new ResourceLocation(colon == 0 ? "minecraft" : text.substring(0, colon),
                text.substring(colon + 1));
    }

    static int parseSize(String text) {
        try {
            return Math.max(1, Math.min(48, Integer.parseInt(text)));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private void updateSaveState() {
        this.saveButton.enabled = this.rotation == Rotation.NONE && parseId(this.idEdit.getText()) != null;
    }

    private void updateTestInfo(boolean init) {
        if (!sendToServer(init ? TestBlocksNetwork.Action.INIT : TestBlocksNetwork.Action.QUERY)) {
            ITextComponent c = new TextComponentTranslation("test_instance.description.invalid_id");
            c.getStyle().setColor(TextFormatting.RED);
            this.info = c;
        }
        updateSaveState();
    }

    /** The packet an action sends, from the screen's fields. */
    public TestBlocksNetwork.InstanceAction action(TestBlocksNetwork.Action action) {
        BlockPos size = new BlockPos(parseSize(this.sizeXEdit.getText()), parseSize(this.sizeYEdit.getText()), parseSize(this.sizeZEdit.getText()));
        return new TestBlocksNetwork.InstanceAction(this.block.getPos(), action, parseId(this.idEdit.getText()), size, this.rotation,
                !this.includeEntities);
    }

    private boolean sendToServer(TestBlocksNetwork.Action action) {
        TestBlocksNetwork.send(action(action));
        return parseId(this.idEdit.getText()) != null;
    }

    /** 1.21.5's {@code setStatus}: the last run's error (if any), then the description; the structure's size if known. */
    public void setStatus(ITextComponent status, @Nullable BlockPos size) {
        ITextComponent out = new TextComponentString("");
        ITextComponent error = this.block.errorMessage();
        if (error != null) {
            ITextComponent red = new TextComponentString("");
            red.getStyle().setColor(TextFormatting.RED);
            red.appendSibling(error.createCopy());
            out.appendSibling(new TextComponentTranslation("test_instance.description.failed", red));
            out.appendSibling(new TextComponentString("\n\n"));
        }
        out.appendSibling(status);
        this.info = out;
        if (size != null) {
            setSize(size);
        }
    }

    public ITextComponent info() {
        return this.info;
    }

    @Override
    public void onResize(Minecraft mc, int w, int h) {
        this.kept = new String[this.fields.size()];
        for (int i = 0; i < this.fields.size(); i++) {
            this.kept[i] = this.fields.get(i).getText();
        }
        super.onResize(mc, w, h);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        for (GuiTextField f : this.fields) {
            f.updateCursorCounter();
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) {
            return;
        }
        if (button == this.rotationButton) {
            Rotation[] all = Rotation.values();
            this.rotation = all[(this.rotation.ordinal() + (isShiftKeyDown() ? all.length - 1 : 1)) % all.length];
            this.rotationButton.displayString = rotationDisplay(this.rotation);
            updateSaveState();
        } else if (button == this.entitiesButton) {
            this.includeEntities = !this.includeEntities;
            this.entitiesButton.displayString = entitiesLabel();
        } else if (button == this.resetButton) {
            sendToServer(TestBlocksNetwork.Action.RESET);
            this.mc.displayGuiScreen(null);
        } else if (button == this.saveButton) {
            sendToServer(TestBlocksNetwork.Action.SAVE);
            this.mc.displayGuiScreen(null);
        } else if (button == this.runButton) {
            sendToServer(TestBlocksNetwork.Action.RUN);
            this.mc.displayGuiScreen(null);
        } else if (button == this.doneButton) {
            sendToServer(TestBlocksNetwork.Action.SET);
            this.mc.displayGuiScreen(null);
        } else if (button == this.cancelButton) {
            this.mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_TAB) {
            int at = 0;
            for (int i = 0; i < this.fields.size(); i++) {
                if (this.fields.get(i).isFocused()) {
                    at = i;
                }
            }
            int next = (at + (isShiftKeyDown() ? this.fields.size() - 1 : 1)) % this.fields.size();
            for (int i = 0; i < this.fields.size(); i++) {
                this.fields.get(i).setFocused(i == next);
            }
            return;
        }
        for (GuiTextField f : this.fields) {
            if (f.isFocused()) {
                String before = f.getText();
                if (f.textboxKeyTyped(typedChar, keyCode)) {
                    if (f == this.idEdit && !before.equals(f.getText())) {
                        updateTestInfo(false);
                    }
                    return;
                }
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        for (GuiTextField f : this.fields) {
            f.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        for (GuiTextField f : this.fields) {
            f.drawTextBox();
        }
        int x0 = this.width / 2 - 158;
        drawCenteredString(this.fontRenderer, I18n.format("tile.backportcore.test_instance_block.name"), this.width / 2, 10, 0xFFFFFF);
        drawString(this.fontRenderer, I18n.format("test_instance_block.test_id"), x0, 30, LABEL);
        drawString(this.fontRenderer, I18n.format("test_instance_block.size"), x0, 150, LABEL);
        drawString(this.fontRenderer, I18n.format("test_instance_block.rotation"), this.rotationButton.x, 150, LABEL);
        drawString(this.fontRenderer, I18n.format("test_instance_block.entities"), this.entitiesButton.x, 150, LABEL);
        // Today's FittingMultiLineTextWidget: the text wrapped to the width, eight lines high.
        int y = 70;
        int shown = 0;
        for (String part : this.info.getFormattedText().split("\n", -1)) {
            List<String> lines = part.isEmpty() ? Collections.singletonList("") : this.fontRenderer.listFormattedStringToWidth(part, WIDTH);
            for (String line : lines) {
                if (shown++ >= INFO_LINES) {
                    return;
                }
                drawString(this.fontRenderer, line, x0, y, 0xFFFFFF);
                y += this.fontRenderer.FONT_HEIGHT;
            }
        }
    }
}
