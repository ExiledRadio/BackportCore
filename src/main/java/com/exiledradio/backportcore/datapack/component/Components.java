package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Item data components (1.20.5+) and the item NBT of 1.13-1.20.4, as 1.12.2 item NBT and back. Loot, recipes and
 * advancements read item data through here, and commands will.
 *
 * <ul>
 * <li>{@link #apply(ItemStack, JsonObject, PackFormat)}: a components map (or patch: {@code "!id"} takes one off) onto
 * a stack. JSON or NBT ({@link #apply(ItemStack, NBTTagCompound, PackFormat)}), keys with or without
 * {@code minecraft:}, each component in any of the shapes it had since 1.20.5;</li>
 * <li>{@link #stack(JsonElement, PackFormat)} / {@link #stack(NBTTagCompound, PackFormat)}: a whole item stack of any
 * version: 1.20.5's {@code {id, count, components}}, 1.13-1.20.4's {@code {item|id, count|Count, nbt|tag}}, 1.12.2's own;</li>
 * <li>{@link #applyOldTag}: 1.13-1.20.4 item NBT ({@code set_nbt}, {@code nbt} tests) as 1.12.2's;</li>
 * <li>{@link #encode} / {@link #encodeStack}: a 1.12.2 stack as today's components (26.x shapes);</li>
 * <li>{@link #matches} (an item predicate's {@code components}: exact) and {@link #matchesPredicates} (its
 * {@code predicates}: the sub-predicates).</li>
 * </ul>
 *
 * <p>The 1.12.2 side of a component is what the family already saves: {@code tag.Trim} (Core's {@code ArmorTrims}),
 * {@code tag.instrument} (Wild Update's goat horns), {@code BlockEntityTag.sherds} (Trails &amp; Tales' pots),
 * {@code tag.BundleContents} (Tricky Trials), the ominous bottle's metadata, {@code tag.Effects} (suspicious stew).
 * Nothing is re-saved. A component 1.12.2 has no place for goes into the {@code BCComponents} compound of the item's
 * tag ({@link #BAG}), as its value, so it survives and {@link #encode} gives it back.
 *
 * <p>Mods add or replace a component's mapping with {@link #register}.
 *
 * @since 1.9.0
 */
public final class Components {

    /** The tag compound that keeps components 1.12.2 has no place for, by full id. */
    public static final String BAG = "BCComponents";

    /** 1.20.5: components replace the item tag. */
    public static final PackFormat COMPONENTS = PackFormat.of(41);
    /** 1.21.5: text is NBT/JSON text, not a JSON string; enchantments and modifiers lose their wrappers. */
    public static final PackFormat INLINE_TEXT = PackFormat.of(71);

    private static final Map<String, Component> MAPPED = new LinkedHashMap<String, Component>();
    private static final Set<String> REPORTED = Collections.synchronizedSet(new HashSet<String>());

    /**
     * Components only the client's tooltip or rendering sees, or that 1.12.2's own items never carry: an exact
     * {@code components} test leaves them out rather than fail on every 1.12.2 stack.
     */
    private static final Set<String> UNTESTED = new HashSet<String>(Arrays.asList(
            "minecraft:rarity", "minecraft:max_stack_size", "minecraft:hide_additional_tooltip", "minecraft:hide_tooltip",
            "minecraft:tooltip_display", "minecraft:item_model", "minecraft:tooltip_style", "minecraft:enchantable",
            "minecraft:repairable", "minecraft:enchantment_glint_override", "minecraft:break_sound"));

    static {
        StandardComponents.registerAll();
    }

    private Components() {
    }

    // ---- the mapping of one component

    /** What reading a component needs: the pack's format (null: today's), for shapes that changed. */
    public static final class Context {

        @Nullable
        public final PackFormat format;

        public Context(@Nullable PackFormat format) {
            this.format = format;
        }

        /** @return true when the pack is 1.21.5 or later, where text is inline (null format: today's, so true) */
        public boolean inlineText() {
            return this.format == null || !INLINE_TEXT.isAfter(this.format);
        }
    }

    /** One component's 1.12.2 side. */
    public interface Component {

        /**
         * Writes the component onto the stack.
         *
         * @return the stack, or another one when 1.12.2 needs another item for it (an arrow with a potion is a tipped
         *         arrow)
         */
        ItemStack write(ItemStack stack, JsonElement value, Context ctx);

        /** Takes the component off ({@code "!id"} in a patch). */
        void remove(ItemStack stack);

        /** @return the stack's value of the component in today's shape, or null when it has none */
        @Nullable
        JsonElement read(ItemStack stack);
    }

    /**
     * Maps a component to 1.12.2 NBT in place of Core's mapping or the {@link #BAG}. Register from pre-init.
     *
     * @param id the component's id ({@code minecraft:} when left out)
     */
    public static synchronized void register(String id, Component component) {
        MAPPED.put(full(id), component);
    }

    /** @return true when Core or a mod maps the component to 1.12.2's own NBT (else it goes to the {@link #BAG}) */
    public static synchronized boolean maps(String id) {
        return MAPPED.containsKey(full(id));
    }

    @Nullable
    static synchronized Component get(String id) {
        return MAPPED.get(id);
    }

    static synchronized Map<String, Component> all() {
        return new LinkedHashMap<String, Component>(MAPPED);
    }

    // ---- decoding

    /**
     * Writes a components map (or patch) onto a stack.
     *
     * @return the stack (maybe another one, see {@link Component#write}); EMPTY stays EMPTY
     */
    public static ItemStack apply(ItemStack stack, JsonObject components, @Nullable PackFormat format) {
        if (stack.isEmpty()) {
            return stack;
        }
        Context ctx = new Context(format);
        for (Map.Entry<String, JsonElement> e : components.entrySet()) {
            String key = e.getKey();
            boolean removal = key.startsWith("!");
            String id = full(removal ? key.substring(1) : key);
            Component c = get(id);
            if (removal) {
                if (c != null) {
                    c.remove(stack);
                } else {
                    unbag(stack, id);
                    if (StandardComponents.wornByDefault(id, stack)) {
                        bag(stack, "!" + id, new JsonObject());
                    }
                }
                continue;
            }
            if (c != null) {
                try {
                    stack = c.write(stack, e.getValue(), ctx);
                } catch (RuntimeException ex) {
                    report(id + " value " + e.getValue() + " (" + ex + ")");
                }
            } else {
                unbag(stack, "!" + id);
                bag(stack, id, e.getValue());
            }
            if (stack.isEmpty()) {
                return stack;
            }
        }
        return stack;
    }

    /** {@link #apply(ItemStack, JsonObject, PackFormat)} for components in NBT (structure files, SNBT). */
    public static ItemStack apply(ItemStack stack, NBTTagCompound components, @Nullable PackFormat format) {
        JsonObject json = new JsonObject();
        for (String key : components.getKeySet()) {
            String id = full(key.startsWith("!") ? key.substring(1) : key);
            // Raw NBT stays SNBT, so its byte and short types survive.
            json.add(key, RAW_NBT.contains(id) && components.getTag(key) instanceof NBTTagCompound
                    ? new JsonPrimitive(components.getTag(key).toString()) : Nbt.toJson(components.getTag(key)));
        }
        return apply(stack, json, format);
    }

    /** Components whose value is raw NBT: read back as SNBT strings and compared as NBT. */
    static final Set<String> RAW_NBT = new HashSet<String>(Arrays.asList(
            "minecraft:custom_data", "minecraft:block_entity_data", "minecraft:entity_data", "minecraft:bucket_entity_data"));

    /**
     * A whole stack, as any version writes one: an id string; {@code {id|item, count|Count, components}};
     * {@code {item|id, count|Count, nbt|tag}} (1.13-1.20.4, the tag as SNBT or an object); 1.12.2's {@code data}.
     *
     * @return the stack, or EMPTY when its item is not in this game
     */
    public static ItemStack stack(@Nullable JsonElement json, @Nullable PackFormat format) {
        if (json == null || json.isJsonNull()) {
            return ItemStack.EMPTY;
        }
        if (json.isJsonPrimitive()) {
            ItemStack s = ModernLoot.item(json.getAsString(), format);
            return s.isEmpty() ? s : s.copy();
        }
        JsonObject o = json.getAsJsonObject();
        String id = ModernLoot.string(o, "id", ModernLoot.string(o, "item", ""));
        ItemStack s = id.isEmpty() ? ItemStack.EMPTY : ModernLoot.item(id, format);
        if (s.isEmpty()) {
            return ItemStack.EMPTY;
        }
        s = s.copy();
        if (o.has("data")) {
            s.setItemDamage(o.get("data").getAsInt());
        }
        int count = o.has("count") ? o.get("count").getAsInt() : o.has("Count") ? o.get("Count").getAsInt() : 1;
        s.setCount(Math.max(1, count));
        JsonElement old = o.has("nbt") ? o.get("nbt") : o.get("tag");
        if (old != null && !old.isJsonNull()) {
            NBTTagCompound tag = Nbt.compound(old);
            if (tag != null) {
                s = applyOldTag(s, tag, format);
            } else {
                report("item nbt that does not read: " + old);
            }
        }
        if (o.has("components") && o.get("components").isJsonObject()) {
            s = apply(s, o.getAsJsonObject("components"), format);
        }
        return s;
    }

    /**
     * A stack in NBT: 1.20.5's {@code {id, count, components}}, 1.13-1.20.4's {@code {id, Count, tag}}, or 1.12.2's
     * own {@code {id, Count, Damage, tag}} (read as it is).
     *
     * @return the stack, or EMPTY when its item is not in this game
     */
    public static ItemStack stack(NBTTagCompound nbt, @Nullable PackFormat format) {
        if (nbt.hasKey("Damage", Constants.NBT.TAG_ANY_NUMERIC) && nbt.hasKey("Count")) {
            // 1.12.2's own stack.
            return new ItemStack(nbt);
        }
        String id = nbt.getString("id");
        ItemStack s = id.isEmpty() ? ItemStack.EMPTY : ModernLoot.item(id, format);
        if (s.isEmpty()) {
            return ItemStack.EMPTY;
        }
        s = s.copy();
        int count = nbt.hasKey("count") ? nbt.getInteger("count") : nbt.hasKey("Count") ? nbt.getByte("Count") : 1;
        s.setCount(Math.max(1, count));
        if (nbt.hasKey("tag", Constants.NBT.TAG_COMPOUND)) {
            s = applyOldTag(s, nbt.getCompoundTag("tag"), format);
        }
        if (nbt.hasKey("components", Constants.NBT.TAG_COMPOUND)) {
            s = apply(s, nbt.getCompoundTag("components"), format);
        }
        return s;
    }

    /**
     * Merges 1.13-1.20.4 item NBT into a stack as 1.12.2 keeps it: {@code Damage} to metadata, text names and lore,
     * enchantments by id, attribute names and int-array UUIDs, banner colors by color id, container items, sherds,
     * trims, 1.20.2's potion and stew effects. Keys 1.12.2 reads as they are stay as they are, so 1.12.2 NBT passes
     * through unchanged.
     */
    public static ItemStack applyOldTag(ItemStack stack, NBTTagCompound tag, @Nullable PackFormat format) {
        return OldTag.apply(stack, tag.copy(), new Context(format));
    }

    // ---- encoding

    /** @return the stack's components in today's shapes, as an object (empty for a plain stack) */
    public static JsonObject encode(ItemStack stack) {
        JsonObject out = new JsonObject();
        if (stack.isEmpty()) {
            return out;
        }
        for (Map.Entry<String, Component> e : all().entrySet()) {
            JsonElement v = e.getValue().read(stack);
            if (v != null) {
                out.add(e.getKey(), v);
            }
        }
        NBTTagCompound bag = bagOf(stack);
        if (bag != null) {
            for (String key : bag.getKeySet()) {
                if (!out.has(key)) {
                    out.add(key, Nbt.toJson(bag.getTag(key)));
                }
            }
        }
        return out;
    }

    /** @return {@code {id, count, components}} as 1.20.5 on write a stack; the id is today's */
    public static JsonObject encodeStack(ItemStack stack) {
        JsonObject out = new JsonObject();
        out.addProperty("id", StandardComponents.modernId(stack));
        out.addProperty("count", stack.getCount());
        JsonObject c = encode(stack);
        if (c.size() > 0) {
            out.add("components", c);
        }
        return out;
    }

    // ---- tests

    /**
     * An item predicate's {@code components}: the stack has each component with exactly that value, both read back
     * through 1.12.2 so the same thing compares equal. A component only the tooltip sees is left out; one with no
     * 1.12.2 place compares with the {@link #BAG}, and with none there the test fails (logged once).
     */
    public static boolean matches(ItemStack stack, JsonObject components, @Nullable PackFormat format) {
        for (Map.Entry<String, JsonElement> e : components.entrySet()) {
            String id = full(e.getKey());
            Component c = get(id);
            if (c == null) {
                NBTTagCompound bag = bagOf(stack);
                if (bag != null && bag.hasKey(id)) {
                    if (!Nbt.toJson(bag.getTag(id)).equals(Nbt.normalize(e.getValue()))) {
                        return false;
                    }
                    continue;
                }
                if (UNTESTED.contains(id)) {
                    continue;
                }
                report("test of component " + id);
                return false;
            }
            if (UNTESTED.contains(id)) {
                continue;
            }
            ItemStack blank = stack.isEmpty() ? ItemStack.EMPTY : new ItemStack(stack.getItem(), 1, stack.getMetadata());
            JsonElement want;
            try {
                want = blank.isEmpty() ? null : c.read(c.write(blank, e.getValue(), new Context(format)));
            } catch (RuntimeException ex) {
                report(id + " value " + e.getValue() + " (" + ex + ")");
                return false;
            }
            JsonElement have = stack.isEmpty() ? null : c.read(stack);
            if (have == null && !stack.isEmpty()) {
                have = StandardComponents.prototype(id, stack);
            }
            if (want != null && have != null && RAW_NBT.contains(id)) {
                if (!Objects.equals(nbt(want), nbt(have))) {
                    return false;
                }
                continue;
            }
            if (want == null ? have != null : !want.equals(have)) {
                return false;
            }
        }
        return true;
    }

    /**
     * An item predicate's {@code predicates} (1.20.5+): {@code damage}, {@code enchantments},
     * {@code stored_enchantments}, {@code potion_contents}, {@code custom_data}, {@code container},
     * {@code bundle_contents}, {@code firework_explosion}, {@code fireworks}, {@code writable_book_content},
     * {@code written_book_content}, {@code attribute_modifiers}, {@code trim}, {@code jukebox_playable}. Another one
     * fails the test (logged once).
     */
    public static boolean matchesPredicates(ItemStack stack, JsonObject predicates, @Nullable PackFormat format) {
        for (Map.Entry<String, JsonElement> e : predicates.entrySet()) {
            if (!SubPredicates.test(full(e.getKey()), e.getValue(), stack, new Context(format))) {
                return false;
            }
        }
        return true;
    }

    // ---- one component, for what draws a stack by its components. Since 1.9.0.

    /** @return today's id of the stack's item ({@code minecraft:diamond_sword}) */
    public static String modernId(ItemStack stack) {
        return StandardComponents.modernId(stack);
    }

    /** @return the stack's own value of component {@code id} in today's shape, or null when it sets none */
    @Nullable
    public static JsonElement value(ItemStack stack, String id) {
        if (stack.isEmpty()) {
            return null;
        }
        String full = full(id);
        Component c = get(full);
        JsonElement v = c == null ? null : c.read(stack);
        if (v == null) {
            NBTTagCompound bag = bagOf(stack);
            v = bag != null && bag.hasKey(full) ? Nbt.toJson(bag.getTag(full)) : null;
        }
        return v;
    }

    /** @return whether the stack's patch takes component {@code id} off its item ({@code "!id"}) */
    public static boolean removed(ItemStack stack, String id) {
        NBTTagCompound bag = bagOf(stack);
        return bag != null && bag.hasKey("!" + full(id));
    }

    /** @return today's id of a registered trim pattern or material: a family mod's copy of a vanilla one under {@code minecraft:} */
    public static String trimId(ResourceLocation registered) {
        return StandardComponents.vanillaTrim(registered.toString());
    }

    /** @return the kept component {@code id} as it lies in the {@link #BAG} (one tag lookup), or null */
    @Nullable
    public static NBTBase kept(ItemStack stack, String id) {
        NBTTagCompound bag = bagOf(stack);
        return bag == null ? null : bag.getTag(id);
    }

    /** @return the stack's value of component {@code id}, else its item's own where Core knows it, or null */
    @Nullable
    public static JsonElement valueOrDefault(ItemStack stack, String id) {
        JsonElement v = value(stack, id);
        return v != null || stack.isEmpty() || removed(stack, id) ? v : StandardComponents.prototype(full(id), stack);
    }

    // ---- the bag

    static void bag(ItemStack stack, String id, JsonElement value) {
        NBTTagCompound tag = tag(stack);
        NBTTagCompound bag = tag.getCompoundTag(BAG);
        bag.setTag(id, Nbt.fromJson(value));
        tag.setTag(BAG, bag);
    }

    static void unbag(ItemStack stack, String id) {
        NBTTagCompound bag = bagOf(stack);
        if (bag != null) {
            bag.removeTag(id);
            if (bag.getKeySet().isEmpty()) {
                stack.getTagCompound().removeTag(BAG);
            }
        }
    }

    @Nullable
    static NBTTagCompound bagOf(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasKey(BAG, Constants.NBT.TAG_COMPOUND) ? tag.getCompoundTag(BAG) : null;
    }

    // ---- helpers

    /** A number as JSON that keeps its NBT type when it is read back ({@code 1b} stays a byte). Since 1.9.0. */
    public static JsonPrimitive number(NBTPrimitive n) {
        return Nbt.number(n);
    }

    /** @return item NBT written as SNBT (a string) or as a JSON object; null when it does not read */
    @Nullable
    public static NBTTagCompound nbt(JsonElement json) {
        return Nbt.compound(json);
    }

    static NBTTagCompound tag(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        return stack.getTagCompound();
    }

    /** @return {@code minecraft:x} for {@code x}, lower case */
    public static String full(String id) {
        String s = id.trim().toLowerCase(Locale.ROOT);
        return ResourceIds.full(s);
    }

    /** @return SNBT or a JSON string as a compound, or null when it does not read */
    @Nullable
    static NBTTagCompound snbt(String s) {
        try {
            return JsonToNBT.getTagFromJson(doubleQuoted(s));
        } catch (NBTException e) {
            return null;
        }
    }

    /**
     * 1.14's SNBT allows single-quoted strings ({@code Name:'{"text":"x"}'}); 1.12.2's parser reads only double
     * quotes. @return the SNBT with each single-quoted string double-quoted
     */
    static String doubleQuoted(String s) {
        if (s.indexOf('\'') < 0) {
            return s;
        }
        StringBuilder out = new StringBuilder(s.length() + 16);
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '"') {
                // A double-quoted string: copied as it is.
                int j = i + 1;
                while (j < s.length() && s.charAt(j) != '"') {
                    j += s.charAt(j) == '\\' ? 2 : 1;
                }
                out.append(s, i, Math.min(j + 1, s.length()));
                i = j + 1;
            } else if (c == '\'') {
                out.append('"');
                int j = i + 1;
                while (j < s.length() && s.charAt(j) != '\'') {
                    char d = s.charAt(j);
                    if (d == '\\' && j + 1 < s.length()) {
                        d = s.charAt(++j);
                    }
                    if (d == '"' || d == '\\') {
                        out.append('\\');
                    }
                    out.append(d);
                    j++;
                }
                out.append('"');
                i = j + 1;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    /** @return a JSON string's value, parsed */
    static JsonElement parse(String s) {
        return new JsonParser().parse(s);
    }

    static void report(String what) {
        if (REPORTED.add(what)) {
            BackportCore.LOGGER.info("Data pack item components: {} is not read on 1.12.2.", what);
        }
    }
}
