package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/** What a tooltip leaves out: 1.12.2's {@code HideFlags}, a bit for each part. */
final class TooltipComponents {

    static final String HIDE_FLAGS = "HideFlags";
    /** 1.12.2's HideFlags bits. */
    static final int HIDE_ENCHANTMENTS = 1;
    static final int HIDE_MODIFIERS = 2;
    static final int HIDE_UNBREAKABLE = 4;
    static final int HIDE_CAN_DESTROY = 8;
    static final int HIDE_CAN_PLACE = 16;
    static final int HIDE_OTHER = 32;
    /** Every bit 1.12.2 knows: the whole tooltip but the name. */
    static final int HIDE_ALL = 63;
    /** 1.16's dye bit and 1.20's upgrade (trim) bit: 1.12.2 keeps them; the family's trims read 128. */
    static final int HIDE_DYE = 64;
    static final int HIDE_UPGRADES = ArmorTrims.HIDE_UPGRADES;

    private TooltipComponents() {
    }

    /** 1.20.5-1.21.4: hides what the item itself adds, not the common parts. */
    static final class HideAdditional implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            Components.tag(s).setInteger(HIDE_FLAGS, s.getTagCompound().getInteger(HIDE_FLAGS) | HIDE_OTHER);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            clearHide(s, HIDE_OTHER);
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            // Today's shape is tooltip_display's.
            return null;
        }
    }

    /** 1.20.5-1.21.4: hides the whole tooltip. */
    static final class HideAll implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            Components.tag(s).setInteger(HIDE_FLAGS, s.getTagCompound().getInteger(HIDE_FLAGS) | HIDE_ALL);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            clearHide(s, HIDE_ALL);
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            return null;
        }
    }

    static final class TooltipDisplay implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonObject o = v.getAsJsonObject();
            int flags = Components.tag(s).getInteger(HIDE_FLAGS);
            if (o.has("hide_tooltip") && o.get("hide_tooltip").getAsBoolean()) {
                flags |= HIDE_ALL;
            }
            for (JsonElement c : ComponentValues.array(o.get("hidden_components"))) {
                flags |= bit(Components.full(c.getAsString()));
            }
            if (flags != 0) {
                s.getTagCompound().setInteger(HIDE_FLAGS, flags);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, HIDE_FLAGS);
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            int flags = s.hasTagCompound() ? s.getTagCompound().getInteger(HIDE_FLAGS) : 0;
            if (flags == 0) {
                return null;
            }
            JsonObject o = new JsonObject();
            if ((flags & HIDE_ALL) == HIDE_ALL) {
                o.addProperty("hide_tooltip", true);
                return o;
            }
            JsonArray hidden = new JsonArray();
            String[] names = {"minecraft:enchantments", "minecraft:attribute_modifiers", "minecraft:unbreakable",
                    "minecraft:can_break", "minecraft:can_place_on", null, "minecraft:dyed_color", "minecraft:trim"};
            for (int i = 0; i < names.length; i++) {
                if ((flags & 1 << i) == 0) {
                    continue;
                }
                if (names[i] != null) {
                    hidden.add(names[i]);
                } else {
                    for (String other : otherHidden(s)) {
                        hidden.add(other);
                    }
                }
            }
            if (hidden.size() == 0) {
                return null;
            }
            o.add("hidden_components", hidden);
            return o;
        }
    }

    /** @return 1.12.2's HideFlags bit that hides today's component, 0 for none */
    static int bit(String component) {
        switch (component) {
            case "minecraft:enchantments":
                return HIDE_ENCHANTMENTS;
            case "minecraft:attribute_modifiers":
                return HIDE_MODIFIERS;
            case "minecraft:unbreakable":
                return HIDE_UNBREAKABLE;
            case "minecraft:can_break":
                return HIDE_CAN_DESTROY;
            case "minecraft:can_place_on":
                return HIDE_CAN_PLACE;
            case "minecraft:dyed_color":
                return HIDE_DYE;
            case "minecraft:trim":
                return HIDE_UPGRADES;
            case "minecraft:stored_enchantments":
            case "minecraft:potion_contents":
            case "minecraft:written_book_content":
            case "minecraft:fireworks":
            case "minecraft:firework_explosion":
            case "minecraft:banner_patterns":
            case "minecraft:pot_decorations":
            case "minecraft:container":
            case "minecraft:bundle_contents":
            case "minecraft:instrument":
            case "minecraft:jukebox_playable":
            case "minecraft:suspicious_stew_effects":
            case "minecraft:map_id":
                return HIDE_OTHER;
            default:
                return 0;
        }
    }

    /** @return the components 1.12.2's "other" bit (32) hides on this stack */
    private static List<String> otherHidden(ItemStack s) {
        List<String> out = new ArrayList<String>();
        NBTTagCompound tag = s.getTagCompound();
        if (tag.hasKey("StoredEnchantments")) {
            out.add("minecraft:stored_enchantments");
        }
        if (tag.hasKey("Potion") || tag.hasKey("CustomPotionEffects")) {
            out.add("minecraft:potion_contents");
        }
        if (tag.hasKey("title")) {
            out.add("minecraft:written_book_content");
        }
        if (tag.hasKey("Fireworks")) {
            out.add("minecraft:fireworks");
        }
        if (tag.hasKey("Explosion")) {
            out.add("minecraft:firework_explosion");
        }
        NBTTagCompound be = tag.getCompoundTag(StandardComponents.BLOCK_ENTITY_TAG);
        if (be.hasKey("Patterns")) {
            out.add("minecraft:banner_patterns");
        }
        if (out.isEmpty()) {
            out.add("minecraft:stored_enchantments");
        }
        return out;
    }

    /** 1.20.5-1.21.4's {@code show_in_tooltip: false} as a HideFlags bit. */
    static void hide(ItemStack s, int bit, JsonElement v) {
        if (v.isJsonObject() && v.getAsJsonObject().has("show_in_tooltip") && !ComponentValues.bool(v.getAsJsonObject().get("show_in_tooltip"))) {
            NBTTagCompound tag = Components.tag(s);
            tag.setInteger(HIDE_FLAGS, tag.getInteger(HIDE_FLAGS) | bit);
        }
    }

    private static void clearHide(ItemStack s, int bits) {
        NBTTagCompound tag = s.getTagCompound();
        if (tag != null && tag.hasKey(HIDE_FLAGS)) {
            int left = tag.getInteger(HIDE_FLAGS) & ~bits;
            if (left == 0) {
                tag.removeTag(HIDE_FLAGS);
            } else {
                tag.setInteger(HIDE_FLAGS, left);
            }
        }
    }
}
