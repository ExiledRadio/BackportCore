package com.exiledradio.backportcore.block.client;

import com.exiledradio.backportcore.block.TestBlockMode;
import com.exiledradio.backportcore.block.TestBlocksNetwork;
import com.exiledradio.backportcore.block.TileEntityTestBlock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

import javax.annotation.Nullable;
import java.io.IOException;

/**
 * 1.21.5's {@code TestBlockEditScreen}, widget for widget and in its places: the block's name, the Message field (hidden
 * in start mode), the mode button with the mode's line above it, Done and Cancel. Done sends the mode and message.
 * Since Core 1.8.0.
 */
@SideOnly(Side.CLIENT)
public class TestBlockScreen extends GuiScreen {

    static final int LABEL = 0xA0A0A0;

    private final BlockPos position;
    public TestBlockMode mode;
    private String message;
    @Nullable
    private String kept;

    public GuiTextField messageEdit;
    public GuiButton modeButton;
    public GuiButton doneButton;
    public GuiButton cancelButton;

    public TestBlockScreen(TileEntityTestBlock block) {
        this.position = block.getPos();
        this.mode = block.getMode();
        this.message = block.getMessage();
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();
        int cx = this.width / 2;
        this.messageEdit = new GuiTextField(0, this.fontRenderer, cx - 152, 80, 240, 20);
        this.messageEdit.setMaxStringLength(128);
        this.messageEdit.setText(this.kept != null ? this.kept : this.message);
        this.messageEdit.setFocused(true);
        this.modeButton = addButton(new GuiButton(1, cx - 4 - 150, 185, 50, 20, ""));
        updateMode(this.mode);
        this.doneButton = addButton(new GuiButton(2, cx - 4 - 150, 210, 150, 20, I18n.format("gui.done")));
        this.cancelButton = addButton(new GuiButton(3, cx + 4, 210, 150, 20, I18n.format("gui.cancel")));
    }

    public void updateMode(TestBlockMode mode) {
        this.mode = mode;
        this.messageEdit.setVisible(mode != TestBlockMode.START);
        this.modeButton.displayString = mode.displayName().getFormattedText();
    }

    @Override
    public void onResize(Minecraft mc, int w, int h) {
        this.kept = this.messageEdit.getText();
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
        this.messageEdit.updateCursorCounter();
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) {
            return;
        }
        if (button == this.modeButton) {
            TestBlockMode[] all = TestBlockMode.values();
            updateMode(all[(this.mode.ordinal() + (isShiftKeyDown() ? all.length - 1 : 1)) % all.length]);
        } else if (button == this.doneButton) {
            onDone();
        } else if (button == this.cancelButton) {
            this.mc.displayGuiScreen(null);
        }
    }

    /** The packet Done sends. */
    public TestBlocksNetwork.SetTestBlock message() {
        return new TestBlocksNetwork.SetTestBlock(this.position, this.mode, this.messageEdit.getText());
    }

    private void onDone() {
        this.message = this.messageEdit.getText();
        TestBlocksNetwork.send(message());
        this.mc.displayGuiScreen(null);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (this.messageEdit.getVisible() && this.messageEdit.textboxKeyTyped(typedChar, keyCode)) {
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (this.messageEdit.getVisible()) {
            this.messageEdit.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        this.messageEdit.drawTextBox();
        drawCenteredString(this.fontRenderer, I18n.format("tile.backportcore.test_block.name"), this.width / 2, 10, 0xFFFFFF);
        if (this.mode != TestBlockMode.START) {
            drawString(this.fontRenderer, I18n.format("test_block.message"), this.width / 2 - 153, 70, LABEL);
        }
        drawString(this.fontRenderer, I18n.format(this.mode.detailedKey()), this.width / 2 - 153, 174, LABEL);
    }
}
