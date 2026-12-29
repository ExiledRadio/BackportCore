package com.exiledradio.backportcore.loot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.text.ITextComponent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Loot functions that copy from what was broken or killed, or fill a container item: {@code copy_name},
 * {@code copy_nbt}/{@code copy_custom_data}, {@code copy_components}, {@code set_contents}, {@code modify_contents}.
 * A block's block entity comes as NBT ({@link ModernLoot.Context#withBlockEntity}); its keys are 1.12.2's, which
 * match today's for names, items, locks, loot tables and banner patterns.
 *
 * @since 1.9.0
 */
final class BlockEntityFunctions {

    /** 1.12.2's container items hold their slots here. */
    private static final String BLOCK_ENTITY_TAG = "BlockEntityTag";

    private BlockEntityFunctions() {
    }

    // ---- copy_name

    /** {@code copy_name}: the block entity's or an entity's custom name. */
    static ItemStack copyName(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        String source = ModernLoot.string(fn, "source", "block_entity");
        if ("block_entity".equals(source)) {
            NBTTagCompound be = ctx.blockEntity();
            if (be != null && be.hasKey("CustomName", 8) && !be.getString("CustomName").isEmpty()) {
                stack.setStackDisplayName(plainName(be.getString("CustomName")));
            }
            return stack;
        }
        Entity e = ctx.entity(source);
        if (e != null && e.hasCustomName()) {
            stack.setStackDisplayName(e.getCustomNameTag());
        }
        return stack;
    }

    /** 1.13 on save a name as JSON text; 1.12.2 as the text itself. */
    private static String plainName(String name) {
        if (name.startsWith("{") || name.startsWith("\"")) {
            try {
                ITextComponent c = ITextComponent.Serializer.jsonToComponent(name);
                if (c != null) {
                    return c.getUnformattedText();
                }
            } catch (RuntimeException ignored) {
                // Not JSON after all.
            }
        }
        return name;
    }

    // ---- copy_nbt / copy_custom_data

    /** {@code copy_nbt} (1.14-1.20.4) and {@code copy_custom_data}: NBT paths from the source into the item's tag. */
    static ItemStack copyData(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        NBTTagCompound from = source(fn.get("source"), ctx);
        if (from == null || !fn.has("ops") || !fn.get("ops").isJsonArray()) {
            return stack;
        }
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        for (JsonElement e : fn.getAsJsonArray("ops")) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject op = e.getAsJsonObject();
            List<Seg> src = NbtPath.parse(ModernLoot.string(op, "source", ""));
            List<Seg> dst = NbtPath.parse(ModernLoot.string(op, "target", ""));
            if (src == null || dst == null || dst.isEmpty()) {
                ModernLoot.report("nbt path " + op);
                continue;
            }
            List<NBTBase> found = NbtPath.get(from, src);
            if (found.isEmpty()) {
                continue;
            }
            NbtPath.put(tag, dst, found, ModernLoot.string(op, "op", "replace"));
        }
        if (!tag.isEmpty()) {
            stack.setTagCompound(tag);
        }
        return stack;
    }

    /** @return the NBT a copy reads: the block entity, an entity (by context name), or null (command storage) */
    @Nullable
    private static NBTTagCompound source(@Nullable JsonElement source, ModernLoot.Context ctx) {
        String which = "block_entity";
        if (source != null && source.isJsonPrimitive()) {
            which = source.getAsString();
        } else if (source != null && source.isJsonObject()) {
            JsonObject o = source.getAsJsonObject();
            if (!"context".equals(ModernLoot.name(ModernLoot.string(o, "type", "context")))) {
                ModernLoot.report("copy source " + o);
                return null;
            }
            which = ModernLoot.string(o, "target", "block_entity");
        }
        if ("block_entity".equals(which)) {
            return ctx.blockEntity();
        }
        Entity e = ctx.entity(which);
        return e == null ? null : e.writeToNBT(new NBTTagCompound());
    }

    // ---- copy_components

    /**
     * {@code copy_components} from a block entity: the components 1.12.2 keeps on an item ({@code custom_name},
     * {@code container}, {@code lock}, {@code container_loot}, {@code banner_patterns}, {@code bees}), each under
     * {@code include} and not under {@code exclude}.
     */
    static ItemStack copyComponents(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        String source = ModernLoot.string(fn, "source", "block_entity");
        NBTTagCompound be = ctx.blockEntity();
        if (!"block_entity".equals(source) || be == null) {
            return stack;
        }
        List<String> include = names(fn.get("include"));
        List<String> exclude = names(fn.get("exclude"));
        for (String c : new String[] {"custom_name", "container", "lock", "container_loot", "banner_patterns", "bees"}) {
            if (include != null && !include.contains(c) || exclude != null && exclude.contains(c)) {
                continue;
            }
            switch (c) {
                case "custom_name":
                    if (be.hasKey("CustomName", 8) && !be.getString("CustomName").isEmpty()) {
                        stack.setStackDisplayName(plainName(be.getString("CustomName")));
                    }
                    break;
                case "container":
                    copyKey(be, stack, "Items");
                    break;
                case "lock":
                    copyKey(be, stack, "Lock");
                    break;
                case "container_loot":
                    copyKey(be, stack, "LootTable");
                    copyKey(be, stack, "LootTableSeed");
                    break;
                case "banner_patterns":
                    copyKey(be, stack, "Patterns");
                    break;
                default:
                    copyKey(be, stack, "Bees");
            }
        }
        return stack;
    }

    @Nullable
    private static List<String> names(@Nullable JsonElement e) {
        if (e == null || !e.isJsonArray()) {
            return null;
        }
        List<String> out = new ArrayList<String>();
        for (JsonElement n : e.getAsJsonArray()) {
            out.add(ModernLoot.name(n.getAsString()));
        }
        return out;
    }

    private static void copyKey(NBTTagCompound be, ItemStack stack, String key) {
        if (be.hasKey(key)) {
            stack.getOrCreateSubCompound(BLOCK_ENTITY_TAG).setTag(key, be.getTag(key).copy());
        }
    }

    // ---- containers

    /**
     * {@code set_contents}: each entry rolled once, its items into the container's slots in order (27 at most).
     * Bundles and crossbows' projectiles have no container 1.12.2 keeps: left as they are.
     */
    static ItemStack setContents(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        if (!container(fn)) {
            return stack;
        }
        List<ItemStack> items = new ArrayList<ItemStack>();
        for (JsonElement entry : fn.has("entries") && fn.get("entries").isJsonArray() ? fn.getAsJsonArray("entries") : new JsonArray()) {
            JsonObject pool = new JsonObject();
            pool.addProperty("rolls", 1);
            JsonArray one = new JsonArray();
            one.add(entry);
            pool.add("entries", one);
            JsonArray pools = new JsonArray();
            pools.add(pool);
            JsonObject table = new JsonObject();
            table.add("pools", pools);
            items.addAll(ModernLoot.roll(table, ctx));
        }
        NBTTagList list = new NBTTagList();
        if (bundle(fn)) {
            // As much as a bundle holds: 64 of what stacks to 64, one of what does not stack.
            float room = 1.0F;
            for (ItemStack item : items) {
                int fits = Math.min(item.getCount(), (int) (room * item.getMaxStackSize() + 0.001F));
                if (fits > 0) {
                    room -= fits / (float) item.getMaxStackSize();
                    item.setCount(fits);
                    list.appendTag(item.writeToNBT(new NBTTagCompound()));
                }
            }
            if (!stack.hasTagCompound()) {
                stack.setTagCompound(new NBTTagCompound());
            }
            stack.getTagCompound().setTag(BUNDLE, list);
            return stack;
        }
        for (int slot = 0; slot < items.size() && slot < 27; slot++) {
            NBTTagCompound s = items.get(slot).writeToNBT(new NBTTagCompound());
            s.setByte("Slot", (byte) slot);
            list.appendTag(s);
        }
        stack.getOrCreateSubCompound(BLOCK_ENTITY_TAG).setTag("Items", list);
        return stack;
    }

    /** {@code modify_contents}: the modifier on each item of the container; an item it removes leaves its slot. */
    static ItemStack modifyContents(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        boolean bundle = bundle(fn);
        NBTTagCompound be = bundle ? stack.getTagCompound() : stack.getSubCompound(BLOCK_ENTITY_TAG);
        String key = bundle ? BUNDLE : "Items";
        if (!container(fn) || be == null || !be.hasKey(key, 9) || !fn.has("modifier")) {
            return stack;
        }
        JsonElement m = fn.get("modifier");
        JsonArray modifier = m.isJsonArray() ? m.getAsJsonArray() : new JsonArray();
        if (m.isJsonObject()) {
            modifier.add(m);
        }
        NBTTagList old = be.getTagList(key, 10);
        NBTTagList out = new NBTTagList();
        for (int i = 0; i < old.tagCount(); i++) {
            NBTTagCompound s = old.getCompoundTagAt(i);
            ItemStack item = PackLootFunctions.functions(modifier, new ItemStack(s), ctx);
            if (item != null && !item.isEmpty()) {
                NBTTagCompound w = item.writeToNBT(new NBTTagCompound());
                if (!bundle) {
                    w.setByte("Slot", s.getByte("Slot"));
                }
                out.appendTag(w);
            }
        }
        be.setTag(key, out);
        return stack;
    }

    /** Where Tricky Trials' bundles keep their items (StandardComponents' {@code bundle_contents}). */
    private static final String BUNDLE = "BundleContents";

    private static boolean bundle(JsonObject fn) {
        return "bundle_contents".equals(ModernLoot.name(ModernLoot.string(fn, "component", "")));
    }

    /** 1.20.5's {@code component} or 1.14-1.20.4's block entity {@code type}: true for a container of slots. */
    private static boolean container(JsonObject fn) {
        String c = ModernLoot.name(ModernLoot.string(fn, "component", ModernLoot.string(fn, "type", "minecraft:container")));
        if ("charged_projectiles".equals(c)) {
            ModernLoot.report("contents of " + c);
            return false;
        }
        return true;
    }

    // ---- NBT paths

    /** One step of an NBT path: a key, then optionally {@code [n]} or {@code []}. */
    static final class Seg {
        @Nullable
        final String key;
        /** -1 for none, -2 for {@code []} (every element). */
        final int index;

        Seg(@Nullable String key, int index) {
            this.key = key;
            this.index = index;
        }
    }

    /** Today's NBT paths without compound filters: {@code a.b}, {@code "a b".c}, {@code Items[0]}, {@code Items[]}. */
    static final class NbtPath {

        private NbtPath() {
        }

        /** @return the steps, empty for the root, null for a path this reader does not take */
        @Nullable
        static List<Seg> parse(String path) {
            List<Seg> out = new ArrayList<Seg>();
            int i = 0;
            int n = path.length();
            if (n == 0 || "{}".equals(path)) {
                return out;
            }
            while (i < n) {
                String key = null;
                if (path.charAt(i) == '"') {
                    int end = path.indexOf('"', i + 1);
                    if (end < 0) {
                        return null;
                    }
                    key = path.substring(i + 1, end);
                    i = end + 1;
                } else if (path.charAt(i) != '[') {
                    int start = i;
                    while (i < n && path.charAt(i) != '.' && path.charAt(i) != '[') {
                        if (path.charAt(i) == '{') {
                            return null;
                        }
                        i++;
                    }
                    key = path.substring(start, i);
                }
                if (key != null) {
                    out.add(new Seg(key, -1));
                }
                while (i < n && path.charAt(i) == '[') {
                    int end = path.indexOf(']', i);
                    if (end < 0) {
                        return null;
                    }
                    String inner = path.substring(i + 1, end).trim();
                    int index;
                    if (inner.isEmpty()) {
                        index = -2;
                    } else {
                        try {
                            index = Integer.parseInt(inner);
                        } catch (NumberFormatException e) {
                            return null;
                        }
                    }
                    out.add(new Seg(null, index));
                    i = end + 1;
                }
                if (i < n && path.charAt(i) == '.') {
                    i++;
                }
            }
            return out;
        }

        static List<NBTBase> get(NBTTagCompound root, List<Seg> path) {
            List<NBTBase> at = new ArrayList<NBTBase>(Collections.singletonList(root));
            for (Seg s : path) {
                List<NBTBase> next = new ArrayList<NBTBase>();
                for (NBTBase b : at) {
                    if (s.key != null) {
                        if (b instanceof NBTTagCompound && ((NBTTagCompound) b).hasKey(s.key)) {
                            next.add(((NBTTagCompound) b).getTag(s.key));
                        }
                    } else if (b instanceof NBTTagList) {
                        NBTTagList l = (NBTTagList) b;
                        if (s.index == -2) {
                            for (int k = 0; k < l.tagCount(); k++) {
                                next.add(l.get(k));
                            }
                        } else {
                            int k = s.index < 0 ? l.tagCount() + s.index : s.index;
                            if (k >= 0 && k < l.tagCount()) {
                                next.add(l.get(k));
                            }
                        }
                    }
                }
                at = next;
            }
            return at;
        }

        /** Writes the values at a path of keys ({@code replace}: the last value; {@code append}; {@code merge}). */
        static void put(NBTTagCompound root, List<Seg> path, List<NBTBase> values, String op) {
            NBTTagCompound at = root;
            for (int k = 0; k < path.size() - 1; k++) {
                Seg s = path.get(k);
                if (s.key == null) {
                    ModernLoot.report("nbt target with an index");
                    return;
                }
                if (!at.hasKey(s.key, 10)) {
                    at.setTag(s.key, new NBTTagCompound());
                }
                at = at.getCompoundTag(s.key);
            }
            Seg last = path.get(path.size() - 1);
            if (last.key == null) {
                ModernLoot.report("nbt target with an index");
                return;
            }
            switch (op) {
                case "append": {
                    NBTTagList list = at.getTag(last.key) instanceof NBTTagList ? (NBTTagList) at.getTag(last.key) : new NBTTagList();
                    for (NBTBase v : values) {
                        if (list.tagCount() == 0 || list.getTagType() == v.getId()) {
                            list.appendTag(v.copy());
                        }
                    }
                    at.setTag(last.key, list);
                    return;
                }
                case "merge": {
                    NBTBase v = values.get(values.size() - 1);
                    if (v instanceof NBTTagCompound && at.hasKey(last.key, 10)) {
                        at.getCompoundTag(last.key).merge((NBTTagCompound) v);
                    } else {
                        at.setTag(last.key, v.copy());
                    }
                    return;
                }
                default:
                    at.setTag(last.key, values.get(values.size() - 1).copy());
            }
        }
    }
}
