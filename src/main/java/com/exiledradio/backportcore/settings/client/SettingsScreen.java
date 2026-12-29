package com.exiledradio.backportcore.settings.client;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.client.MenuScreens;
import com.exiledradio.backportcore.settings.BackportSettings;
import com.exiledradio.backportcore.settings.BiomeWeightsPage;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.settings.LookFeelPage;
import com.exiledradio.backportcore.settings.SettingsModel.Entry;
import com.exiledradio.backportcore.settings.SettingsModel.Group;
import com.exiledradio.backportcore.settings.SettingsModel.Page;
import com.exiledradio.backportcore.settings.SettingsModel;
import com.exiledradio.backportcore.settings.Updates;
import com.exiledradio.backportcore.settings.client.SettingsControl.FieldControl;
import com.exiledradio.backportcore.settings.client.SettingsControl.SliderControl;
import com.exiledradio.backportcore.settings.client.SettingsRow.EntryRow;
import com.exiledradio.backportcore.settings.client.SettingsRow.GroupRow;
import com.exiledradio.backportcore.settings.client.SettingsRow.MessageRow;
import com.exiledradio.backportcore.settings.client.SettingsRow.UpdateRow;
import com.exiledradio.backportcore.worldgen.BiomeWeights;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Core's settings screen. Every installed backport on the left (and the ones not installed, dimmed); the chosen
 * one's features on the right, each an on/off row that opens to its settings. Search covers every mod. Changes
 * wait until Done (or Esc, as vanilla's options screens save on Esc); Undo Changes drops them.
 */
@SideOnly(Side.CLIENT)
public class SettingsScreen extends GuiScreen {

    enum View {
        FEATURES("backportcore.settings.view.features"),
        ALL("backportcore.settings.view.all"),
        CHANGED("backportcore.settings.view.changed");

        final String langKey;

        View(String langKey) {
            this.langKey = langKey;
        }
    }

    private static final int ID_RESET_PAGE = 1;
    private static final int ID_UNDO = 2;
    private static final int ID_DONE = 3;
    private static final int ID_VIEW = 10;
    private static final int ID_GET = 20;
    private static final long SERVER_TIMEOUT_MS = 3000L;

    private final GuiScreen parent;
    private final List<String> side = new ArrayList<String>();
    private String selected;
    View view = View.FEATURES;
    /** The Biome Weights page's tab; null for its first. */
    private BiomeWeights.Dimension biomeTab;
    final Map<Entry, String[]> staged = new LinkedHashMap<Entry, String[]>();
    final Set<Group> expanded = new HashSet<Group>();
    private final List<SettingsRow> rows = new ArrayList<SettingsRow>();

    private GuiTextField search;
    private String query = "";
    private int scroll;
    /** Opened for the Biome Weights section: scroll to it once the rows are built. */
    private boolean scrollToBiomes;
    private int contentHeight;
    private boolean draggingBar;
    SliderControl dragging;
    FieldControl focused;
    private long askedAt;

    private int sideX;
    private int sideW;
    private int mainX;
    private int mainW;
    private int top;
    private int bottom;
    private int headerH;
    private int listTop;
    private int listBottom;
    private int infoY;
    private GuiButton done;
    private GuiButton resetPage;
    private GuiButton getIt;
    private final GuiButton[] chips = new GuiButton[3];

    List<String> hoverLines = new ArrayList<String>();
    private int hoverColor = SettingsStyle.MUTED;
    private String hoverFull = "";

    public SettingsScreen(GuiScreen parent, String modid) {
        this.parent = parent;
        for (Family.Member m : Family.MEMBERS) {
            this.side.add(m.modid);
        }
        for (String id : BackportSettings.modids()) {
            if (!this.side.contains(id) && !BiomeWeightsPage.ID.equals(id)) {
                this.side.add(id);
            }
        }
        // Biome Weights is a section of the Family page (LookFeelPage.familyPage), not a page of its own: asking
        // for it opens the Family page scrolled to that section.
        if (BiomeWeightsPage.ID.equals(modid)) {
            this.scrollToBiomes = true;
            modid = BackportCore.MOD_ID;
        }
        this.selected = this.side.contains(modid) ? modid : BackportCore.MOD_ID;
    }

    FontRenderer font() {
        return this.fontRenderer;
    }

    // --- values ------------------------------------------------------------------------------------------------

    boolean serverControlled(Entry e) {
        return e.side == SettingsModel.Side.SERVER && SettingsClient.remote();
    }

    /** @return the value before this screen's changes: the server's for a server setting on a server */
    String[] base(Entry e) {
        if (serverControlled(e)) {
            Map<String, String[]> sv = SettingsClient.serverValues();
            if (sv != null && sv.containsKey(e.id)) {
                return sv.get(e.id);
            }
        }
        return e.get();
    }

    String[] value(Entry e) {
        String[] v = this.staged.get(e);
        return v != null ? v : base(e);
    }

    void stage(Entry e, String[] v) {
        if (SettingsModel.same(v, base(e))) {
            this.staged.remove(e);
        } else {
            this.staged.put(e, v);
        }
    }

    /** @return null if this setting can be changed here, else why not, as a lang key */
    String lockReason(Entry e) {
        if (serverControlled(e)) {
            Map<String, String[]> sv = SettingsClient.serverValues();
            if (sv == null) {
                return SettingsClient.waitingForServer() && !timedOut() ? "backportcore.settings.server.waiting" : "backportcore.settings.server.none";
            }
            if (!sv.containsKey(e.id)) {
                return "backportcore.settings.server.missing";
            }
            return SettingsClient.serverCanEdit() ? null : "backportcore.settings.server.opsOnly";
        }
        if (e.worldRestart && this.mc.world != null) {
            return "backportcore.settings.leaveWorld";
        }
        return null;
    }

    private boolean timedOut() {
        return System.currentTimeMillis() - this.askedAt > SERVER_TIMEOUT_MS;
    }

    void serverAnswered() {
        rebuild();
    }

    private Page page() {
        // The Family page holds the Look & Feel sections too.
        return BackportCore.MOD_ID.equals(this.selected) ? LookFeelPage.familyPage() : BackportSettings.page(this.selected);
    }

    /** @return the Look &amp; Feel page's master switch, as this screen shows it (with its staged change), or true */
    boolean newerLookOn() {
        Page look = LookFeelPage.page();
        if (look.groups.isEmpty() || look.groups.get(0).toggle == null) {
            return true;
        }
        return "true".equals(value(look.groups.get(0).toggle)[0]);
    }

    /** @return true for a look setting the master switch turns off for now (its own choice is kept) */
    boolean offByMaster(Entry e) {
        // Single features' ON and OFF work whatever the master switch.
        return e.lookSection != null && !LookFeelPage.isMaster(e) && !"".equals(e.lookSection) && !"features".equals(e.lookSection)
                && !newerLookOn();
    }

    int pageColor(String modid) {
        Family.Member m = Family.get(modid);
        return m != null ? m.color : SettingsStyle.CORE;
    }

    // --- layout -----------------------------------------------------------------------------------------------

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        SettingsClient.open = this;
        this.sideW = this.width >= 400 ? 120 : 92;
        this.sideX = 6;
        this.mainX = this.sideX + this.sideW + 4;
        this.mainW = this.width - this.mainX - 6;
        this.top = 26;
        this.bottom = this.height - 30;
        this.infoY = this.bottom - 24;
        this.headerH = this.mainW >= 290 ? 26 : 48;
        this.listTop = this.top + this.headerH;
        this.listBottom = this.infoY - 2;

        int sw = Math.min(160, this.width / 3);
        String text = this.search == null ? "" : this.search.getText();
        this.search = new GuiTextField(0, this.fontRenderer, this.width - 6 - sw, 5, sw, 16);
        this.search.setMaxStringLength(64);
        this.search.setText(text);

        this.buttonList.clear();
        int bw = this.mainW >= 290 ? 90 : 66;
        int by = this.height - 25;
        int bx = this.mainX + this.mainW - bw;
        this.done = new GuiButton(ID_DONE, bx, by, bw, 20, "");
        this.buttonList.add(this.done);
        this.buttonList.add(new GuiButton(ID_UNDO, bx - bw - 4, by, bw, 20, I18n.format("backportcore.settings.undo")));
        this.resetPage = new GuiButton(ID_RESET_PAGE, bx - 2 * (bw + 4), by, bw, 20, I18n.format("backportcore.settings.resetPage"));
        this.buttonList.add(this.resetPage);
        int cw = 54;
        int cx = this.headerH == 26 ? this.mainX + this.mainW - 6 - 3 * cw - 4 : this.mainX + 4;
        int cy = this.headerH == 26 ? this.top + 3 : this.top + 25;
        for (int i = 0; i < 3; i++) {
            this.chips[i] = new GuiButton(ID_VIEW + i, cx + i * (cw + 2), cy, cw, 20, I18n.format(View.values()[i].langKey));
            this.buttonList.add(this.chips[i]);
        }
        this.getIt = new GuiButton(ID_GET, this.mainX + this.mainW / 2 - 75, this.top + 110, 150, 20, I18n.format("backportcore.settings.getIt"));
        this.buttonList.add(this.getIt);

        if (SettingsClient.remote() && SettingsClient.serverValues() == null && !SettingsClient.waitingForServer()) {
            this.askedAt = System.currentTimeMillis();
            SettingsClient.askServer();
        } else if (this.askedAt == 0L) {
            this.askedAt = System.currentTimeMillis();
        }
        rebuild();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (SettingsClient.open == this) {
            SettingsClient.open = null;
        }
    }

    void updateButtons() {
        boolean installed = page() != null;
        boolean searching = !this.query.isEmpty();
        List<BiomeWeights.Dimension> tabs = biomeTabs();
        for (int i = 0; i < 3; i++) {
            if (tabs != null) {
                // The Biome Weights page: the chips are its dimension tabs.
                this.chips[i].visible = !searching && i < tabs.size();
                this.chips[i].enabled = i < tabs.size() && tabs.get(i) != biomeTab();
                this.chips[i].displayString = i < tabs.size() ? I18n.format(tabs.get(i).langKey()) : "";
                continue;
            }
            this.chips[i].displayString = I18n.format(View.values()[i].langKey);
            this.chips[i].visible = installed && !searching;
            this.chips[i].enabled = this.view.ordinal() != i;
        }
        this.getIt.visible = !installed && !searching && Family.get(this.selected) != null;
        this.resetPage.visible = installed || searching;
        this.done.displayString = this.staged.isEmpty() ? I18n.format("gui.done")
                : I18n.format("backportcore.settings.doneCount", this.staged.size());
    }

    /** @return the Biome Weights page's tabs while it is shown, else null */
    private List<BiomeWeights.Dimension> biomeTabs() {
        Page page = page();
        return page != null && BiomeWeightsPage.ID.equals(page.modid) && this.query.isEmpty() ? BiomeWeightsPage.dimensions(page) : null;
    }

    /** @return the Biome Weights tab shown */
    BiomeWeights.Dimension biomeTab() {
        List<BiomeWeights.Dimension> tabs = biomeTabs();
        if (tabs == null || tabs.isEmpty()) {
            return this.biomeTab;
        }
        return this.biomeTab != null && tabs.contains(this.biomeTab) ? this.biomeTab : tabs.get(0);
    }

    /** Shows a Biome Weights tab (the settings shots use it). */
    public void showBiomeTab(BiomeWeights.Dimension d) {
        this.biomeTab = d;
        this.scroll = 0;
        rebuild();
    }

    // --- rows -------------------------------------------------------------------------------------------------

    void rebuild() {
        this.rows.clear();
        this.focused = null;
        if (!this.query.isEmpty()) {
            buildSearch();
        } else {
            Page page = page();
            if (page != null) {
                buildPage(page);
            }
        }
        int y = 0;
        for (SettingsRow r : this.rows) {
            r.y = y;
            y += r.h;
        }
        this.contentHeight = y;
        if (this.scrollToBiomes) {
            this.scrollToBiomes = false;
            for (SettingsRow r : this.rows) {
                if (r instanceof GroupRow && BiomeWeightsPage.ID.equals(((GroupRow) r).g.page.modid)) {
                    this.scroll = Math.max(0, r.y - 2 * 16);
                    break;
                }
            }
        }
        clampScroll();
        updateButtons();
    }

    private void buildPage(Page page) {
        // Newer releases: every outdated family mod on the Family page, a mod's own on its page.
        for (Family.Member m : Updates.outdated()) {
            if (BackportCore.MOD_ID.equals(page.modid) || m.modid.equals(page.modid)) {
                this.rows.add(new UpdateRow(this, m));
            }
        }
        if (SettingsClient.remote() && hasServerEntries(page)) {
            if (SettingsClient.serverValues() == null) {
                this.rows.add(new MessageRow(this, I18n.format(SettingsClient.waitingForServer() && !timedOut()
                        ? "backportcore.settings.server.waiting" : "backportcore.settings.server.none"), SettingsStyle.RESTART));
            } else if (!SettingsClient.serverCanEdit()) {
                this.rows.add(new MessageRow(this, I18n.format("backportcore.settings.server.opsOnly"), SettingsStyle.MUTED));
            } else {
                this.rows.add(new MessageRow(this, I18n.format("backportcore.settings.server.op"), SettingsStyle.SERVER));
            }
        }
        boolean biomes = BiomeWeightsPage.ID.equals(page.modid);
        if (biomes) {
            this.rows.add(new MessageRow(this, I18n.format("backportcore.settings.biomes.note"), SettingsStyle.MUTED));
        }
        if (this.view == View.CHANGED && !biomes) {
            int before = this.rows.size();
            for (Entry e : page.entries) {
                if (!e.isDefault(value(e)) || this.staged.containsKey(e)) {
                    this.rows.add(new EntryRow(this, e, 0, SettingsStyle.name(e.group)));
                }
            }
            if (this.rows.size() == before) {
                this.rows.add(new MessageRow(this, I18n.format("backportcore.settings.allDefault"), SettingsStyle.MUTED));
            }
            return;
        }
        BiomeWeights.Dimension biomeHeading = null;
        for (Group g : page.groups) {
            if (g.toggle == null && g.entries.isEmpty()) {
                continue;
            }
            if (biomes && BiomeWeightsPage.dimension(g) != biomeTab()) {
                continue;
            }
            boolean biomeGroup = BiomeWeightsPage.ID.equals(g.page.modid);
            // On the Family page: a heading for each dimension's biome weights, the note under the first.
            if (biomeGroup && !biomes && BiomeWeightsPage.dimension(g) != biomeHeading) {
                boolean first = biomeHeading == null;
                if (first) {
                    this.rows.add(new MessageRow(this, "", SettingsStyle.MUTED));
                }
                biomeHeading = BiomeWeightsPage.dimension(g);
                this.rows.add(new MessageRow(this, I18n.format("backportcore.settings.biomes.heading",
                        I18n.format(biomeHeading.langKey())), SettingsStyle.CORE));
                if (first) {
                    this.rows.add(new MessageRow(this, I18n.format("backportcore.settings.biomes.note"), SettingsStyle.MUTED));
                }
            }
            this.rows.add(new GroupRow(this, g, null));
            // Biome weights are all sliders: every mod's open.
            if (this.view == View.ALL || biomes || biomeGroup || this.expanded.contains(g)) {
                for (Entry e : g.entries) {
                    this.rows.add(new EntryRow(this, e, 14, null));
                }
            }
        }
    }

    private static boolean hasServerEntries(Page page) {
        for (Entry e : page.entries) {
            if (e.side == SettingsModel.Side.SERVER) {
                return true;
            }
        }
        return false;
    }

    private void buildSearch() {
        String q = this.query.toLowerCase(Locale.ROOT);
        int found = 0;
        for (Page page : SettingsModel.pages()) {
            String mod = SettingsClient.modName(page.modid);
            for (Group g : page.groups) {
                String gName = SettingsStyle.name(g);
                if (g.toggle != null && matches(q, gName, SettingsStyle.description(g), g.path)) {
                    this.rows.add(new GroupRow(this, g, mod));
                    found++;
                }
                for (Entry e : g.entries) {
                    if (matches(q, SettingsStyle.name(e), SettingsStyle.description(e), e.id)) {
                        this.rows.add(new EntryRow(this, e, 0, mod + " › " + gName));
                        found++;
                    }
                }
                if (found >= 300) {
                    return;
                }
            }
        }
        if (found == 0) {
            this.rows.add(new MessageRow(this, I18n.format("backportcore.settings.noMatch", this.query), SettingsStyle.MUTED));
        }
    }

    private static boolean matches(String q, String... texts) {
        for (String t : texts) {
            if (t != null && t.toLowerCase(Locale.ROOT).contains(q)) {
                return true;
            }
        }
        return false;
    }

    private void clampScroll() {
        int max = Math.max(0, this.contentHeight - (this.listBottom - this.listTop));
        this.scroll = MathHelper.clamp(this.scroll, 0, max);
    }

    // --- drawing ----------------------------------------------------------------------------------------------

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        this.hoverLines = new ArrayList<String>();
        this.hoverFull = "";
        this.hoverColor = SettingsStyle.MUTED;

        // Title and search.
        Family.Member core = Family.get(BackportCore.MOD_ID);
        SettingsStyle.familyIcon(this.mc, core, 6, 5, 16, 1.0F);
        this.fontRenderer.drawStringWithShadow(I18n.format("backportcore.settings.title"), 26, 9, SettingsStyle.CORE);
        this.search.drawTextBox();
        if (this.search.getText().isEmpty() && !this.search.isFocused()) {
            this.fontRenderer.drawString(I18n.format("backportcore.settings.search"), this.search.x + 4, this.search.y + 4, SettingsStyle.DIM);
        }

        // Panels.
        Gui.drawRect(this.sideX, this.top, this.sideX + this.sideW, this.bottom, SettingsStyle.PANEL);
        Gui.drawRect(this.mainX, this.top, this.mainX + this.mainW, this.bottom, SettingsStyle.PANEL);
        drawSide(mouseX, mouseY);
        drawHeader();
        drawList(mouseX, mouseY, partialTicks);
        drawInfo();
        drawFooter();

        super.drawScreen(mouseX, mouseY, partialTicks);

        if (isShiftKeyDown() && !this.hoverFull.isEmpty()) {
            drawHoveringText(this.fontRenderer.listFormattedStringToWidth(this.hoverFull, Math.min(320, this.width - 40)), mouseX, mouseY);
        }
    }

    private int sideItemHeight() {
        int avail = this.bottom - this.top - 8;
        return MathHelper.clamp(avail / Math.max(1, this.side.size()), 12, 22);
    }

    private void drawSide(int mouseX, int mouseY) {
        int ih = sideItemHeight();
        int y = this.top + 4;
        for (String id : this.side) {
            Family.Member m = Family.get(id);
            boolean installed = BackportSettings.page(id) != null;
            boolean sel = id.equals(this.selected) && this.query.isEmpty();
            boolean hover = mouseX >= this.sideX && mouseX < this.sideX + this.sideW && mouseY >= y && mouseY < y + ih;
            if (sel) {
                Gui.drawRect(this.sideX + 2, y, this.sideX + this.sideW - 2, y + ih, SettingsStyle.SELECTED);
                Gui.drawRect(this.sideX + 2, y, this.sideX + 4, y + ih, 0xFF000000 | pageColor(id));
            } else if (hover) {
                Gui.drawRect(this.sideX + 2, y, this.sideX + this.sideW - 2, y + ih, SettingsStyle.ROW_HOVER);
            }
            int iconSize = ih >= 20 ? 16 : ih - 2;
            if (m != null) {
                SettingsStyle.familyIcon(this.mc, m, this.sideX + 6, y + (ih - iconSize) / 2, iconSize, installed ? 1.0F : 0.35F);
            } else if (LookFeelPage.ID.equals(id) && ih >= 18) {
                SettingsStyle.item(this.mc, SettingsStyle.icon("minecraft:item_frame"), this.sideX + 6, y + (ih - 16) / 2);
            } else if (BiomeWeightsPage.ID.equals(id) && ih >= 16) {
                SettingsStyle.item(this.mc, SettingsStyle.icon("minecraft:sapling"), this.sideX + 6, y + (ih - 16) / 2);
            }
            int tx = this.sideX + 8 + iconSize;
            int tw = this.sideX + this.sideW - 4 - tx;
            String name = SettingsClient.modName(id);
            if (ih >= 20) {
                this.fontRenderer.drawString(SettingsStyle.trim(this.fontRenderer, name, tw), tx, y + 2, installed ? SettingsStyle.TEXT : SettingsStyle.DIM);
                String newer = installed ? Updates.newer(id) : null;
                String sub = LookFeelPage.ID.equals(id) ? I18n.format("backportcore.settings.look.sub")
                        : BiomeWeightsPage.ID.equals(id) ? I18n.format("backportcore.settings.biomes.sub")
                        : newer != null ? I18n.format("backportcore.settings.update.short", newer)
                        : installed ? (m != null && !m.version.isEmpty() ? m.version + "  " : "") + modVersion(id)
                        : I18n.format("backportcore.settings.notInstalled");
                this.fontRenderer.drawString(SettingsStyle.trim(this.fontRenderer, sub, tw), tx, y + 11,
                        newer != null ? SettingsStyle.CHANGED : SettingsStyle.DIM);
            } else {
                this.fontRenderer.drawString(SettingsStyle.trim(this.fontRenderer, name, tw), tx, y + (ih - 8) / 2,
                        installed ? SettingsStyle.TEXT : SettingsStyle.DIM);
            }
            if (hover && !installed) {
                this.hoverLines.add(I18n.format("backportcore.settings.notInstalled"));
            }
            y += ih;
        }
    }

    static String modVersion(String modid) {
        ModContainer mc = Loader.instance().getIndexedModList().get(modid);
        return mc != null ? mc.getVersion() : "";
    }

    private void drawHeader() {
        if (!this.query.isEmpty()) {
            this.fontRenderer.drawString(I18n.format("backportcore.settings.searchTitle"), this.mainX + 8, this.top + 5, SettingsStyle.TEXT);
            this.fontRenderer.drawString(I18n.format("backportcore.settings.searchSub"), this.mainX + 8, this.top + 15, SettingsStyle.MUTED);
            Gui.drawRect(this.mainX, this.listTop - 1, this.mainX + this.mainW, this.listTop, SettingsStyle.LINE);
            return;
        }
        Family.Member m = Family.get(this.selected);
        int tx = this.mainX + 6;
        if (m != null) {
            SettingsStyle.familyIcon(this.mc, m, this.mainX + 4, this.top + 3, 20, page() != null ? 1.0F : 0.5F);
            tx = this.mainX + 28;
        }
        int nameW = (this.headerH == 26 ? this.chips[0].x - 4 : this.mainX + this.mainW - 4) - tx;
        this.fontRenderer.drawString(SettingsStyle.trim(this.fontRenderer, SettingsClient.modName(this.selected), nameW), tx, this.top + 4, SettingsStyle.TEXT);
        String sub = LookFeelPage.ID.equals(this.selected) ? I18n.format("backportcore.settings.look.sub")
                : BiomeWeightsPage.ID.equals(this.selected) ? I18n.format("backportcore.settings.biomes.sub")
                : (m != null && !m.version.isEmpty() ? m.version + "  " : "") + modVersion(this.selected);
        this.fontRenderer.drawString(SettingsStyle.trim(this.fontRenderer, sub, nameW), tx, this.top + 14, SettingsStyle.MUTED);
        Gui.drawRect(this.mainX, this.listTop - 1, this.mainX + this.mainW, this.listTop, 0xFF000000 | pageColor(this.selected));
    }

    private void drawList(int mouseX, int mouseY, float partialTicks) {
        if (this.query.isEmpty() && page() == null) {
            drawNotInstalled();
            return;
        }
        int x = this.mainX + 2;
        int w = this.mainW - 10;
        ScaledResolution sr = new ScaledResolution(this.mc);
        int f = sr.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(this.mainX * f, this.mc.displayHeight - this.listBottom * f, this.mainW * f, (this.listBottom - this.listTop) * f);
        boolean inList = mouseX >= this.mainX && mouseX < this.mainX + this.mainW && mouseY >= this.listTop && mouseY < this.listBottom;
        for (SettingsRow r : this.rows) {
            int ry = this.listTop + 2 + r.y - this.scroll;
            if (ry + r.h < this.listTop || ry > this.listBottom) {
                continue;
            }
            boolean hover = inList && mouseY >= ry && mouseY < ry + r.h && mouseX < x + w;
            if (hover) {
                r.hover(); // before drawing, so a control under the mouse (Reset) can say what it does instead
            }
            r.draw(x, ry, w, mouseX, mouseY, hover, partialTicks);
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);

        int view = this.listBottom - this.listTop;
        if (this.contentHeight > view) {
            int bx = this.mainX + this.mainW - 6;
            Gui.drawRect(bx, this.listTop, bx + 4, this.listBottom, 0x60000000);
            int th = Math.max(16, view * view / this.contentHeight);
            int ty = this.listTop + (view - th) * this.scroll / (this.contentHeight - view);
            Gui.drawRect(bx, ty, bx + 4, ty + th, 0xFF000000 | SettingsStyle.MUTED);
        }
    }

    private void drawNotInstalled() {
        Family.Member m = Family.get(this.selected);
        if (m == null) {
            return;
        }
        int cx = this.mainX + this.mainW / 2;
        SettingsStyle.familyIcon(this.mc, m, cx - 24, this.listTop + 10, 48, 1.0F);
        drawCenteredString(this.fontRenderer, I18n.format("backportcore.settings.notInstalled"), cx, this.listTop + 64, SettingsStyle.MUTED);
        List<String> about = this.fontRenderer.listFormattedStringToWidth(I18n.format(m.aboutKey()), this.mainW - 24);
        int y = this.listTop + 78;
        for (String line : about) {
            drawCenteredString(this.fontRenderer, line, cx, y, SettingsStyle.TEXT);
            y += 10;
        }
        this.getIt.y = Math.min(y + 6, this.listBottom - 22);
    }

    private void drawInfo() {
        Gui.drawRect(this.mainX, this.infoY - 2, this.mainX + this.mainW, this.infoY - 1, SettingsStyle.LINE);
        int y = this.infoY + 1;
        if (this.hoverLines.isEmpty() && (page() != null || !this.query.isEmpty())) {
            List<String> hint = this.fontRenderer.listFormattedStringToWidth(I18n.format("backportcore.settings.hint"), this.mainW - 12);
            for (int i = 0; i < Math.min(2, hint.size()); i++) {
                this.fontRenderer.drawString(hint.get(i), this.mainX + 6, y + i * 10, SettingsStyle.DIM);
            }
            return;
        }
        for (int i = 0; i < Math.min(2, this.hoverLines.size()); i++) {
            String line = this.hoverLines.get(i);
            if (i == 1 && this.hoverLines.size() > 2) {
                line = SettingsStyle.trim(this.fontRenderer, line + " ...",
                        this.mainW - 12 - this.fontRenderer.getStringWidth(I18n.format("backportcore.settings.shiftMore")))
                        + " " + I18n.format("backportcore.settings.shiftMore");
            }
            this.fontRenderer.drawString(line, this.mainX + 6, y, i == 0 ? this.hoverColor : SettingsStyle.MUTED);
            y += 10;
        }
    }

    private void drawFooter() {
        int n = SettingsClient.waitingForRestart();
        if (n > 0) {
            String text = I18n.format(n == 1 ? "backportcore.settings.restart.one" : "backportcore.settings.restart.many", n);
            int w = this.resetPage.x - this.sideX - 6;
            List<String> lines = this.fontRenderer.listFormattedStringToWidth(text, Math.max(40, w));
            int y = lines.size() > 1 ? this.height - 25 : this.height - 19;
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                this.fontRenderer.drawString(lines.get(i), this.sideX, y + i * 10, SettingsStyle.RESTART);
            }
        }
    }

    /** Sets what the info line shows: the first two lines of {@code text}, and the whole of it with Shift. */
    void info(String text, int color) {
        this.hoverFull = text;
        this.hoverColor = color;
        this.hoverLines = this.fontRenderer.listFormattedStringToWidth(text, this.mainW - 12);
    }

    // --- input ------------------------------------------------------------------------------------------------

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id == ID_DONE) {
            finish();
        } else if (button.id == ID_UNDO) {
            this.staged.clear();
            rebuild();
        } else if (button.id == ID_RESET_PAGE) {
            List<Entry> entries = new ArrayList<Entry>();
            // The Biome Weights page resets the tab shown, as the rows show it.
            if (this.query.isEmpty() && page() != null && biomeTabs() == null) {
                entries.addAll(page().entries);
            } else {
                for (SettingsRow r : this.rows) {
                    if (r instanceof EntryRow) {
                        entries.add(((EntryRow) r).e);
                    }
                }
            }
            for (Entry e : entries) {
                if (lockReason(e) == null && !e.isDefault(value(e))) {
                    stage(e, e.defaults());
                }
            }
            rebuild();
        } else if (button.id >= ID_VIEW && button.id < ID_VIEW + 3 && biomeTabs() != null) {
            this.biomeTab = biomeTabs().get(button.id - ID_VIEW);
            this.scroll = 0;
            rebuild();
        } else if (button.id >= ID_VIEW && button.id < ID_VIEW + 3) {
            this.view = View.values()[button.id - ID_VIEW];
            this.scroll = 0;
            rebuild();
        } else if (button.id == ID_GET) {
            Family.Member m = Family.get(this.selected);
            if (m != null) {
                MenuScreens.confirmLink(this, m.curseForgeUrl());
            }
        }
    }

    private void finish() {
        Map<Entry, String[]> changes = new LinkedHashMap<Entry, String[]>();
        for (Map.Entry<Entry, String[]> c : this.staged.entrySet()) {
            if (lockReason(c.getKey()) == null && c.getKey().check(c.getValue()) == null) {
                changes.put(c.getKey(), c.getValue());
            }
        }
        this.staged.clear();
        if (!changes.isEmpty()) {
            SettingsClient.apply(changes);
        }
        this.mc.displayGuiScreen(this.parent);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        this.search.mouseClicked(mouseX, mouseY, mouseButton);
        if (this.search.isFocused() && this.focused != null) {
            this.focused.field.setFocused(false);
            this.focused = null;
        }
        if (mouseButton != 0) {
            return;
        }
        // The side list.
        if (mouseX >= this.sideX && mouseX < this.sideX + this.sideW && mouseY >= this.top + 4) {
            int i = (mouseY - this.top - 4) / sideItemHeight();
            if (i >= 0 && i < this.side.size()) {
                this.selected = this.side.get(i);
                this.search.setText("");
                this.query = "";
                this.view = View.FEATURES;
                this.scroll = 0;
                rebuild();
                playClick();
            }
            return;
        }
        // The scroll bar.
        int bx = this.mainX + this.mainW - 6;
        if (mouseX >= bx && mouseX < bx + 6 && mouseY >= this.listTop && mouseY < this.listBottom
                && this.contentHeight > this.listBottom - this.listTop) {
            this.draggingBar = true;
            dragBar(mouseY);
            return;
        }
        if (mouseY < this.listTop || mouseY >= this.listBottom || mouseX < this.mainX || mouseX >= bx) {
            return;
        }
        FieldControl before = this.focused;
        this.focused = null;
        for (SettingsRow r : new ArrayList<SettingsRow>(this.rows)) {
            int ry = this.listTop + 2 + r.y - this.scroll;
            for (SettingsControl c : r.controls) {
                if (c instanceof FieldControl) {
                    FieldControl fc = (FieldControl) c;
                    fc.field.mouseClicked(mouseX, mouseY, mouseButton);
                    if (fc.field.isFocused()) {
                        this.focused = fc;
                        this.search.setFocused(false);
                    }
                }
            }
            if (mouseY >= ry && mouseY < ry + r.h) {
                if (r.click(mouseX, mouseY)) {
                    return;
                }
            }
        }
        if (before != null && before != this.focused) {
            before.field.setFocused(false);
        }
    }

    private void dragBar(int mouseY) {
        int view = this.listBottom - this.listTop;
        this.scroll = (mouseY - this.listTop) * (this.contentHeight - view) / Math.max(1, view);
        clampScroll();
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        if (this.draggingBar) {
            dragBar(mouseY);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        this.draggingBar = false;
        if (this.dragging != null) {
            this.dragging.button.mouseReleased(mouseX, mouseY);
            this.dragging = null;
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            this.scroll -= Integer.signum(wheel) * 22;
            clampScroll();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            finish();
            return;
        }
        if (this.search.isFocused()) {
            this.search.textboxKeyTyped(typedChar, keyCode);
            String q = this.search.getText().trim();
            if (!q.equals(this.query)) {
                this.query = q;
                this.scroll = 0;
                rebuild();
                this.search.setFocused(true);
            }
            return;
        }
        if (this.focused != null) {
            this.focused.key(typedChar, keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_F && isCtrlKeyDown()) {
            this.search.setFocused(true);
        }
    }

    @Override
    public void updateScreen() {
        this.search.updateCursorCounter();
        if (this.focused != null) {
            this.focused.field.updateCursorCounter();
        }
        // The server's silence becomes "this server does not share its settings".
        if (SettingsClient.remote() && SettingsClient.serverValues() == null && timedOut() && !this.rows.isEmpty()
                && this.rows.get(0) instanceof MessageRow && ((MessageRow) this.rows.get(0)).waiting) {
            rebuild();
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return true;
    }

    void playClick() {
        this.mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(
                SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /** Back from the list editor with a new value (null when cancelled). */
    void listEdited(Entry e, String[] value) {
        if (value != null) {
            stage(e, value);
        }
        this.mc.displayGuiScreen(this);
    }

    /** A text field's text follows a reset. */
    void rebuildFieldsOf(Entry e) {
        for (SettingsRow r : this.rows) {
            for (SettingsControl c : r.controls) {
                if (c instanceof FieldControl && c.e == e) {
                    ((FieldControl) c).field.setText(value(e)[0]);
                }
            }
        }
    }
}
