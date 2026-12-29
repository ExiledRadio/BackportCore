package com.exiledradio.backportcore.settings.client;

import java.util.ArrayList;
import java.util.List;

import com.exiledradio.backportcore.presentation.client.MenuScreens;
import com.exiledradio.backportcore.settings.BiomeWeightsPage;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.settings.LookFeelPage;
import com.exiledradio.backportcore.settings.SettingsModel.Entry;
import com.exiledradio.backportcore.settings.SettingsModel.Group;
import com.exiledradio.backportcore.settings.SettingsModel;
import com.exiledradio.backportcore.settings.Updates;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** A row of the {@link SettingsScreen}'s list: a feature, a setting, or a line of text. Nested here is one class for each kind. */
@SideOnly(Side.CLIENT)
abstract class SettingsRow {

    final SettingsScreen screen;
    final FontRenderer font;
    /** The row's place in the list, from the list's top, and its height. */
    int y;
    int h;
    final List<SettingsControl> controls = new ArrayList<SettingsControl>();

    SettingsRow(SettingsScreen screen) {
        this.screen = screen;
        this.font = screen.font();
    }

    abstract void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks);

    /** @return whether the click was used */
    boolean click(int mouseX, int mouseY) {
        for (SettingsControl c : this.controls) {
            if (c.visible && c.inside(mouseX, mouseY)) {
                c.click(mouseX, mouseY);
                return true;
            }
        }
        return false;
    }

    /** The mouse is over the row: it says what the info line shows. */
    void hover() {
    }

    /** Places the controls at the row's right edge; @return the x where they start */
    int placeControls(int x, int y, int w, int rowH, int mouseX, int mouseY, float partialTicks) {
        int cx = x + w - 2;
        for (SettingsControl c : this.controls) {
            if (!c.visible) {
                continue;
            }
            cx -= c.w;
            c.x = cx;
            c.y = y + (rowH - 20) / 2;
            c.draw(mouseX, mouseY, partialTicks);
            cx -= 2;
        }
        return cx;
    }

    /** Draws a setting's badges after its name, as many as fit before {@code limit}; @return the x after the last. */
    final int badges(Entry e, int x, int y, int limit) {
        List<String> texts = new ArrayList<String>();
        List<Integer> colors = new ArrayList<Integer>();
        if (e.restart) {
            texts.add(I18n.format("backportcore.settings.badge.restart"));
            colors.add(SettingsStyle.RESTART);
        }
        if (e.worldRestart) {
            texts.add(I18n.format("backportcore.settings.badge.rejoin"));
            colors.add(SettingsStyle.RESTART);
        }
        if (e.newChunks) {
            texts.add(I18n.format("backportcore.settings.badge.newChunks"));
            colors.add(SettingsStyle.CHUNKS);
        }
        String versions = LookFeelPage.versions(e);
        if (versions != null) {
            texts.add(versions);
            colors.add(SettingsStyle.CORE);
        }
        if (e.side == SettingsModel.Side.CLIENT) {
            texts.add(I18n.format("backportcore.settings.badge.client"));
            colors.add(SettingsStyle.CLIENT);
        } else {
            texts.add(I18n.format("backportcore.settings.badge.server"));
            colors.add(SettingsStyle.SERVER);
        }
        int bx = x;
        for (int i = 0; i < texts.size(); i++) {
            int bw = SettingsStyle.badgeWidth(this.font, texts.get(i));
            if (bx + bw > limit) {
                break;
            }
            SettingsStyle.badge(this.font, texts.get(i), bx, y - 1, colors.get(i));
            bx += bw + 3;
        }
        return bx;
    }

    /** The info line for a setting. */
    final void infoFor(Entry e, String description) {
        String why = this.screen.lockReason(e);
        StringBuilder b = new StringBuilder();
        if (why != null) {
            b.append(I18n.format(why)).append(' ');
        } else if (this.screen.offByMaster(e)) {
            b.append(I18n.format("backportcore.settings.look.offByMaster")).append(' ');
        }
        b.append(description.replace('\n', ' ').trim());
        String changedIn = LookFeelPage.versionList(e);
        if (!changedIn.isEmpty()) {
            b.append(' ').append(I18n.format("backportcore.settings.look.changedIn", changedIn));
        }
        if (e.type != SettingsModel.Type.LIST) {
            b.append(' ').append(I18n.format("backportcore.settings.default", SettingsStyle.value(e, e.defaults())));
            if (e.vanilla != null) {
                b.append(' ').append(I18n.format("backportcore.settings.vanilla",
                        e.type == SettingsModel.Type.ENUM ? SettingsStyle.enumValue(e, e.vanilla) : e.vanilla));
            }
        }
        if (this.screen.staged.containsKey(e) && e.waitsForRestart(this.screen.value(e))) {
            b.append(' ').append(I18n.format(this.screen.serverControlled(e)
                    ? "backportcore.settings.afterServerRestart" : "backportcore.settings.afterRestart"));
        }
        this.screen.info(b.toString(), why != null ? SettingsStyle.RESTART : SettingsStyle.TEXT);
    }

    /** A newer release of a family mod: click to open its CurseForge page. */
    static final class UpdateRow extends SettingsRow {
        final Family.Member member;
        final String text;

        UpdateRow(SettingsScreen screen, Family.Member member) {
            super(screen);
            this.member = member;
            this.h = 16;
            String newer = Updates.newer(member.modid);
            this.text = I18n.format("backportcore.settings.update.row", SettingsClient.modName(member.modid), newer, SettingsScreen.modVersion(member.modid));
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            String t = SettingsStyle.trim(this.font, this.text, w - 12);
            this.font.drawString(hover ? "§n" + t : t, x + 6, y + 4, SettingsStyle.CHANGED);
        }

        @Override
        void hover() {
            this.screen.hoverLines.add(I18n.format("backportcore.settings.getIt"));
        }

        @Override
        boolean click(int mouseX, int mouseY) {
            MenuScreens.confirmLink(this.screen, this.member.curseForgeUrl());
            return true;
        }
    }

    /** A line of text: a note, a heading or what the server said. */
    static final class MessageRow extends SettingsRow {
        final String text;
        final int color;
        final boolean waiting;

        MessageRow(SettingsScreen screen, String text, int color) {
            super(screen);
            this.text = text;
            this.color = color;
            this.h = 16;
            this.waiting = text.equals(I18n.format("backportcore.settings.server.waiting"));
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            this.font.drawString(SettingsStyle.trim(this.font, this.text, w - 12), x + 6, y + 4, this.color);
        }

        /** A note too long for its row (the Biome Weights note at a large GUI scale) reads whole on the info line. */
        @Override
        void hover() {
            this.screen.info(this.text, this.color);
        }
    }

    /** A feature: its on/off switch, and its settings under it. */
    static final class GroupRow extends SettingsRow {
        final Group g;
        final String crumb;

        GroupRow(SettingsScreen screen, Group g, String crumb) {
            super(screen);
            this.g = g;
            this.crumb = crumb;
            this.h = 24;
            if (g.toggle != null) {
                this.controls.add(SettingsControl.of(screen, g.toggle));
                this.controls.add(new SettingsControl.ResetControl(screen, g.toggle));
            }
        }

        private boolean openable() {
            return !this.g.entries.isEmpty() && this.crumb == null && this.screen.view == SettingsScreen.View.FEATURES && !alwaysOpen();
        }

        private boolean alwaysOpen() {
            return BiomeWeightsPage.ID.equals(this.g.page.modid);
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            Gui.drawRect(x, y + 1, x + w, y + this.h - 1, hover ? SettingsStyle.ROW_HOVER : SettingsStyle.ROW);
            int left = placeControls(x, y, w, this.h, mouseX, mouseY, partialTicks);
            if (openable()) {
                boolean open = this.screen.expanded.contains(this.g);
                this.font.drawString(open ? "▾" : "▸", x + 3, y + 8, SettingsStyle.MUTED);
            } else if (!this.g.entries.isEmpty() && this.screen.view == SettingsScreen.View.ALL) {
                this.font.drawString("▾", x + 3, y + 8, SettingsStyle.DIM);
            }
            ItemStack icon = SettingsStyle.icon(this.g.icon);
            if (icon != null) {
                SettingsStyle.item(this.screen.mc, icon, x + 12, y + 4);
            } else {
                SettingsStyle.swatch(x + 12, y + 4, this.screen.pageColor(this.g.page.modid));
            }
            int tx = x + 32;
            String name = SettingsStyle.name(this.g);
            boolean dirty = false;
            for (Entry e : this.g.all()) {
                dirty |= this.screen.staged.containsKey(e);
            }
            if (this.crumb != null) {
                this.font.drawString(SettingsStyle.trim(this.font, this.crumb, left - tx - 4), tx, y + 2, SettingsStyle.DIM);
                drawName(name, dirty, tx, y + 12, left);
                return;
            }
            drawName(name, dirty, tx, y + 3, left);
            String desc = SettingsStyle.shortLine(this.g);
            if (this.g.entries.isEmpty() || this.screen.view == SettingsScreen.View.ALL || alwaysOpen() || this.screen.expanded.contains(this.g)) {
                this.font.drawString(SettingsStyle.trim(this.font, desc, left - tx - 4), tx, y + 13, SettingsStyle.MUTED);
            } else {
                String more = this.g.entries.size() == 1 ? I18n.format("backportcore.settings.more.one")
                        : I18n.format("backportcore.settings.more", this.g.entries.size());
                int mw = this.font.getStringWidth(more);
                this.font.drawString(SettingsStyle.trim(this.font, desc, left - tx - 10 - mw), tx, y + 13, SettingsStyle.MUTED);
                this.font.drawString(more, left - 4 - mw, y + 13, SettingsStyle.DIM);
            }
        }

        private void drawName(String name, boolean dirty, int tx, int ty, int left) {
            String shown = SettingsStyle.trim(this.font, name, left - tx - 8);
            this.font.drawString(shown, tx, ty, SettingsStyle.TEXT);
            int end = tx + this.font.getStringWidth(shown);
            if (dirty) {
                this.font.drawString("*", end + 1, ty, SettingsStyle.CHANGED);
                end += 6;
            }
            if (this.g.toggle != null) {
                badges(this.g.toggle, end + 4, ty, left - 4);
            }
        }

        @Override
        boolean click(int mouseX, int mouseY) {
            if (super.click(mouseX, mouseY)) {
                return true;
            }
            if (openable()) {
                if (!this.screen.expanded.remove(this.g)) {
                    this.screen.expanded.add(this.g);
                }
                this.screen.rebuild();
                this.screen.playClick();
                return true;
            }
            return false;
        }

        @Override
        void hover() {
            if (this.g.toggle != null) {
                String own = SettingsStyle.description(this.g.toggle);
                infoFor(this.g.toggle, this.g.toggle.name.equals("enabled") || own.isEmpty() ? SettingsStyle.description(this.g) : own);
            } else {
                this.screen.info(SettingsStyle.description(this.g), SettingsStyle.TEXT);
            }
        }
    }

    /** One setting. */
    static final class EntryRow extends SettingsRow {
        final Entry e;
        final int indent;
        final String crumb;

        EntryRow(SettingsScreen screen, Entry e, int indent, String crumb) {
            super(screen);
            this.e = e;
            this.indent = indent;
            this.crumb = crumb;
            this.h = crumb != null ? 24 : 22;
            this.controls.add(SettingsControl.of(screen, e));
            this.controls.add(new SettingsControl.ResetControl(screen, e));
        }

        @Override
        void draw(int x, int y, int w, int mouseX, int mouseY, boolean hover, float partialTicks) {
            if (hover) {
                Gui.drawRect(x + this.indent, y + 1, x + w, y + this.h - 1, SettingsStyle.ROW_HOVER);
            }
            if (this.indent > 0) {
                Gui.drawRect(x + 8, y, x + 9, y + this.h, SettingsStyle.LINE);
            }
            int left = placeControls(x, y, w, this.h, mouseX, mouseY, partialTicks);
            int tx = x + 6 + this.indent;
            String name = SettingsStyle.name(this.e);
            int nameY = y + 2;
            if (this.crumb != null) {
                this.font.drawString(SettingsStyle.trim(this.font, this.crumb, left - tx - 4), tx, y + 2, SettingsStyle.DIM);
                nameY = y + 12;
            }
            String shown = SettingsStyle.trim(this.font, name, left - tx - 8);
            boolean locked = this.screen.lockReason(this.e) != null || this.screen.offByMaster(this.e);
            this.font.drawString(shown, tx, nameY, locked ? SettingsStyle.MUTED : SettingsStyle.TEXT);
            int end = tx + this.font.getStringWidth(shown);
            if (this.screen.staged.containsKey(this.e)) {
                this.font.drawString("*", end + 1, nameY, SettingsStyle.CHANGED);
                end += 6;
            }
            badges(this.e, end + 4, nameY, left - 4);
            if (this.crumb == null) {
                String desc = SettingsStyle.shortLine(this.e);
                this.font.drawString(SettingsStyle.trim(this.font, desc, left - tx - 4), tx, y + 12, SettingsStyle.MUTED);
            }
        }

        @Override
        void hover() {
            infoFor(this.e, SettingsStyle.description(this.e));
        }
    }
}
