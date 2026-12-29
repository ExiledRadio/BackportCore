package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;

/** Potions, suspicious stew and the ominous bottle, and the ids of mob effects then and now. */
final class PotionComponents {

    private PotionComponents() {
    }

    static final class PotionContents implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonObject o;
            if (v.isJsonPrimitive()) {
                o = new JsonObject();
                o.add("potion", v);
            } else {
                o = v.getAsJsonObject();
            }
            if (o.has("potion")) {
                ItemStack made = ModernLoot.withPotion(s, o.get("potion").getAsString());
                if (made != null) {
                    s = made;
                }
            } else if (s.getItem() == Items.ARROW && o.has("custom_effects")) {
                s = new ItemStack(Items.TIPPED_ARROW, s.getCount());
            }
            if (o.has("custom_color")) {
                Components.tag(s).setInteger("CustomPotionColor", ComponentValues.color(o.get("custom_color")));
            }
            if (o.has("custom_effects")) {
                NBTTagList list = effects(o.get("custom_effects"));
                if (list.tagCount() > 0) {
                    Components.tag(s).setTag("CustomPotionEffects", list);
                }
            }
            if (o.has("custom_name")) {
                // 1.21.2's name suffix: no 1.12.2 place.
                Components.bag(s, "minecraft:potion_contents", v);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "Potion");
            ComponentValues.removeKey(s, "CustomPotionColor");
            ComponentValues.removeKey(s, "CustomPotionEffects");
            Components.unbag(s, "minecraft:potion_contents");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound tag = s.getTagCompound();
            if (tag == null || !tag.hasKey("Potion") && !tag.hasKey("CustomPotionColor") && !tag.hasKey("CustomPotionEffects")) {
                return null;
            }
            JsonObject o = new JsonObject();
            PotionType type = PotionUtils.getPotionTypeFromNBT(tag);
            ResourceLocation rl = PotionType.REGISTRY.getNameForObject(type);
            if (tag.hasKey("Potion") && rl != null && !"minecraft:empty".equals(rl.toString())) {
                String id = rl.toString();
                if (!"minecraft".equals(rl.getNamespace()) && Tags.familyPotion("minecraft:" + rl.getPath()) == type) {
                    id = "minecraft:" + rl.getPath();
                }
                o.addProperty("potion", id);
            }
            if (tag.hasKey("CustomPotionColor", Constants.NBT.TAG_ANY_NUMERIC)) {
                o.addProperty("custom_color", tag.getInteger("CustomPotionColor"));
            }
            if (tag.hasKey("CustomPotionEffects", Constants.NBT.TAG_LIST)) {
                JsonArray a = new JsonArray();
                NBTTagList l = tag.getTagList("CustomPotionEffects", Constants.NBT.TAG_COMPOUND);
                for (int i = 0; i < l.tagCount(); i++) {
                    NBTTagCompound n = l.getCompoundTagAt(i);
                    Potion p = Potion.getPotionById(n.getByte("Id") & 255);
                    if (p == null || p.getRegistryName() == null) {
                        continue;
                    }
                    JsonObject e = new JsonObject();
                    e.addProperty("id", effectId(p));
                    if (n.getByte("Amplifier") != 0) {
                        e.addProperty("amplifier", (int) n.getByte("Amplifier"));
                    }
                    e.addProperty("duration", n.getInteger("Duration"));
                    if (n.getBoolean("Ambient")) {
                        e.addProperty("ambient", true);
                    }
                    if (n.hasKey("ShowParticles") && !n.getBoolean("ShowParticles")) {
                        e.addProperty("show_particles", false);
                    }
                    a.add(e);
                }
                o.add("custom_effects", a);
            }
            return o.size() == 0 ? null : o;
        }
    }

    /** Suspicious stew, as 1.14 (and Village &amp; Pillage) keep it: {@code Effects: [{EffectId, EffectDuration}]}. */
    static final class StewEffects implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagList list = new NBTTagList();
            for (JsonElement e : ComponentValues.array(v)) {
                JsonObject o = e.getAsJsonObject();
                Potion p = effect(ModernLoot.string(o, "id", ""));
                if (p == null) {
                    Components.report("effect " + o.get("id"));
                    continue;
                }
                NBTTagCompound n = new NBTTagCompound();
                n.setByte("EffectId", (byte) Potion.getIdFromPotion(p));
                // 1.20.5's default: 160 ticks.
                n.setInteger("EffectDuration", o.has("duration") ? o.get("duration").getAsInt() : 160);
                list.appendTag(n);
            }
            Components.tag(s).setTag("Effects", list);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "Effects");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (!s.hasTagCompound() || !s.getTagCompound().hasKey("Effects", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList l = s.getTagCompound().getTagList("Effects", Constants.NBT.TAG_COMPOUND);
            JsonArray a = new JsonArray();
            for (int i = 0; i < l.tagCount(); i++) {
                Potion p = Potion.getPotionById(l.getCompoundTagAt(i).getByte("EffectId") & 255);
                if (p == null) {
                    continue;
                }
                JsonObject o = new JsonObject();
                o.addProperty("id", effectId(p));
                o.addProperty("duration", l.getCompoundTagAt(i).getInteger("EffectDuration"));
                a.add(o);
            }
            return a.size() == 0 ? null : a;
        }
    }

    /** The level of Bad Omen in Tricky Trials' bottle. */
    static final class OminousBottleAmplifier implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            if (isOminousBottle(s)) {
                // Tricky Trials keeps the amplifier as the bottle's metadata, 0 to 4.
                s.setItemDamage(Math.max(0, Math.min(4, v.getAsInt())));
            } else {
                Components.bag(s, "minecraft:ominous_bottle_amplifier", v);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            if (isOminousBottle(s)) {
                s.setItemDamage(0);
            }
            Components.unbag(s, "minecraft:ominous_bottle_amplifier");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (isOminousBottle(s)) {
                return s.getMetadata() > 0 ? new JsonPrimitive(s.getMetadata()) : null;
            }
            NBTTagCompound bag = Components.bagOf(s);
            return bag != null && bag.hasKey("minecraft:ominous_bottle_amplifier") ? Nbt.toJson(bag.getTag("minecraft:ominous_bottle_amplifier")) : null;
        }
    }

    /** @return 1.12.2's {@code CustomPotionEffects} of today's effect list; unknown effects left out */
    static NBTTagList effects(JsonElement list) {
        NBTTagList out = new NBTTagList();
        for (JsonElement e : ComponentValues.array(list)) {
            JsonObject o = e.getAsJsonObject();
            Potion p = effect(ModernLoot.string(o, "id", ""));
            if (p == null) {
                Components.report("effect " + o.get("id"));
                continue;
            }
            NBTTagCompound n = new NBTTagCompound();
            n.setByte("Id", (byte) Potion.getIdFromPotion(p));
            n.setByte("Amplifier", (byte) (o.has("amplifier") ? o.get("amplifier").getAsInt() : 0));
            n.setInteger("Duration", o.has("duration") ? o.get("duration").getAsInt() : 0);
            n.setBoolean("Ambient", o.has("ambient") && o.get("ambient").getAsBoolean());
            n.setBoolean("ShowParticles", !o.has("show_particles") || o.get("show_particles").getAsBoolean());
            out.appendTag(n);
        }
        return out;
    }

    /** @return a mob effect by today's id: 1.12.2's, else a family mod's of the same path */
    @Nullable
    static Potion effect(String id) {
        ResourceLocation rl = ResourceIds.of(Components.full(id));
        Potion p = ForgeRegistries.POTIONS.getValue(rl);
        if (p != null) {
            return p;
        }
        for (Potion other : ForgeRegistries.POTIONS) {
            if (other.getRegistryName() != null && other.getRegistryName().getPath().equals(rl.getPath())) {
                return other;
            }
        }
        return null;
    }

    static String effectId(Potion p) {
        ResourceLocation rl = p.getRegistryName();
        return rl == null ? "minecraft:unknown" : "minecraft:" + rl.getPath();
    }

    static boolean isOminousBottle(ItemStack s) {
        ResourceLocation rl = s.getItem().getRegistryName();
        return rl != null && "ominous_bottle".equals(rl.getPath());
    }
}
