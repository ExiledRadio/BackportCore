package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.registry.EntityEntry;

import javax.annotation.Nullable;

import java.util.ArrayList;

/**
 * What an item holds or puts into the world: a container's items or loot, a bundle's items, a pot's sherds, and the data
 * of a block entity or a mob.
 */
final class ContainerComponents {

    private ContainerComponents() {
    }

    /** The items of a shulker box and the like, in {@code BlockEntityTag.Items}. */
    static final class Container implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagList items = new NBTTagList();
            JsonArray a = ComponentValues.array(v);
            for (int i = 0; i < a.size(); i++) {
                JsonObject slot = a.get(i).getAsJsonObject();
                ItemStack in = Components.stack(slot.get("item"), ctx.format);
                if (in.isEmpty()) {
                    continue;
                }
                NBTTagCompound n = in.writeToNBT(new NBTTagCompound());
                n.setByte("Slot", (byte) (slot.has("slot") ? slot.get("slot").getAsInt() : i));
                items.appendTag(n);
            }
            s.getOrCreateSubCompound(StandardComponents.BLOCK_ENTITY_TAG).setTag("Items", items);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeBlockEntity(s, "Items");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound be = s.getSubCompound(StandardComponents.BLOCK_ENTITY_TAG);
            if (be == null || !be.hasKey("Items", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList items = be.getTagList("Items", Constants.NBT.TAG_COMPOUND);
            JsonArray a = new JsonArray();
            for (int i = 0; i < items.tagCount(); i++) {
                ItemStack in = new ItemStack(items.getCompoundTagAt(i));
                if (in.isEmpty()) {
                    continue;
                }
                JsonObject slot = new JsonObject();
                slot.addProperty("slot", items.getCompoundTagAt(i).getByte("Slot") & 255);
                slot.add("item", Components.encodeStack(in));
                a.add(slot);
            }
            return a.size() == 0 ? null : a;
        }
    }

    /** The items in Tricky Trials' bundle. */
    static final class BundleContents implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagList items = new NBTTagList();
            for (JsonElement e : ComponentValues.array(v)) {
                ItemStack in = Components.stack(e, ctx.format);
                if (!in.isEmpty()) {
                    items.appendTag(in.writeToNBT(new NBTTagCompound()));
                }
            }
            // Tricky Trials' bundle.
            Components.tag(s).setTag("BundleContents", items);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "BundleContents");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (!s.hasTagCompound() || !s.getTagCompound().hasKey("BundleContents", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList items = s.getTagCompound().getTagList("BundleContents", Constants.NBT.TAG_COMPOUND);
            JsonArray a = new JsonArray();
            for (int i = 0; i < items.tagCount(); i++) {
                ItemStack in = new ItemStack(items.getCompoundTagAt(i));
                if (!in.isEmpty()) {
                    a.add(Components.encodeStack(in));
                }
            }
            return a.size() == 0 ? null : a;
        }
    }

    /** The loot table a placed container opens with. */
    static final class ContainerLoot implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonObject o = v.getAsJsonObject();
            String id = Components.full(ModernLoot.string(o, "loot_table", ""));
            String legacy = ModernPalette.lootTable(id);
            NBTTagCompound be = s.getOrCreateSubCompound(StandardComponents.BLOCK_ENTITY_TAG);
            be.setString("LootTable", legacy == null ? id : legacy);
            if (o.has("seed") && o.get("seed").getAsLong() != 0L) {
                be.setLong("LootTableSeed", o.get("seed").getAsLong());
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeBlockEntity(s, "LootTable");
            ComponentValues.removeBlockEntity(s, "LootTableSeed");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound be = s.getSubCompound(StandardComponents.BLOCK_ENTITY_TAG);
            if (be == null || !be.hasKey("LootTable", Constants.NBT.TAG_STRING)) {
                return null;
            }
            JsonObject o = new JsonObject();
            String modern = ModernPalette.modernLootTable(be.getString("LootTable"));
            o.addProperty("loot_table", modern == null ? be.getString("LootTable") : modern);
            if (be.getLong("LootTableSeed") != 0L) {
                o.addProperty("seed", be.getLong("LootTableSeed"));
            }
            return o;
        }
    }

    /** The sherds of Trails &amp; Tales' decorated pot. */
    static final class PotDecorations implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            // Trails & Tales' pots: back, left, right, front by 1.12.2 item name; bricks when unknown. Today's
            // packs write a list of ids or an object by side ({"front": {"id": ...}}), a side left out is bricks.
            NBTTagList list = new NBTTagList();
            String[] sides = {"back", "left", "right", "front"};
            JsonArray a = v.isJsonObject() ? null : ComponentValues.array(v);
            for (int i = 0; i < 4; i++) {
                JsonElement e = a != null ? (i < a.size() ? a.get(i) : null) : v.getAsJsonObject().get(sides[i]);
                if (e != null && e.isJsonObject()) {
                    e = e.getAsJsonObject().get("id");
                }
                ItemStack sherd = e != null && e.isJsonPrimitive() ? ModernLoot.item(e.getAsString(), ctx.format) : ItemStack.EMPTY;
                Item item = sherd.isEmpty() ? Items.BRICK : sherd.getItem();
                list.appendTag(new NBTTagString(String.valueOf(item.getRegistryName())));
            }
            s.getOrCreateSubCompound(StandardComponents.BLOCK_ENTITY_TAG).setTag("sherds", list);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeBlockEntity(s, "sherds");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound be = s.getSubCompound(StandardComponents.BLOCK_ENTITY_TAG);
            if (be == null || !be.hasKey("sherds", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList l = be.getTagList("sherds", Constants.NBT.TAG_STRING);
            JsonArray a = new JsonArray();
            for (int i = 0; i < l.tagCount(); i++) {
                Item item = Item.getByNameOrId(l.getStringTagAt(i));
                a.add(item == null ? "minecraft:brick" : StandardComponents.modernId(new ItemStack(item)));
            }
            return a;
        }
    }

    /** The rest of {@code BlockEntityTag}: every key that belongs to no other component. */
    static final class BlockEntityData implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagCompound data = Nbt.compound(v);
            if (data == null) {
                return s;
            }
            data.removeTag("id");
            OldTag.blockEntity(data, ctx);
            s.getOrCreateSubCompound(StandardComponents.BLOCK_ENTITY_TAG).merge(data);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            NBTTagCompound be = s.getSubCompound(StandardComponents.BLOCK_ENTITY_TAG);
            if (be != null) {
                for (String key : new ArrayList<String>(be.getKeySet())) {
                    if (!StandardComponents.OWNED_BE.contains(key)) {
                        be.removeTag(key);
                    }
                }
                ComponentValues.tidy(s, StandardComponents.BLOCK_ENTITY_TAG);
            }
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound be = s.getSubCompound(StandardComponents.BLOCK_ENTITY_TAG);
            if (be == null) {
                return null;
            }
            NBTTagCompound rest = new NBTTagCompound();
            for (String key : be.getKeySet()) {
                if (!StandardComponents.OWNED_BE.contains(key)) {
                    rest.setTag(key, be.getTag(key).copy());
                }
            }
            return rest.getKeySet().isEmpty() ? null : new JsonPrimitive(rest.toString());
        }
    }

    /** The data of a mob or an entity the item places, in {@code EntityTag}. */
    static final class EntityData implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagCompound data = Nbt.compound(v);
            if (data == null) {
                return s;
            }
            if (s.getItem() == Items.SPAWN_EGG) {
                // The egg's mob is its item today; the id the pack names is today's.
                String id = data.getString("id");
                data.removeTag("id");
                if (!id.isEmpty()) {
                    EntityEntry legacy = EntityTypeTag.legacy(id);
                    s.getOrCreateSubCompound("EntityTag").setString("id", legacy == null ? Components.full(id) : legacy.getRegistryName().toString());
                }
            }
            s.getOrCreateSubCompound("EntityTag").merge(data);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            if (s.getItem() == Items.SPAWN_EGG) {
                NBTTagCompound e = s.getSubCompound("EntityTag");
                if (e != null) {
                    for (String key : new ArrayList<String>(e.getKeySet())) {
                        if (!"id".equals(key)) {
                            e.removeTag(key);
                        }
                    }
                }
            } else {
                ComponentValues.removeKey(s, "EntityTag");
            }
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound e = s.getSubCompound("EntityTag");
            if (e == null) {
                return null;
            }
            NBTTagCompound copy = e.copy();
            if (s.getItem() == Items.SPAWN_EGG) {
                copy.removeTag("id");
            } else if (s.getItem() == Items.PAINTING) {
                copy.removeTag(PaintingVariant.KEY); // painting/variant has it
            }
            return copy.getKeySet().isEmpty() ? null : new JsonPrimitive(copy.toString());
        }
    }

    /**
     * The picture a painting item hangs, in {@code EntityTag.variant}: where 1.19.4 kept it and Tricky Trials Backport reads it. Without
     * a mod that reads it the painting is a random one.
     */
    static final class PaintingVariant implements Component {

        static final String KEY = "variant";

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            if (v.isJsonPrimitive()) {
                s.getOrCreateSubCompound("EntityTag").setString(KEY, Components.full(v.getAsString()));
            } else {
                Components.report("painting variant written out in the item " + v);
            }
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            NBTTagCompound e = s.getSubCompound("EntityTag");
            if (e != null) {
                e.removeTag(KEY);
                if (e.getKeySet().isEmpty()) {
                    ComponentValues.removeKey(s, "EntityTag");
                }
            }
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound e = s.getItem() == Items.PAINTING ? s.getSubCompound("EntityTag") : null;
            return e != null && e.hasKey(KEY, Constants.NBT.TAG_STRING) ? new JsonPrimitive(e.getString(KEY)) : null;
        }
    }
}
