package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

import java.util.Map;
import java.util.UUID;

/** {@code profile}: the player whose head it is, 1.12.2's {@code SkullOwner}. */
final class ProfileComponent implements Component {

    @Override
    public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
        if (v.isJsonPrimitive()) {
            Components.tag(s).setString("SkullOwner", v.getAsString());
            return s;
        }
        JsonObject o = v.getAsJsonObject();
        NBTTagCompound owner = new NBTTagCompound();
        if (o.has("name")) {
            owner.setString("Name", o.get("name").getAsString());
        }
        if (o.has("id")) {
            owner.setString("Id", ComponentValues.uuid(o.get("id")).toString());
        }
        if (o.has("properties")) {
            NBTTagCompound props = new NBTTagCompound();
            JsonElement p = o.get("properties");
            if (p.isJsonArray()) {
                for (JsonElement e : p.getAsJsonArray()) {
                    JsonObject po = e.getAsJsonObject();
                    property(props, ModernLoot.string(po, "name", ""), ModernLoot.string(po, "value", ""),
                            po.has("signature") ? po.get("signature").getAsString() : null);
                }
            } else {
                // The 1.20.5 map form: {name: [value, ...]}.
                for (Map.Entry<String, JsonElement> e : p.getAsJsonObject().entrySet()) {
                    for (JsonElement val : ComponentValues.array(e.getValue())) {
                        property(props, e.getKey(), val.getAsString(), null);
                    }
                }
            }
            owner.setTag("Properties", props);
        }
        Components.tag(s).setTag("SkullOwner", owner);
        return s;
    }

    @Override
    public void remove(ItemStack s) {
        ComponentValues.removeKey(s, "SkullOwner");
    }

    @Nullable
    @Override
    public JsonElement read(ItemStack s) {
        if (!s.hasTagCompound() || !s.getTagCompound().hasKey("SkullOwner")) {
            return null;
        }
        JsonObject o = new JsonObject();
        if (s.getTagCompound().hasKey("SkullOwner", Constants.NBT.TAG_STRING)) {
            o.addProperty("name", s.getTagCompound().getString("SkullOwner"));
            return o;
        }
        NBTTagCompound owner = s.getTagCompound().getCompoundTag("SkullOwner");
        if (owner.hasKey("Name", Constants.NBT.TAG_STRING)) {
            o.addProperty("name", owner.getString("Name"));
        }
        if (owner.hasKey("Id", Constants.NBT.TAG_STRING)) {
            try {
                o.add("id", ComponentValues.uuidInts(UUID.fromString(owner.getString("Id"))));
            } catch (IllegalArgumentException ignored) {
                // Not a UUID: left out.
            }
        }
        NBTTagCompound props = owner.getCompoundTag("Properties");
        JsonArray out = new JsonArray();
        for (String name : props.getKeySet()) {
            NBTTagList l = props.getTagList(name, Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < l.tagCount(); i++) {
                JsonObject p = new JsonObject();
                p.addProperty("name", name);
                p.addProperty("value", l.getCompoundTagAt(i).getString("Value"));
                if (l.getCompoundTagAt(i).hasKey("Signature", Constants.NBT.TAG_STRING)) {
                    p.addProperty("signature", l.getCompoundTagAt(i).getString("Signature"));
                }
                out.add(p);
            }
        }
        if (out.size() > 0) {
            o.add("properties", out);
        }
        return o;
    }

    private static void property(NBTTagCompound props, String name, String value, @Nullable String signature) {
        NBTTagList list = props.getTagList(name, Constants.NBT.TAG_COMPOUND);
        NBTTagCompound p = new NBTTagCompound();
        p.setString("Value", value);
        if (signature != null) {
            p.setString("Signature", signature);
        }
        list.appendTag(p);
        props.setTag(name, list);
    }
}
