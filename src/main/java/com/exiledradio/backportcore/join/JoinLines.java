package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.datapack.registry.BannerPatterns;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.datapack.registry.PackTrims;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.smithing.ArmorTrims;

import com.google.gson.JsonObject;

import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;

import java.util.ArrayList;
import java.util.List;

/**
 * The tooltip lines that Core's client writes under an item's name and one without it does not: an armor trim, a
 * jukebox song, a pack's banner patterns. In the server's English words.
 *
 * @since 1.9.0
 */
@SuppressWarnings("deprecation")
final class JoinLines {

    private static final int[] COLORS = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55,
            0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

    private JoinLines() {
    }

    /** @return true when there may be lines (cheap: every stack sent is asked) */
    static boolean any(ClientView view, ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && (tag.hasKey(ArmorTrims.TAG, 10) && view.kind != ClientView.Kind.OLD_CORE || banner(tag) != null)
                || (tag != null || stack.getItem() instanceof ItemRecord) && song(stack);
    }

    /** @return a banner's patterns with one of a pack's, or null */
    private static NBTTagList banner(NBTTagCompound tag) {
        if (!tag.hasKey("BlockEntityTag", 10)) {
            return null;
        }
        NBTTagList patterns = tag.getCompoundTag("BlockEntityTag").getTagList("Patterns", 10);
        for (int i = 0; i < patterns.tagCount(); i++) {
            if (patterns.getCompoundTagAt(i).getString("Pattern").indexOf(':') > 0) {
                return patterns;
            }
        }
        return null;
    }

    static boolean song(ItemStack stack) {
        return JukeboxSongs.custom(stack) && JukeboxSongs.song(stack) != null && JukeboxSongs.song(stack).description != null;
    }

    static List<String> of(ClientView view, ItemStack stack) {
        List<String> out = new ArrayList<String>();
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        if (song(stack) && (tag.getInteger("HideFlags") & 32) == 0) {
            out.add(JoinItems.PLAIN + TextFormatting.GRAY + Texts.build(JukeboxSongs.song(stack).description).getUnformattedText());
        }
        ArmorTrims.Trim trim = view.kind == ClientView.Kind.OLD_CORE ? null : ArmorTrims.get(stack);
        if (trim != null && ArmorTrims.showsInTooltip(stack)) {
            String color = JoinItems.PLAIN + near(trim.material.color) + " ";
            out.add(JoinItems.PLAIN + TextFormatting.GRAY + I18n.translateToLocal("item.minecraft.smithing_template.upgrade"));
            out.add(color + PackTrims.name(PackTrims.PATTERNS, trim.pattern.id, trim.pattern.translationKey()));
            out.add(color + PackTrims.name(PackTrims.MATERIALS, trim.material.id, trim.material.translationKey()));
        }
        NBTTagList patterns = (tag.getInteger("HideFlags") & 32) == 0 ? banner(tag) : null;
        for (int i = 0; patterns != null && i < patterns.tagCount() && i < 6; i++) {
            String id = patterns.getCompoundTagAt(i).getString("Pattern");
            JsonObject json = id.indexOf(':') > 0 ? BannerPatterns.REGISTRY.get(id) : null;
            if (json != null) {
                EnumDyeColor dye = EnumDyeColor.byDyeDamage(patterns.getCompoundTagAt(i).getInteger("Color"));
                String key = json.has("translation_key") ? json.get("translation_key").getAsString() : "block.minecraft.banner." + id.replace(':', '.');
                String full = key + "." + (dye == EnumDyeColor.SILVER ? "light_gray" : dye.getName());
                // Its words are in a resource pack: the id says more than the key.
                out.add(JoinItems.PLAIN + TextFormatting.GRAY
                        + (I18n.canTranslate(full) ? I18n.translateToLocal(full) : words(dye.getName()) + " " + words(id.substring(id.indexOf(':') + 1))));
            }
        }
        return out;
    }

    private static String words(String id) {
        StringBuilder b = new StringBuilder();
        for (String w : id.split("[_/]")) {
            if (!w.isEmpty()) {
                b.append(b.length() == 0 ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
        }
        return b.toString();
    }

    /** A chat color for one of any kind: black would not show on a tooltip. */
    private static String near(int color) {
        int best = 7;
        int distance = Integer.MAX_VALUE;
        for (int i = 1; i < 16; i++) {
            int r = (COLORS[i] >> 16 & 255) - (color >> 16 & 255);
            int g = (COLORS[i] >> 8 & 255) - (color >> 8 & 255);
            int b = (COLORS[i] & 255) - (color & 255);
            if (r * r + g * g + b * b < distance) {
                distance = r * r + g * g + b * b;
                best = i;
            }
        }
        return "§" + Integer.toHexString(best);
    }
}
