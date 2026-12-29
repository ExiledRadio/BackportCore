package com.exiledradio.backportcore.mcfunction.client;

import com.exiledradio.backportcore.mcfunction.ScoreSync;
import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.scoreboard.IScoreCriteria;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Patch P165's hooks: the sidebar, the tab list and the score below a player's name draw today's number formats
 * ({@code blank}, {@code fixed}, {@code styled}) and score display names, as the server sent them ({@link ScoreSync}).
 * An objective with neither is left to 1.12.2 (and whatever else draws it).
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public final class ScoreDraw {

    private ScoreDraw() {
    }

    @Nullable
    private static NBTTagCompound extras(ScoreObjective o) {
        NBTTagCompound all = ScoreSync.client();
        if (!all.hasKey(o.getName(), 10)) {
            return null;
        }
        NBTTagCompound e = all.getCompoundTag(o.getName());
        return e.hasKey("number_format") || !e.getCompoundTag("scores").isEmpty() ? e : null;
    }

    @Nullable
    private static String format(NBTTagCompound e, String holder) {
        NBTTagCompound h = e.getCompoundTag("scores").getCompoundTag(holder);
        if (h.hasKey("number_format")) {
            return h.getString("number_format");
        }
        return e.hasKey("number_format") ? e.getString("number_format") : null;
    }

    /** A score as a format draws it; {@code style} is 1.12.2's own color for it there. */
    static String number(@Nullable String format, int points, TextFormatting style) {
        if (format == null) {
            return style + "" + points;
        }
        if (format.equals("blank")) {
            return "";
        }
        if (format.startsWith("fixed ")) {
            return text(format.substring(6));
        }
        if (format.startsWith("styled ")) {
            return codes(format.substring(7)) + points;
        }
        return style + "" + points;
    }

    private static String text(String json) {
        try {
            ITextComponent c = ITextComponent.Serializer.jsonToComponent(json);
            return c == null ? "" : c.getFormattedText();
        } catch (RuntimeException e) {
            return json;
        }
    }

    /** A style object as 1.12.2's formatting codes. */
    private static String codes(String json) {
        StringBuilder out = new StringBuilder();
        try {
            JsonElement el = new JsonParser().parse(json);
            if (!el.isJsonObject()) {
                return "";
            }
            JsonObject s = el.getAsJsonObject();
            if (s.has("color")) {
                TextFormatting color = TextFormatting.getValueByName(s.get("color").getAsString().toLowerCase(Locale.ROOT));
                if (color != null && color.isColor()) {
                    out.append(color);
                }
            }
            String[][] flags = {{"bold", "l"}, {"italic", "o"}, {"underlined", "n"}, {"strikethrough", "m"}, {"obfuscated", "k"}};
            for (String[] f : flags) {
                if (s.has(f[0]) && s.get(f[0]).getAsBoolean()) {
                    out.append('§').append(f[1]);
                }
            }
        } catch (RuntimeException ignored) {
            // a style the client cannot read draws the number plainly
        }
        return out.toString();
    }

    @Nullable
    private static String displayName(NBTTagCompound e, String holder) {
        NBTTagCompound h = e.getCompoundTag("scores").getCompoundTag(holder);
        return h.hasKey("name") ? text(h.getString("name")) : null;
    }

    // ---- the sidebar (GuiIngame.renderScoreboard)

    /** @return true when it drew the sidebar itself */
    public static boolean sidebar(GuiIngame gui, ScoreObjective objective, ScaledResolution res) {
        NBTTagCompound e = extras(objective);
        if (e == null) {
            return emptySidebar(gui, objective, res);
        }
        FontRenderer font = gui.getFontRenderer();
        Scoreboard board = objective.getScoreboard();
        Collection<Score> sorted = board.getSortedScores(objective);
        List<Score> list = Lists.newArrayList(Iterables.filter(sorted, s -> s.getPlayerName() != null && !s.getPlayerName().startsWith("#")));
        Collection<Score> shown = list.size() > 15 ? Lists.newArrayList(Iterables.skip(list, sorted.size() - 15)) : list;
        if (shown.isEmpty()) {
            return emptySidebar(gui, objective, res);
        }
        int width = font.getStringWidth(objective.getDisplayName());
        for (Score score : shown) {
            width = Math.max(width, font.getStringWidth(name(board, e, score) + ": "
                    + number(format(e, score.getPlayerName()), score.getScorePoints(), TextFormatting.RED)));
        }
        int rows = shown.size() * font.FONT_HEIGHT;
        int bottom = res.getScaledHeight() / 2 + rows / 3;
        int left = res.getScaledWidth() - width - 3;
        int j = 0;
        for (Score score : shown) {
            ++j;
            String n = name(board, e, score);
            String v = number(format(e, score.getPlayerName()), score.getScorePoints(), TextFormatting.RED);
            int y = bottom - j * font.FONT_HEIGHT;
            int right = res.getScaledWidth() - 3 + 2;
            Gui.drawRect(left - 2, y, right, y + font.FONT_HEIGHT, 1342177280);
            font.drawString(n, left, y, 553648127);
            font.drawString(v, right - font.getStringWidth(v), y, 553648127);
            if (j == shown.size()) {
                String title = objective.getDisplayName();
                Gui.drawRect(left - 2, y - font.FONT_HEIGHT - 1, right, y - 1, 1610612736);
                Gui.drawRect(left - 2, y - 1, right, y, 1342177280);
                font.drawString(title, left + width / 2 - font.getStringWidth(title) / 2, y - font.FONT_HEIGHT, 553648127);
            }
        }
        return true;
    }

    /**
     * 1.20.3 draws an objective's title with no scores under it; 1.12.2 draws the title with its first line only, so
     * an objective just put there did not show.
     *
     * @return true when it drew the title (the objective has nothing to list)
     */
    private static boolean emptySidebar(GuiIngame gui, ScoreObjective objective, ScaledResolution res) {
        for (Score s : objective.getScoreboard().getSortedScores(objective)) {
            if (s.getPlayerName() != null && !s.getPlayerName().startsWith("#")) {
                return false;
            }
        }
        FontRenderer font = gui.getFontRenderer();
        String title = objective.getDisplayName();
        int width = font.getStringWidth(title);
        int y = res.getScaledHeight() / 2;
        int left = res.getScaledWidth() - width - 3;
        Gui.drawRect(left - 2, y - font.FONT_HEIGHT - 1, res.getScaledWidth() - 1, y - 1, 1610612736);
        Gui.drawRect(left - 2, y - 1, res.getScaledWidth() - 1, y, 1342177280);
        font.drawString(title, left, y - font.FONT_HEIGHT, 553648127);
        return true;
    }

    private static String name(Scoreboard board, NBTTagCompound e, Score score) {
        String shown = displayName(e, score.getPlayerName());
        if (shown != null) {
            return shown;
        }
        ScorePlayerTeam team = board.getPlayersTeam(score.getPlayerName());
        return ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
    }

    // ---- the tab list (GuiPlayerTabOverlay.drawScoreboardValues)

    /** @return true when it drew the score itself */
    public static boolean tab(GuiPlayerTabOverlay overlay, ScoreObjective objective, int y, String name, int minX, int maxX, NetworkPlayerInfo info) {
        if (objective.getRenderType() == IScoreCriteria.EnumRenderType.HEARTS) {
            return false;
        }
        NBTTagCompound e = extras(objective);
        if (e == null) {
            return false;
        }
        int points = objective.getScoreboard().getOrCreateScore(name, objective).getScorePoints();
        String v = number(format(e, name), points, TextFormatting.YELLOW);
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        font.drawStringWithShadow(v, (float) (maxX - font.getStringWidth(v)), (float) y, 16777215);
        return true;
    }

    // ---- below the name (RenderPlayer.renderEntityName)

    private static Method label;

    /** In place of the label call for the below-name score: the same label with the score's number format. */
    public static void belowName(Render<?> render, Entity entity, String text, double x, double y, double z, int distance) {
        Scoreboard board = entity.world.getScoreboard();
        ScoreObjective objective = board.getObjectiveInDisplaySlot(2);
        if (objective != null) {
            NBTTagCompound e = extras(objective);
            if (e != null) {
                Score score = board.getOrCreateScore(entity.getName(), objective);
                String v = number(format(e, entity.getName()), score.getScorePoints(), TextFormatting.RESET);
                text = (v.startsWith(TextFormatting.RESET.toString()) ? v.substring(2) : v) + TextFormatting.RESET + " " + objective.getDisplayName();
            }
        }
        try {
            if (label == null) {
                for (Method m : Render.class.getDeclaredMethods()) {
                    if ((m.getName().equals("renderLivingLabel") || m.getName().equals("func_147906_a")) && m.getParameterCount() == 6) {
                        m.setAccessible(true);
                        label = m;
                    }
                }
            }
            label.invoke(render, entity, text, x, y, z, distance);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // the label is cosmetic
        }
    }
}
