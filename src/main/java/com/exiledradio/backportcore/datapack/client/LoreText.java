package com.exiledradio.backportcore.datapack.client;

import java.util.List;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A lore line that is a translation key alone, as data packs' items have them, in the player's language. 1.12.2 shows lore
 * as it is written.
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public final class LoreText {

    private static final String BEFORE = "§5§o";

    private LoreText() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack s = event.getItemStack();
        NBTTagCompound display = s.hasTagCompound() ? s.getSubCompound("display") : null;
        if (display == null || !display.hasKey("Lore", Constants.NBT.TAG_LIST)) {
            return;
        }
        NBTTagList lore = display.getTagList("Lore", Constants.NBT.TAG_STRING);
        List<String> lines = event.getToolTip();
        for (int i = 0; i < lore.tagCount(); i++) {
            String line = lore.getStringTagAt(i);
            int at = 0;
            while (at + 1 < line.length() && line.charAt(at) == '§') {
                at += 2;
            }
            String key = line.substring(at);
            if (key.indexOf('.') > 0 && key.indexOf(' ') < 0 && I18n.hasKey(key)) {
                int in = lines.indexOf(BEFORE + line);
                if (in >= 0) {
                    lines.set(in, BEFORE + line.substring(0, at) + I18n.format(key));
                }
            }
        }
    }
}
