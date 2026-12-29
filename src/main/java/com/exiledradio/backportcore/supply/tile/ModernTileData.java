package com.exiledradio.backportcore.supply.tile;

import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.mcfunction.nbt.Snbt;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.structure.ModernItems;

import com.exiledradio.backportcore.structure.SpawnRules;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * Block-entity data as today's structure files write it, in the terms 1.12.2's tiles (and Core's supplied ones) read,
 * applied by {@code ModernTemplate.place} before the tile reads it. Today's keys stay beside the old ones, so a tile that
 * reads today's form (Trails &amp; Tales' two-sided signs, Core's supplied tiles) still finds them.
 * <ul>
 * <li>Item stacks ({@code Items}, {@code Item}, {@code item}, {@code Book}, {@code RecordItem}): 1.20.5's {@code count}
 * and {@code slot}, and today's item names 1.12.2 has under another name ({@code minecraft:oak_planks} is
 * {@code planks:0}, through {@code ModernItems}).</li>
 * <li>Signs: 1.20's {@code front_text.messages} become 1.12.2's {@code Text1}-{@code Text4}. Before 1.21.5 a message
 * is a JSON string; from 1.21.5 (DataVersion 4325) it is a text component as NBT, a plain string being plain text.</li>
 * </ul>
 *
 * @since 1.6.0
 */
public final class ModernTileData {

    /** 1.21.5's DataVersion: text components saved as NBT instead of JSON strings. */
    public static final int COMPONENTS_AS_NBT = 4325;

    private ModernTileData() {
    }

    /** Brings one tile's data up to what {@code te} reads. */
    public static void upgrade(NBTTagCompound tile, @Nullable TileEntity te, int dataVersion) {
        items(tile);
        if (te instanceof TileEntitySign || tile.hasKey("front_text", Constants.NBT.TAG_COMPOUND)) {
            sign(tile, dataVersion);
        }
        bees(tile);
        sherds(tile);
        spawner(tile);
    }

    /**
     * 1.18's spawner data ({@code SpawnData: {entity: {...}}}, {@code SpawnPotentials: [{weight, data: {entity}}]}) and
     * 1.13's flat one as 1.12.2's, with the mobs' ids and NBT as this game has them. 1.12.2 reads neither new shape,
     * and left such a spawner with no mob. Custom spawn rules go with the mob ({@code SpawnRules}).
     */
    public static void spawner(NBTTagCompound tile) {
        // 1.12.2 reads these in groups, and none of a group whose first is missing.
        if (tile.hasKey("MinSpawnDelay", 99) || tile.hasKey("MaxSpawnDelay", 99) || tile.hasKey("SpawnCount", 99)) {
            or(tile, "MinSpawnDelay", 200);
            or(tile, "MaxSpawnDelay", 800);
            or(tile, "SpawnCount", 4);
        }
        if (tile.hasKey("MaxNearbyEntities", 99) || tile.hasKey("RequiredPlayerRange", 99)) {
            or(tile, "MaxNearbyEntities", 6);
            or(tile, "RequiredPlayerRange", 16);
        }
        if (tile.hasKey("SpawnData", Constants.NBT.TAG_COMPOUND)) {
            tile.setTag("SpawnData", spawned(tile.getCompoundTag("SpawnData")));
        }
        if (tile.hasKey("SpawnPotentials", Constants.NBT.TAG_LIST)) {
            NBTTagList in = tile.getTagList("SpawnPotentials", Constants.NBT.TAG_COMPOUND);
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < in.tagCount(); i++) {
                NBTTagCompound entry = in.getCompoundTagAt(i);
                NBTTagCompound o = new NBTTagCompound();
                o.setInteger("Weight", Math.max(1, entry.getInteger(entry.hasKey("weight") ? "weight" : "Weight")));
                o.setTag("Entity", spawned(entry.getCompoundTag(entry.hasKey("data") ? "data" : "Entity")));
                out.appendTag(o);
            }
            if (out.tagCount() > 0) {
                tile.setTag("SpawnPotentials", out);
            } else {
                tile.removeTag("SpawnPotentials");
            }
        }
    }

    private static void or(NBTTagCompound tag, String key, int value) {
        if (!tag.hasKey(key, 99)) {
            tag.setShort(key, (short) value);
        }
    }

    private static NBTTagCompound spawned(NBTTagCompound data) {
        NBTTagCompound mob = EntityNbt.toLegacyMob(
                data.hasKey("entity", Constants.NBT.TAG_COMPOUND) ? data.getCompoundTag("entity") : data);
        SpawnRules.toLegacy(data, mob);
        return mob;
    }

    /** A decorated pot's faces as items this game has: today's sherd names to Trails &amp; Tales' sherds when it has them. */
    public static void sherds(NBTTagCompound tile) {
        if (!tile.hasKey("sherds", Constants.NBT.TAG_LIST)) {
            return;
        }
        NBTTagList list = tile.getTagList("sherds", Constants.NBT.TAG_STRING);
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < list.tagCount(); i++) {
            out.appendTag(new NBTTagString(sherd(list.getStringTagAt(i))));
        }
        tile.setTag("sherds", out);
    }

    /** @return the id if this game has the item; else a family mod's item of the same name, or today's mapping; else the id */
    public static String sherd(String id) {
        ResourceLocation rl = new ResourceLocation(id);
        if (ForgeRegistries.ITEMS.containsKey(rl)) {
            return rl.toString();
        }
        ResourceLocation tnt = new ResourceLocation("trailsandtalesbackport", rl.getPath());
        if (ForgeRegistries.ITEMS.containsKey(tnt)) {
            return tnt.toString();
        }
        ItemStack s = ModernItems.stack(rl.toString());
        return !s.isEmpty() && s.getItem().getRegistryName() != null ? s.getItem().getRegistryName().toString() : id;
    }

    /** A hive's bees' entity ids (today's {@code minecraft:bee} to Buzzy Bees'). */
    public static void beeIds(NBTTagCompound tile) {
        NBTTagList bees = tile.getTagList("Bees", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < bees.tagCount(); i++) {
            NBTTagCompound e = bees.getCompoundTagAt(i).getCompoundTag("EntityData");
            if (e.hasKey("id", Constants.NBT.TAG_STRING)) {
                EntityEntry bee = EntityTypeTag.legacy(e.getString("id"));
                if (bee != null) {
                    e.setString("id", bee.getRegistryName().toString());
                }
            }
        }
    }

    /**
     * 1.20.5's {@code bees} (entity_data, ticks_in_hive, min_ticks_in_hive) and {@code flower_pos} to 1.15's
     * {@code Bees} and {@code FlowerPos}, which Buzzy Bees' hives and Core's supplied ones read.
     */
    private static void bees(NBTTagCompound tile) {
        if (tile.hasKey("bees", Constants.NBT.TAG_LIST) && !tile.hasKey("Bees")) {
            NBTTagList in = tile.getTagList("bees", Constants.NBT.TAG_COMPOUND);
            NBTTagList out = new NBTTagList();
            for (int i = 0; i < in.tagCount(); i++) {
                NBTTagCompound b = in.getCompoundTagAt(i);
                NBTTagCompound o = new NBTTagCompound();
                o.setTag("EntityData", EntityNbt.toLegacyMob(b.getCompoundTag("entity_data")));
                o.setInteger("TicksInHive", b.getInteger("ticks_in_hive"));
                o.setInteger("MinOccupationTicks", b.getInteger("min_ticks_in_hive"));
                out.appendTag(o);
            }
            tile.setTag("Bees", out);
        }
        if (tile.hasKey("flower_pos", Constants.NBT.TAG_INT_ARRAY) && !tile.hasKey("FlowerPos")) {
            int[] p = tile.getIntArray("flower_pos");
            if (p.length == 3) {
                NBTTagCompound pos = new NBTTagCompound();
                pos.setInteger("X", p[0]);
                pos.setInteger("Y", p[1]);
                pos.setInteger("Z", p[2]);
                tile.setTag("FlowerPos", pos);
            }
        }
    }

    // ---- items

    private static void items(NBTTagCompound tag) {
        if (tag.hasKey("Items", Constants.NBT.TAG_LIST)) {
            NBTTagList items = tag.getTagList("Items", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < items.tagCount(); i++) {
                stack(items.getCompoundTagAt(i));
            }
        }
        for (String key : new String[] {"Item", "item", "Book", "RecordItem"}) {
            if (tag.hasKey(key, Constants.NBT.TAG_COMPOUND)) {
                stack(tag.getCompoundTag(key));
            }
        }
    }

    /** One stack: 1.20.5's lowercase keys, and today's name for an item 1.12.2 calls something else. */
    public static void stack(NBTTagCompound stack) {
        if (!stack.hasKey("Count") && stack.hasKey("count")) {
            stack.setByte("Count", (byte) stack.getInteger("count"));
        }
        if (!stack.hasKey("Count") && stack.hasKey("id")) {
            // 1.20.5 leaves a count of one out.
            stack.setByte("Count", (byte) 1);
        }
        if (!stack.hasKey("Slot") && stack.hasKey("slot")) {
            stack.setByte("Slot", (byte) stack.getInteger("slot"));
        }
        String id = stack.getString("id");
        if (id.isEmpty()) {
            return;
        }
        ResourceLocation rl = new ResourceLocation(id);
        Item item = ForgeRegistries.ITEMS.containsKey(rl) ? ForgeRegistries.ITEMS.getValue(rl) : null;
        if (item != null && item != Items.AIR) {
            return;
        }
        ItemStack legacy = ModernItems.stack(rl.toString());
        if (!legacy.isEmpty() && legacy.getItem().getRegistryName() != null) {
            stack.setString("id", legacy.getItem().getRegistryName().toString());
            if (!stack.hasKey("Damage")) {
                stack.setShort("Damage", (short) legacy.getMetadata());
            }
        }
    }

    // ---- signs

    /**
     * Front lines to {@code Text1}-{@code Text4}; the front color to Village &amp; Pillage's dye key in the Forge data;
     * the back side, the glow and the wax to Trails &amp; Tales' sign data ({@code SuppliedSigns.SIDES_KEY}), which its
     * signs and Core's supplied ones read. 1.14 to 1.19's {@code Color} and {@code GlowingText} go the same way.
     */
    private static void sign(NBTTagCompound tile, int dataVersion) {
        NBTTagCompound data = tile.getCompoundTag("ForgeData");
        if (tile.hasKey("front_text", Constants.NBT.TAG_COMPOUND) || tile.hasKey("back_text", Constants.NBT.TAG_COMPOUND)
                || tile.hasKey("is_waxed")) {
            NBTTagCompound front = tile.getCompoundTag("front_text");
            NBTTagCompound back = tile.getCompoundTag("back_text");
            if (tile.hasKey("front_text") && !tile.hasKey("Text1", Constants.NBT.TAG_STRING)) {
                String[] lines = messages(front, dataVersion);
                for (int i = 0; i < 4; i++) {
                    tile.setString("Text" + (i + 1), lines[i]);
                }
            }
            color(data, front.getString("color"));
            NBTTagCompound sides = new NBTTagCompound();
            NBTTagCompound f = new NBTTagCompound();
            f.setBoolean("has_glowing_text", front.getBoolean("has_glowing_text"));
            sides.setTag("front_text", f);
            NBTTagCompound b = new NBTTagCompound();
            NBTTagList msgs = new NBTTagList();
            for (String line : messages(back, dataVersion)) {
                msgs.appendTag(new NBTTagString(line));
            }
            b.setTag("messages", msgs);
            b.setString("color", back.getString("color").isEmpty() ? "black" : back.getString("color"));
            b.setBoolean("has_glowing_text", back.getBoolean("has_glowing_text"));
            sides.setTag("back_text", b);
            sides.setBoolean("is_waxed", tile.getBoolean("is_waxed"));
            NBTTagCompound caps = tile.getCompoundTag("ForgeCaps");
            if (!caps.hasKey(SuppliedSigns.SIDES_KEY)) {
                caps.setTag(SuppliedSigns.SIDES_KEY, sides);
                tile.setTag("ForgeCaps", caps);
            }
        } else if (tile.hasKey("Color", Constants.NBT.TAG_STRING)) {
            color(data, tile.getString("Color"));
        }
        if (!data.isEmpty()) {
            tile.setTag("ForgeData", data);
        }
    }

    private static void color(NBTTagCompound forgeData, String dye) {
        if (!dye.isEmpty() && !"black".equals(dye) && !forgeData.hasKey(SuppliedSigns.COLOR_KEY)) {
            forgeData.setString(SuppliedSigns.COLOR_KEY, dye);
        }
    }

    /** @return a side's four lines, each as 1.12.2's JSON text */
    public static String[] messages(NBTTagCompound side, int dataVersion) {
        String[] out = {"\"\"", "\"\"", "\"\"", "\"\""};
        NBTBase raw = side.getTag("messages");
        if (!(raw instanceof NBTTagList)) {
            return out;
        }
        NBTTagList list = (NBTTagList) raw;
        for (int i = 0; i < 4 && i < list.tagCount(); i++) {
            out[i] = json(list.get(i), dataVersion);
        }
        return out;
    }

    /** @return one message as JSON text 1.12.2's {@code ITextComponent.Serializer} reads */
    static String json(NBTBase message, int dataVersion) {
        if (message instanceof NBTTagString) {
            String s = ((NBTTagString) message).getString();
            if (dataVersion < COMPONENTS_AS_NBT) { // a command's, 0, may be either
                return readable(s) ? Texts.fallbacks(s) : ITextComponent.Serializer.componentToJson(new TextComponentString(s));
            }
            return ITextComponent.Serializer.componentToJson(new TextComponentString(s));
        }
        if (message instanceof NBTTagCompound && ((NBTTagCompound) message).getSize() == 1 && ((NBTTagCompound) message).hasKey("")) {
            // 1.21.5 wraps each entry of a list of mixed types as {"": entry}.
            return json(((NBTTagCompound) message).getTag(""), dataVersion);
        }
        JsonElement e = Texts.fallbacks(toJson(message));
        String s = e.toString();
        return readable(s) ? s : "\"\"";
    }

    private static boolean readable(String json) {
        try {
            return ITextComponent.Serializer.jsonToComponent(json) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** NBT as JSON: compounds, lists and strings as they are; a byte of 0 or 1 under a style key is a boolean. */
    static JsonElement toJson(NBTBase tag) {
        if (tag instanceof NBTTagCompound) {
            NBTTagCompound c = (NBTTagCompound) tag;
            JsonObject o = new JsonObject();
            for (String k : c.getKeySet()) {
                NBTBase v = c.getTag(k);
                if (v.getId() == Constants.NBT.TAG_BYTE && isFlag(k)) {
                    o.addProperty(k, ((NBTPrimitive) v).getByte() != 0);
                } else {
                    o.add(k, toJson(v));
                }
            }
            return o;
        }
        if (tag instanceof NBTTagList) {
            NBTTagList l = (NBTTagList) tag;
            JsonArray a = new JsonArray();
            for (int i = 0; i < l.tagCount(); i++) {
                a.add(toJson(Snbt.unwrap(l.get(i))));
            }
            return a;
        }
        if (tag instanceof NBTTagString) {
            return new JsonPrimitive(((NBTTagString) tag).getString());
        }
        if (tag instanceof NBTPrimitive) {
            return new JsonPrimitive(((NBTPrimitive) tag).getDouble());
        }
        return new JsonParser().parse("\"\"");
    }

    private static boolean isFlag(String key) {
        return "bold".equals(key) || "italic".equals(key) || "underlined".equals(key) || "strikethrough".equals(key)
                || "obfuscated".equals(key) || "interpret".equals(key);
    }
}
