package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

import java.util.ArrayList;

/** What one item has beside its name: wear, color, model number, anvil cost, map number, and a pack's own data. */
final class ItemStateComponents {

    private ItemStateComponents() {
    }

    /** Used durability: 1.12.2's metadata of a damageable item. */
    static final class Damage implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            if (s.getItem().isDamageable()) {
                s.setItemDamage(Math.max(0, v.getAsInt()));
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            if (s.getItem().isDamageable()) {
                s.setItemDamage(0);
            }
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            return s.getItem().isDamageable() && s.getItemDamage() > 0 ? new JsonPrimitive(s.getItemDamage()) : null;
        }
    }

    /** An item that never wears out. */
    static final class Unbreakable implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            Components.tag(s).setBoolean("Unbreakable", true);
            TooltipComponents.hide(s, TooltipComponents.HIDE_UNBREAKABLE, v);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "Unbreakable");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            return s.hasTagCompound() && s.getTagCompound().getBoolean("Unbreakable") ? new JsonObject() : null;
        }
    }

    /** The numbers a resource pack picks a model by. */
    static final class CustomModelData implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            if (v.isJsonPrimitive()) {
                Components.tag(s).setInteger("CustomModelData", v.getAsInt());
                return s;
            }
            // 1.21.4: lists of floats, flags, strings and colors. The first float is what a 1.14 model reads.
            JsonObject o = v.getAsJsonObject();
            JsonArray floats = o.has("floats") ? o.getAsJsonArray("floats") : new JsonArray();
            if (floats.size() > 0) {
                Components.tag(s).setInteger("CustomModelData", Math.round(floats.get(0).getAsFloat()));
            }
            boolean whole = floats.size() == 0 || floats.get(0).getAsFloat() == Math.round(floats.get(0).getAsFloat());
            if (floats.size() > 1 || !whole || o.has("flags") || o.has("strings") || o.has("colors")) {
                Components.bag(s, "minecraft:custom_model_data", v);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "CustomModelData");
            Components.unbag(s, "minecraft:custom_model_data");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound bag = Components.bagOf(s);
            if (bag != null && bag.hasKey("minecraft:custom_model_data")) {
                return Nbt.toJson(bag.getTag("minecraft:custom_model_data"));
            }
            if (!s.hasTagCompound() || !s.getTagCompound().hasKey("CustomModelData", Constants.NBT.TAG_ANY_NUMERIC)) {
                return null;
            }
            JsonObject o = new JsonObject();
            JsonArray floats = new JsonArray();
            floats.add((float) s.getTagCompound().getInteger("CustomModelData"));
            o.add("floats", floats);
            return o;
        }
    }

    /** The color of leather armor, in {@code display.color}. */
    static final class DyedColor implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            int rgb = v.isJsonObject() ? v.getAsJsonObject().get("rgb").getAsInt() : ComponentValues.color(v);
            s.getOrCreateSubCompound("display").setInteger("color", rgb);
            TooltipComponents.hide(s, TooltipComponents.HIDE_DYE, v);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeDisplay(s, "color");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound d = s.getSubCompound("display");
            return d != null && d.hasKey("color", Constants.NBT.TAG_ANY_NUMERIC) ? new JsonPrimitive(d.getInteger("color")) : null;
        }
    }

    /** What earlier anvil uses add to the next one's cost. */
    static final class RepairCost implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            if (v.getAsInt() > 0) {
                s.setRepairCost(v.getAsInt());
            } else {
                remove(s);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "RepairCost");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            return s.getRepairCost() > 0 ? new JsonPrimitive(s.getRepairCost()) : null;
        }
    }

    /** The number of a map: 1.12.2's metadata of a filled map. */
    static final class MapId implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            if (s.getItem() == Items.FILLED_MAP) {
                s.setItemDamage(v.getAsInt());
            } else {
                Components.bag(s, "minecraft:map_id", v);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            Components.unbag(s, "minecraft:map_id");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (s.getItem() == Items.FILLED_MAP) {
                return new JsonPrimitive(s.getMetadata());
            }
            NBTTagCompound bag = Components.bagOf(s);
            return bag != null && bag.hasKey("minecraft:map_id") ? Nbt.toJson(bag.getTag("minecraft:map_id")) : null;
        }
    }

    /** A pack's own data: every tag key that belongs to no other component. */
    static final class CustomData implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagCompound data = Nbt.compound(v);
            if (data == null) {
                Components.report("custom_data that does not read: " + v);
                return s;
            }
            Components.tag(s).merge(data);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            NBTTagCompound tag = s.getTagCompound();
            if (tag != null) {
                for (String key : new ArrayList<String>(tag.getKeySet())) {
                    if (!StandardComponents.OWNED.contains(key)) {
                        tag.removeTag(key);
                    }
                }
            }
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (!s.hasTagCompound()) {
                return null;
            }
            NBTTagCompound rest = new NBTTagCompound();
            NBTTagCompound tag = s.getTagCompound();
            for (String key : tag.getKeySet()) {
                if (!StandardComponents.OWNED.contains(key)) {
                    rest.setTag(key, tag.getTag(key).copy());
                }
            }
            return rest.getKeySet().isEmpty() ? null : new JsonPrimitive(rest.toString());
        }
    }
}
