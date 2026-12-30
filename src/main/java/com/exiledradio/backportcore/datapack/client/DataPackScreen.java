package com.exiledradio.backportcore.datapack.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.NewWorldPacks;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 26.4's {@code PackSelectionScreen} for a new world's data packs, over {@link NewWorldPacks}: Available on the left,
 * Selected on the right with the topmost pack first and the game's own data last, a search box, Open Pack Folder and
 * Done. The arrows on a pack's icon are 1.12.2's own ({@code resource_packs.png}, the same art). Packs put in the open
 * folder show up by themselves.
 *
 * <p>Packs dropped on the window are added after a question, and the keyboard picks and moves rows, as today. Where
 * the window cannot take files ({@link FileDrops}: LWJGL 2, so Forge) files copied in the file
 * manager are pasted with Ctrl+V ({@link ClipboardFiles}), and the line under the title says so. A pack from the folder
 * for every world is marked so, and where the choice cannot do all of a pack
 * ({@link com.exiledradio.backportcore.datapack.StartupOnly}) that line says it instead, the files on hover.
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public final class DataPackScreen extends GuiScreen {

    private static final ResourceLocation ARROWS = new ResourceLocation("textures/gui/resource_packs.png");
    private static final ResourceLocation UNKNOWN_PACK = new ResourceLocation("textures/misc/unknown_pack.png");
    private static final int DONE = 0;
    private static final int OPEN = 1;
    private static final int LIST_WIDTH = 200;
    private static final int YELLOW = 0xFFFF55;

    private final GuiScreen parent;
    public final NewWorldPacks packs;
    /** Pack id to its icon; the default icon where it has none. */
    private final Map<String, ResourceLocation> icons = new HashMap<String, ResourceLocation>();

    public PackList available;
    public PackList selected;
    @Nullable
    private GuiTextField search;
    private String filter = "";
    private int top;
    private int bottom;
    private int ticks;
    /** The list the keyboard is in, or null: the search box. */
    @Nullable
    private PackList focus;
    private String folderState;
    private String reloadState;
    /** The yellow lines under the title: what the choice cannot do. Empty: none. */
    private List<String> notes = Collections.emptyList();
    private List<String> noteFiles = Collections.emptyList();

    DataPackScreen(GuiScreen parent, NewWorldPacks packs) {
        this.parent = parent;
        this.packs = packs;
        this.folderState = folderState();
        this.reloadState = this.folderState;
    }

    /** 1.19.4's screen has the search box. */
    private static boolean searchLook() {
        return Presentation.isAtLeast(LookArea.MENUS, "1.19.4");
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();
        int y = 4 + 9 + 4 + 9 + 4 + (Math.max(1, wrappedNotes().size()) - 1) * 10;
        if (searchLook()) {
            this.search = new GuiTextField(2, this.fontRenderer, this.width / 2 - 100, y, 200, 15);
            this.search.setMaxStringLength(256);
            this.search.setText(this.filter);
            this.search.setFocused(this.focus == null);
            y += 15 + 4;
        } else {
            this.search = null;
            this.filter = "";
        }
        this.top = y;
        this.bottom = this.height - 33;
        this.buttonList.add(new GuiButton(OPEN, this.width / 2 - 154, this.height - 27, 150, 20, I18n.format("pack.openFolder")));
        this.buttonList.add(new GuiButton(DONE, this.width / 2 + 4, this.height - 27, 150, 20, I18n.format("gui.done")));
        // 15 from the middle as today, closer where that would cut the left list off (today's does).
        int gap = Math.max(4, Math.min(15, this.width / 2 - LIST_WIDTH));
        boolean onAvailable = this.focus != null && this.focus == this.available;
        this.available = list(this.available, this.width / 2 - gap - LIST_WIDTH, "pack.available.title");
        this.selected = list(this.selected, this.width / 2 + gap, "pack.selected.title");
        if (this.focus != null) {
            this.focus = onAvailable ? this.available : this.selected;
        }
        populate();
        FileDrops.listen(this::filesDropped);
    }

    private PackList list(@Nullable PackList before, int x, String title) {
        PackList list = new PackList(this.mc, this.height, this.top, this.bottom, I18n.format(title));
        list.setSlotXBoundsFromLeft(x);
        if (before != null) {
            list.scroll = before.scrolled();
            list.focused = before.focused;
        }
        return list;
    }

    /** The rows of both lists, as far as the search finds them. */
    private void populate() {
        this.available.entries.clear();
        for (PackRepository.Pack p : this.packs.available()) {
            if (matches(p)) {
                this.available.entries.add(new Entry(p));
            }
        }
        this.selected.entries.clear();
        List<PackRepository.Pack> on = new ArrayList<PackRepository.Pack>(this.packs.selected());
        Collections.reverse(on);
        for (PackRepository.Pack p : on) {
            if (matches(p)) {
                this.selected.entries.add(new Entry(p));
            }
        }
        if (matches("vanilla", I18n.format("dataPack.vanilla.name"), I18n.format("dataPack.vanilla.description"))) {
            this.selected.entries.add(new Entry(null));
        }
        this.available.restore();
        this.selected.restore();
        if (this.focus != null && this.focus.row() < 0) {
            // Its row is gone (the search, or the folder).
            this.focus.focused = this.focus.entries.isEmpty() ? null : this.focus.entries.get(0).id();
        }
    }

    private boolean matches(PackRepository.Pack p) {
        return matches(p.id, NewWorldPacks.name(p), NewWorldPacks.description(p).getUnformattedText());
    }

    private boolean matches(String... texts) {
        String lower = this.filter.toLowerCase(Locale.ROOT);
        for (String t : texts) {
            if (t.toLowerCase(Locale.ROOT).contains(lower)) {
                return true;
            }
        }
        return false;
    }

    /** As typing it in the search box. */
    public void setFilter(String text) {
        if (this.search != null && !this.search.getText().equals(text)) {
            this.search.setText(text);
        }
        this.filter = text;
        populate();
    }

    // ---- the folder

    /** Names, sizes and dates of what the two folders hold, to see a change. */
    private String folderState() {
        StringBuilder sb = new StringBuilder();
        for (File folder : new File[] {PackRepository.globalFolder(), this.packs.madeFolder()}) {
            File[] files = folder == null ? null : folder.listFiles();
            if (files != null) {
                Arrays.sort(files);
                for (File f : files) {
                    sb.append(f.getName()).append(' ').append(f.length()).append(' ').append(f.lastModified()).append('\n');
                }
            }
            sb.append('|');
        }
        return sb.toString();
    }

    @Override
    public void updateScreen() {
        if (this.search != null) {
            this.search.updateCursorCounter();
        }
        if (++this.ticks % 20 == 0) {
            // A change is read once it has been still for a second (a pack being copied in), as today's screen waits.
            String now = folderState();
            if (now.equals(this.folderState) && !now.equals(this.reloadState)) {
                this.reloadState = now;
                reload();
            }
            this.folderState = now;
        }
        if (this.ticks % 5 == 0) {
            readNotes();
        }
    }

    /** Files dropped on the window: asked about, then copied to the new world's folder, as today's screen does. */
    public void filesDropped(final List<File> files) {
        if (this.mc.currentScreen != this) {
            return;
        }
        this.mc.displayGuiScreen(new GuiYesNo((yes, id) -> {
            this.mc.displayGuiScreen(this);
            if (yes) {
                addDropped(files);
            }
        }, I18n.format("pack.dropConfirm"), names(files), 0));
    }

    /**
     * Files copied in the file manager, as if dropped: Forge's window takes no dropped files.
     *
     * @return false when no files were copied; the search box then pastes text
     */
    public boolean pasteFiles() {
        List<File> files;
        try {
            files = ClipboardFiles.read();
        } catch (Exception | LinkageError e) {
            BackportCore.LOGGER.warn("The copied files could not be read: {}", e.toString());
            return false;
        }
        if (files.isEmpty()) {
            return false;
        }
        filesDropped(files);
        return true;
    }

    private void addDropped(List<File> files) {
        List<File> wrong;
        try {
            wrong = this.packs.add(files);
        } catch (IOException e) {
            NewWorldPacksClient.copyFailed(e);
            wrong = Collections.emptyList();
        }
        reload();
        this.reloadState = this.folderState = folderState();
        if (!wrong.isEmpty()) {
            this.mc.displayGuiScreen(new Rejected(this, names(wrong)));
        }
    }

    private static String names(List<File> files) {
        List<String> names = new ArrayList<String>();
        for (File f : files) {
            names.add(f.getName());
        }
        return String.join(", ", names);
    }

    /** Looks through the folders again. */
    public void reload() {
        this.packs.rescan();
        dropIcons();
        populate();
    }

    /** The lines about what the choice cannot do; the layout moves down when there are more of them. */
    private void readNotes() {
        List<String> needs = new ArrayList<String>();
        List<String> files = new ArrayList<String>();
        for (PackRepository.Pack p : this.packs.selected()) {
            if (!this.packs.concerns(p)) {
                continue;
            }
            List<String> list = this.packs.notFollowing(p);
            if (list != null && !list.isEmpty()) {
                needs.add(NewWorldPacks.name(p));
                files.addAll(list);
            }
        }
        List<String> out = new ArrayList<String>();
        if (!needs.isEmpty()) {
            out.add(I18n.format("backportcore.datapacks.needs_global", String.join(", ", needs)));
        }
        List<String> broken = this.packs.notPacks();
        if (!broken.isEmpty()) {
            out.add(I18n.format("backportcore.datapacks.not_packs", String.join(", ", broken)));
        }
        if (!out.equals(this.notes) || !files.equals(this.noteFiles)) {
            this.notes = out;
            this.noteFiles = files;
            initGui();
        }
    }

    private List<String> wrappedNotes() {
        List<String> out = new ArrayList<String>();
        for (String n : this.notes) {
            out.addAll(this.fontRenderer.listFormattedStringToWidth(n, this.width - 20));
        }
        return out;
    }

    /** For the self-test: the yellow lines shown. */
    public List<String> notes() {
        return this.notes;
    }

    // ---- actions

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == DONE) {
            this.mc.displayGuiScreen(this.parent);
        } else if (button.id == OPEN) {
            try {
                OpenGlHelper.openFile(this.packs.folder());
            } catch (IOException e) {
                NewWorldPacksClient.copyFailed(e);
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            // Escape keeps the choice, as Done does.
            this.mc.displayGuiScreen(this.parent);
        } else if (isKeyComboCtrlV(keyCode) && pasteFiles()) {
            return;
        } else if (key(keyCode, isShiftKeyDown())) {
            return;
        } else if (this.search != null && this.search.textboxKeyTyped(typedChar, keyCode)) {
            setFilter(this.search.getText());
        }
    }

    // ---- the keyboard, as today's screen: Tab and the arrows go to a row, Enter or the space bar moves the pack to the
    // other list, Shift with up or down moves it in its list

    /** @return false for a key that types in the search box */
    public boolean key(int key, boolean shift) {
        if (key == Keyboard.KEY_TAB) {
            nextFocus(shift);
        } else if (this.focus != null) {
            rowKey(key, shift);
        } else if (key == Keyboard.KEY_DOWN) {
            focusOn(this.available.entries.isEmpty() ? this.selected : this.available, true);
        } else {
            return false;
        }
        return true;
    }

    private void nextFocus(boolean back) {
        List<PackList> stops = new ArrayList<PackList>();
        if (this.search != null) {
            stops.add(null);
        }
        for (PackList list : new PackList[] {this.available, this.selected}) {
            if (!list.entries.isEmpty()) {
                stops.add(list);
            }
        }
        if (!stops.isEmpty()) {
            int at = stops.indexOf(this.focus);
            focusOn(stops.get(Math.floorMod(at < 0 ? 0 : at + (back ? -1 : 1), stops.size())), false);
        }
    }

    /** @param first true for the list's first row, false for the row it had */
    private void focusOn(@Nullable PackList list, boolean first) {
        if (list != null && list.entries.isEmpty()) {
            return;
        }
        this.focus = list;
        if (this.search != null) {
            this.search.setFocused(list == null);
        }
        if (list != null) {
            if (first || list.row() < 0) {
                list.focused = list.entries.get(0).id();
            }
            list.show(list.row());
        }
    }

    private void rowKey(int key, boolean shift) {
        PackList list = this.focus;
        int row = list.row();
        if (row < 0) {
            focusOn(null, false);
            return;
        }
        Entry entry = list.entries.get(row);
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER || key == Keyboard.KEY_SPACE) {
            if (entry.pack != null) {
                PackList other = list == this.available ? this.selected : this.available;
                if (list == this.available) {
                    select(entry.pack);
                } else {
                    this.packs.unselect(entry.pack);
                    populate();
                }
                focusOn(other, true);
            }
        } else if (key == Keyboard.KEY_UP || key == Keyboard.KEY_DOWN) {
            int step = key == Keyboard.KEY_UP ? -1 : 1;
            if (shift) {
                // The list shows the highest pack first.
                if (list == this.selected && entry.pack != null && this.packs.canMove(entry.pack, -step)) {
                    this.packs.move(entry.pack, -step);
                    populate();
                    list.show(list.row());
                }
            } else if (row + step < 0) {
                if (this.search != null) {
                    focusOn(null, false);
                }
            } else if (row + step < list.entries.size()) {
                list.focused = list.entries.get(row + step).id();
                list.show(row + step);
            }
        } else if (key == Keyboard.KEY_LEFT) {
            focusOn(this.available, false);
        } else if (key == Keyboard.KEY_RIGHT) {
            focusOn(this.selected, false);
        }
    }

    /** For the self-test: the pack the keyboard is on ({@code ""} for the game's own), or null in the search box. */
    @Nullable
    public String focusedPack() {
        return this.focus == null ? null : this.focus.focused;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (this.search != null) {
            this.search.mouseClicked(mouseX, mouseY, mouseButton);
            if (this.search.isFocused()) {
                this.focus = null;
            } else if (this.focus == null) {
                // Typing goes on in the search box, as before a row is clicked.
                this.search.setFocused(true);
            }
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (this.mc.currentScreen == this && !this.available.mouseClicked(mouseX, mouseY, mouseButton)) {
            this.selected.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        this.available.mouseReleased(mouseX, mouseY, state);
        this.selected.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        this.available.handleMouseInput();
        this.selected.handleMouseInput();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        FileDrops.stop();
        dropIcons();
    }

    /** Turns a pack on, asking first when its pack.mcmeta can't be read. */
    public void select(final PackRepository.Pack p) {
        NewWorldPacks.Compatibility c = NewWorldPacks.compatibility(p);
        if (c == NewWorldPacks.Compatibility.COMPATIBLE) {
            this.packs.select(p);
            populate();
            return;
        }
        this.mc.displayGuiScreen(new GuiYesNo((yes, id) -> {
            if (yes) {
                this.packs.select(p);
            }
            this.mc.displayGuiScreen(this);
        }, I18n.format("pack.incompatible.confirm.title"), I18n.format("pack.incompatible.confirm." + c.key), 0));
    }

    // ---- drawing

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        this.available.drawScreen(mouseX, mouseY, partialTicks);
        this.selected.drawScreen(mouseX, mouseY, partialTicks);
        drawCenteredString(this.fontRenderer, I18n.format("dataPack.title"), this.width / 2, 4, 0xFFFFFF);
        List<String> lines = wrappedNotes();
        if (lines.isEmpty()) {
            drawCenteredString(this.fontRenderer, FileDrops.listening() ? I18n.format("pack.dropInfo")
                    : I18n.format("backportcore.dataPacks.pasteInfo", Minecraft.IS_RUNNING_ON_MAC ? "Cmd" : "Ctrl"), this.width / 2, 17, 0x808080);
        }
        for (int i = 0; i < lines.size(); i++) {
            drawCenteredString(this.fontRenderer, lines.get(i), this.width / 2, 17 + i * 10, YELLOW);
        }
        if (this.search != null) {
            this.search.drawTextBox();
            if (this.search.getText().isEmpty()) {
                this.fontRenderer.drawStringWithShadow(TextFormatting.GRAY.toString() + TextFormatting.ITALIC + I18n.format("gui.packSelection.search"),
                        this.search.x + 4, this.search.y + (15 - 8) / 2, 0xFFFFFF);
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (!this.noteFiles.isEmpty() && mouseY >= 16 && mouseY < 17 + lines.size() * 10) {
            drawHoveringText(fileLines(), mouseX, mouseY);
        }
        for (GuiButton b : this.buttonList) {
            if (b.id == OPEN && b.isMouseOver()) {
                drawHoveringText(I18n.format("pack.folderInfo"), mouseX, mouseY);
            }
        }
    }

    private List<String> fileLines() {
        int most = 12;
        List<String> out = new ArrayList<String>(this.noteFiles.subList(0, Math.min(most, this.noteFiles.size())));
        if (this.noteFiles.size() > most) {
            out.add(TextFormatting.ITALIC + I18n.format("container.shulkerBox.more", this.noteFiles.size() - most));
        }
        return out;
    }

    private ResourceLocation icon(@Nullable PackRepository.Pack p) {
        String key = p == null ? "" : p.id;
        ResourceLocation known = this.icons.get(key);
        if (known != null) {
            return known;
        }
        ResourceLocation icon = UNKNOWN_PACK;
        try {
            BufferedImage image = null;
            if (p == null) {
                image = this.mc.getResourcePackRepository().rprDefaultResourcePack.getPackImage();
            } else {
                try (InputStream in = p.open("pack.png")) {
                    if (in != null) {
                        image = TextureUtil.readBufferedImage(in);
                    }
                }
            }
            if (image != null) {
                icon = this.mc.getTextureManager().getDynamicTextureLocation("backportcore_datapack_icon", new DynamicTexture(image));
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Data pack {}: its icon does not read: {}", key, e.toString());
        }
        this.icons.put(key, icon);
        return icon;
    }

    private void dropIcons() {
        for (ResourceLocation icon : this.icons.values()) {
            if (icon != UNKNOWN_PACK) {
                this.mc.getTextureManager().deleteTexture(icon);
            }
        }
        this.icons.clear();
    }

    private FontRenderer font() {
        return this.fontRenderer;
    }

    /** What was dropped and is no pack: today's notice, and back. */
    public static final class Rejected extends GuiScreen {
        private final GuiScreen back;
        private final String names;
        private List<String> lines = Collections.emptyList();

        Rejected(GuiScreen back, String names) {
            this.back = back;
            this.names = names;
        }

        @Override
        public void initGui() {
            this.lines = this.fontRenderer.listFormattedStringToWidth(I18n.format("pack.dropRejected.message", this.names).replace("\\n", "\n"),
                    this.width - 50);
            int y = Math.min(this.height - 24, 90 + this.lines.size() * 9 + 12);
            this.buttonList.add(new GuiButton(0, this.width / 2 - 75, y, 150, 20, I18n.format("gui.back")));
        }

        @Override
        protected void actionPerformed(GuiButton button) {
            this.mc.displayGuiScreen(this.back);
        }

        @Override
        protected void keyTyped(char typedChar, int keyCode) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                this.mc.displayGuiScreen(this.back);
            }
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawDefaultBackground();
            drawCenteredString(this.fontRenderer, I18n.format("pack.dropRejected.title"), this.width / 2, 70, 0xFFFFFF);
            for (int i = 0; i < this.lines.size(); i++) {
                drawCenteredString(this.fontRenderer, this.lines.get(i), this.width / 2, 90 + i * 9, 0xFFFFFF);
            }
            super.drawScreen(mouseX, mouseY, partialTicks);
        }
    }

    /** One of the two lists. */
    public final class PackList extends GuiListExtended {
        public final List<Entry> entries = new ArrayList<Entry>();
        private final String title;
        private float scroll;
        /** The {@link Entry#id} of the row the keyboard is or was on, or null. */
        @Nullable
        private String focused;

        PackList(Minecraft mc, int height, int top, int bottom, String title) {
            super(mc, LIST_WIDTH, height, top, bottom, 36);
            this.title = title;
            this.centerListVertically = false;
            setHasListHeader(true, 13);
        }

        @Override
        protected void drawListHeader(int insideLeft, int insideTop, Tessellator tessellator) {
            String s = TextFormatting.UNDERLINE.toString() + TextFormatting.BOLD + this.title;
            font().drawString(s, insideLeft + this.width / 2 - font().getStringWidth(s) / 2, Math.min(this.top + 3, insideTop), 0xFFFFFF);
        }

        @Override
        public IGuiListEntry getListEntry(int index) {
            return this.entries.get(index);
        }

        @Override
        protected int getSize() {
            return this.entries.size();
        }

        @Override
        public int getListWidth() {
            return this.width;
        }

        @Override
        protected int getScrollBarX() {
            return this.right - 6;
        }

        int row() {
            for (int i = 0; i < this.entries.size(); i++) {
                if (this.entries.get(i).id().equals(this.focused)) {
                    return i;
                }
            }
            return -1;
        }

        /** Scrolls as far as this row needs to be seen whole. */
        void show(int row) {
            int y = this.top + 4 - getAmountScrolled() + this.headerPadding + row * this.slotHeight;
            // The first row with the list's title over it.
            int above = y - this.top - 4 - (row == 0 ? this.headerPadding : 0);
            int below = this.bottom - 4 - y - this.slotHeight;
            if (above < 0) {
                scrollBy(above);
            } else if (below < 0) {
                scrollBy(-below);
            }
        }

        float scrolled() {
            return this.amountScrolled;
        }

        void restore() {
            if (this.scroll != 0.0F) {
                this.amountScrolled = this.scroll;
                this.scroll = 0.0F;
            }
            bindAmountScrolled();
        }
    }

    /** A pack's row; null: the game's own data, which cannot be moved. */
    public final class Entry implements GuiListExtended.IGuiListEntry {
        @Nullable
        public final PackRepository.Pack pack;
        public final String name;
        public final String description;
        private final NewWorldPacks.Compatibility compatibility;

        Entry(@Nullable PackRepository.Pack pack) {
            this.pack = pack;
            this.name = pack == null ? I18n.format("dataPack.vanilla.name") : NewWorldPacks.name(pack);
            this.compatibility = pack == null ? NewWorldPacks.Compatibility.COMPATIBLE : NewWorldPacks.compatibility(pack);
            if (pack == null) {
                this.description = I18n.format("pack.nameAndSource", I18n.format("dataPack.vanilla.description"), I18n.format("pack.source.builtin"));
            } else {
                String from = I18n.format(pack.source == PackRepository.Source.WORLD ? "pack.source.world" : "backportcore.datapacks.all_worlds");
                String text = NewWorldPacks.description(pack).getFormattedText();
                this.description = text.isEmpty() ? "(" + from + ")" : I18n.format("pack.nameAndSource", text, from);
            }
        }

        String id() {
            return this.pack == null ? "" : this.pack.id;
        }

        /** @return true for the row the keyboard is on */
        private boolean focused() {
            PackList list = DataPackScreen.this.focus;
            return list != null && id().equals(list.focused) && list.entries.contains(this);
        }

        private boolean on() {
            return DataPackScreen.this.packs.selected().contains(this.pack);
        }

        @Override
        public void drawEntry(int slotIndex, int x, int y, int listWidth, int slotHeight, int mouseX, int mouseY, boolean isSelected, float partialTicks) {
            Minecraft mc = DataPackScreen.this.mc;
            boolean bad = this.compatibility != NewWorldPacks.Compatibility.COMPATIBLE;
            if (focused()) {
                drawRect(x - 2, y - 2, x - 2 + listWidth, y + slotHeight + 2, 0xFFFFFFFF);
                drawRect(x - 1, y - 1, x - 3 + listWidth, y + slotHeight + 1, 0xFF000000);
            }
            if (bad) {
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                drawRect(x - 1, y - 1, x + listWidth - 9, y + slotHeight + 1, 0xFF770000);
            }
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            mc.getTextureManager().bindTexture(icon(this.pack));
            GlStateManager.enableBlend();
            Gui.drawModalRectWithCustomSizedTexture(x, y, 0.0F, 0.0F, 32, 32, 32.0F, 32.0F);
            String title = this.name;
            String text = this.description;
            if (this.pack != null && (mc.gameSettings.touchscreen || isSelected || focused())) {
                drawRect(x, y, x + 32, y + 32, 0xA0909090);
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                GlStateManager.enableBlend();
                mc.getTextureManager().bindTexture(ARROWS);
                int mx = mouseX - x;
                int my = mouseY - y;
                if (bad) {
                    title = I18n.format("pack.incompatible");
                    text = I18n.format("pack.incompatible." + this.compatibility.key);
                }
                if (!on()) {
                    arrow(x, y, 0, mx < 32);
                } else {
                    arrow(x, y, 32, mx < 16);
                    if (DataPackScreen.this.packs.canMove(this.pack, 1)) {
                        arrow(x, y, 96, mx < 32 && mx > 16 && my < 16);
                    }
                    if (DataPackScreen.this.packs.canMove(this.pack, -1)) {
                        arrow(x, y, 64, mx < 32 && mx > 16 && my > 16);
                    }
                }
            }
            int room = (on() || this.pack == null ? DataPackScreen.this.selected : DataPackScreen.this.available).getMaxScroll() > 0 ? 151 : 157;
            if (font().getStringWidth(title) > room) {
                title = font().trimStringToWidth(title, room - font().getStringWidth("...")) + "...";
            }
            font().drawStringWithShadow(title, x + 34, y + 1, 0xFFFFFF);
            List<String> lines = font().listFormattedStringToWidth(text, room);
            for (int i = 0; i < 2 && i < lines.size(); i++) {
                font().drawStringWithShadow(lines.get(i), x + 34, y + 12 + 10 * i, 0x808080);
            }
        }

        private void arrow(int x, int y, int u, boolean lit) {
            Gui.drawModalRectWithCustomSizedTexture(x, y, u, lit ? 32.0F : 0.0F, 32, 32, 256.0F, 256.0F);
        }

        @Override
        public void updatePosition(int slotIndex, int x, int y, float partialTicks) {
        }

        @Override
        public boolean mousePressed(int slotIndex, int mouseX, int mouseY, int mouseEvent, int relativeX, int relativeY) {
            // A click puts the keyboard on the row.
            focusOn(DataPackScreen.this.available.entries.contains(this) ? DataPackScreen.this.available : DataPackScreen.this.selected, false);
            DataPackScreen.this.focus.focused = id();
            if (this.pack == null || relativeX < 0 || relativeX > 32) {
                return false;
            }
            NewWorldPacks packs = DataPackScreen.this.packs;
            if (!on()) {
                select(this.pack);
                return true;
            }
            if (relativeX < 16) {
                packs.unselect(this.pack);
            } else if (relativeX > 16 && relativeY < 16 && packs.canMove(this.pack, 1)) {
                packs.move(this.pack, 1);
            } else if (relativeX > 16 && relativeY > 16 && packs.canMove(this.pack, -1)) {
                packs.move(this.pack, -1);
            } else {
                return false;
            }
            populate();
            return true;
        }

        @Override
        public void mouseReleased(int slotIndex, int x, int y, int mouseEvent, int relativeX, int relativeY) {
        }
    }
}
