package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.event.HoverEvent;
import net.minecraft.util.text.translation.I18n;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Texts for a client without Core: a translation key its language files lack (today's names, Core's own, a pack
 * enchantment's) goes out as the server's English words; every other key stays, in the player's own language.
 *
 * @since 1.9.0
 */
@SuppressWarnings("deprecation")
final class JoinText {

    private static Set<String> vanilla;
    private static Set<String> own;

    private JoinText() {
    }

    /** @return the keys of 1.12.2's own English file */
    private static synchronized Set<String> vanilla() {
        if (vanilla == null) {
            vanilla = keys("minecraft");
        }
        return vanilla;
    }

    /** @return the keys of Core's own English file, many of them today's and without Core's name in them */
    private static synchronized Set<String> own() {
        if (own == null) {
            own = keys(BackportCore.MOD_ID);
        }
        return own;
    }

    private static Set<String> keys(String domain) {
        Set<String> out = new HashSet<String>();
        try (InputStream in = MinecraftServer.class.getResourceAsStream("/assets/" + domain + "/lang/en_us.lang")) {
            if (in != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = r.readLine()) != null) {
                    int eq = line.indexOf('=');
                    if (eq > 0 && line.charAt(0) != '#') {
                        out.add(line.substring(0, eq));
                    }
                }
            }
        } catch (IOException e) {
            BackportCore.LOGGER.warn("Could not read the language file of {}: {}", domain, e.toString());
        }
        return out;
    }

    /** @return true for a key the client may lack and this server has words for */
    static boolean lacks(ClientView view, String key) {
        if (view.kind == ClientView.Kind.OLD_CORE || vanilla().isEmpty() || vanilla().contains(key) || !I18n.canTranslate(key)) {
            return false;
        }
        // With Forge, a key of a mod the client may well have keeps its own words there.
        return view.kind == ClientView.Kind.VANILLA || key.contains(BackportCore.MOD_ID) || key.contains(".minecraft.") || names(view, key)
                || view.absent.contains(BackportCore.MOD_ID) && own().contains(key);
    }

    private static boolean names(ClientView view, String key) {
        for (String mod : view.absent) {
            if (key.contains(mod)) {
                return true;
            }
        }
        return false;
    }

    /** @return the text to send; {@code text} itself when the client can show all of it */
    static ITextComponent out(ClientView view, ITextComponent text) {
        return changes(view, text, 0) ? rebuild(view, text, 0) : text;
    }

    private static boolean changes(ClientView view, ITextComponent text, int depth) {
        if (depth > 64) {
            return false;
        }
        if (text instanceof TextComponentTranslation) {
            TextComponentTranslation t = (TextComponentTranslation) text;
            if (lacks(view, t.getKey())) {
                return true;
            }
            for (Object arg : t.getFormatArgs()) {
                if (arg instanceof ITextComponent && changes(view, (ITextComponent) arg, depth + 1)) {
                    return true;
                }
            }
        }
        HoverEvent hover = text.getStyle().getHoverEvent();
        if (hover != null && hover.getValue() != null && (hover.getAction() == HoverEvent.Action.SHOW_ITEM || hover.getAction() == HoverEvent.Action.SHOW_TEXT
                && changes(view, hover.getValue(), depth + 1))) {
            return true;
        }
        for (ITextComponent s : text.getSiblings()) {
            if (changes(view, s, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static ITextComponent rebuild(ClientView view, ITextComponent text, int depth) {
        if (depth > 64) {
            return text.createCopy();
        }
        ITextComponent out;
        if (text instanceof TextComponentTranslation) {
            TextComponentTranslation t = (TextComponentTranslation) text;
            Object[] args = t.getFormatArgs().clone();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof ITextComponent) {
                    args[i] = rebuild(view, (ITextComponent) args[i], depth + 1);
                }
            }
            TextComponentTranslation same = new TextComponentTranslation(t.getKey(), args);
            if (lacks(view, t.getKey())) {
                out = new TextComponentString("");
                // The key's words here, with its arguments (each with its own color and hover) where they go.
                for (ITextComponent part : same) {
                    ITextComponent word = new TextComponentString(part.getUnformattedComponentText());
                    word.setStyle(part.getStyle().createDeepCopy());
                    out.appendSibling(word);
                }
            } else {
                out = same;
            }
        } else {
            out = text.createCopy();
            out.getSiblings().clear();
        }
        out.setStyle(style(view, text.getStyle(), depth));
        for (ITextComponent s : text.getSiblings()) {
            out.appendSibling(rebuild(view, s, depth + 1));
        }
        return out;
    }

    private static Style style(ClientView view, Style from, int depth) {
        Style out = from.createShallowCopy();
        HoverEvent hover = out.getHoverEvent();
        if (hover == null || hover.getValue() == null) {
            return out;
        }
        if (hover.getAction() == HoverEvent.Action.SHOW_TEXT) {
            out.setHoverEvent(new HoverEvent(hover.getAction(), rebuild(view, hover.getValue(), depth + 1)));
        } else if (hover.getAction() == HoverEvent.Action.SHOW_ITEM) {
            try {
                NBTTagCompound tag = JsonToNBT.getTagFromJson(hover.getValue().getUnformattedText());
                ItemStack stack = new ItemStack(tag);
                ItemStack shown = JoinItems.out(view, stack);
                if (shown != stack) {
                    NBTTagCompound sent = shown.writeToNBT(new NBTTagCompound());
                    // A tooltip never comes back.
                    sent.getCompoundTag("tag").removeTag(JoinItems.REAL);
                    out.setHoverEvent(new HoverEvent(hover.getAction(), new TextComponentString(sent.toString())));
                }
            } catch (NBTException | RuntimeException e) {
                return out;
            }
        }
        return out;
    }
}
