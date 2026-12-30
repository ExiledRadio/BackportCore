package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.attribute.CoreAttributes;
import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** {@code attribute_modifiers}, and the names of attributes, operations and slots then and now. */
public final class AttributeComponents {

    private AttributeComponents() {
    }

    static final class AttributeModifiers implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonArray modifiers;
            if (v.isJsonObject()) {
                // 1.20.5-1.21.4: {modifiers: [...], show_in_tooltip}.
                modifiers = ComponentValues.array(v.getAsJsonObject().get("modifiers"));
                TooltipComponents.hide(s, TooltipComponents.HIDE_MODIFIERS, v);
            } else {
                modifiers = ComponentValues.array(v);
            }
            NBTTagList list = new NBTTagList();
            for (JsonElement e : modifiers) {
                JsonObject m = e.getAsJsonObject();
                String attribute = CoreAttributes.legacyName(ModernLoot.string(m, "type", ModernLoot.string(m, "attribute", "")));
                int operation = operation(ModernLoot.string(m, "operation", "add_value"));
                if (attribute.isEmpty() || operation < 0) {
                    Components.report("attribute modifier " + m);
                    continue;
                }
                String id = ModernLoot.string(m, "id", "");
                String name = ModernLoot.string(m, "name", id.isEmpty() ? attribute : id);
                UUID uuid = m.has("uuid") ? ComponentValues.uuid(m.get("uuid"))
                        : UUID.nameUUIDFromBytes((id.isEmpty() ? name : id).getBytes(StandardCharsets.UTF_8));
                for (String slot : slots(ModernLoot.string(m, "slot", "any"))) {
                    NBTTagCompound mod = new NBTTagCompound();
                    mod.setString("AttributeName", attribute);
                    mod.setString("Name", name);
                    mod.setDouble("Amount", m.get("amount").getAsDouble());
                    mod.setInteger("Operation", operation);
                    mod.setUniqueId("UUID", uuid);
                    if (slot != null) {
                        mod.setString("Slot", slot);
                    }
                    list.appendTag(mod);
                }
            }
            Components.tag(s).setTag("AttributeModifiers", list);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "AttributeModifiers");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (!s.hasTagCompound() || !s.getTagCompound().hasKey("AttributeModifiers", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList l = s.getTagCompound().getTagList("AttributeModifiers", Constants.NBT.TAG_COMPOUND);
            JsonArray a = new JsonArray();
            for (int i = 0; i < l.tagCount(); i++) {
                NBTTagCompound n = l.getCompoundTagAt(i);
                JsonObject m = new JsonObject();
                m.addProperty("type", modernAttribute(n.getString("AttributeName")));
                String name = n.getString("Name");
                m.addProperty("id", name.indexOf(':') > 0 ? name : "minecraft:" + name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_"));
                m.addProperty("amount", n.getDouble("Amount"));
                m.addProperty("operation", new String[] {"add_value", "add_multiplied_base",
                        "add_multiplied_total"}[Math.max(0, Math.min(2, n.getInteger("Operation")))]);
                m.addProperty("slot", n.hasKey("Slot", Constants.NBT.TAG_STRING) ? n.getString("Slot") : "any");
                a.add(m);
            }
            return a.size() == 0 ? null : a;
        }
    }

    public static String modernAttribute(String legacy) {
        IAttribute known = null;
        for (IAttribute a : new IAttribute[] {
                SharedMonsterAttributes.MAX_HEALTH, SharedMonsterAttributes.FOLLOW_RANGE,
                SharedMonsterAttributes.KNOCKBACK_RESISTANCE, SharedMonsterAttributes.MOVEMENT_SPEED,
                SharedMonsterAttributes.FLYING_SPEED, SharedMonsterAttributes.ATTACK_DAMAGE,
                SharedMonsterAttributes.ATTACK_SPEED, SharedMonsterAttributes.ARMOR,
                SharedMonsterAttributes.ARMOR_TOUGHNESS, SharedMonsterAttributes.LUCK}) {
            if (a.getName().equals(legacy)) {
                known = a;
            }
        }
        if (known != null) {
            return CoreAttributes.modernId(known);
        }
        return legacy.indexOf(':') > 0 ? legacy : "minecraft:" + legacy;
    }

    static int operation(String op) {
        switch (ModernLoot.name(op)) {
            case "addition":
            case "add_value":
            case "0":
                return 0;
            case "multiply_base":
            case "add_multiplied_base":
            case "1":
                return 1;
            case "multiply_total":
            case "add_multiplied_total":
            case "2":
                return 2;
            default:
                return -1;
        }
    }

    /** @return 1.12.2's slots for today's slot group; null in the list for every slot */
    static List<String> slots(String group) {
        switch (ModernLoot.name(group)) {
            case "any":
                return Collections.singletonList(null);
            case "hand":
                return Arrays.asList("mainhand", "offhand");
            case "armor":
                return Arrays.asList("head", "chest", "legs", "feet");
            case "body":
                return Collections.singletonList("chest");
            default:
                return Collections.singletonList(ModernLoot.name(group));
        }
    }
}
