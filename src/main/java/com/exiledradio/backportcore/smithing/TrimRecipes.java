package com.exiledradio.backportcore.smithing;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.duplicate.DuplicateBlocks;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.mcfunction.PackText;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The smithing table's trim recipes as a recipe viewer lists them (JEI's and HEI's Smithing page): every pattern with
 * a template, every trimmable armor piece, and every material with the items that make it. No viewer classes here,
 * so the lists can be checked on a server.
 *
 * <p>A material's items: its own ingredient ({@link ArmorTrims.Material#examples}), and for a data pack's 1.21.5+
 * material, which names no ingredient, the items the pack's own files give its {@code provides_trim_material}
 * component: a function line ({@code execute if items ... blaze_rod run item modify ... provides_trim_material} as
 * Color Splash writes it, or {@code give}/{@code item replace} with {@code blaze_rod[provides_trim_material=...]}),
 * a recipe's result, or a loot table's item with {@code set_components}. Each is shown carrying the component, as
 * the table takes it. A material no file gives to an item this game has is left out.
 *
 * <p>Read on first use, then again after the trim registry ({@code PackTrims}) or the functions load again
 * ({@code /reload}, a world starting): {@link #generation} tells a viewer the lists changed.
 *
 * @since 1.9.0
 */
public final class TrimRecipes {

    /** A material id in a component: {@code "minecraft:provides_trim_material":"x:y"} or {@code provides_trim_material="x:y"}. */
    private static final Pattern PROVIDES = Pattern.compile("provides_trim_material\"?\\s*[:=]\\s*\"?([a-z0-9_.\\-]+(?::[a-z0-9_.\\-/]+)?)");
    /** An item stack argument carrying the component: {@code blaze_rod[...provides_trim_material=...]}. */
    private static final Pattern STACK = Pattern.compile("(?<![\\w:#*.@\\-/])((?:[a-z0-9_.\\-]+:)?[a-z0-9_.\\-/]+)\\[([^\\]]*provides_trim_material[^\\]]*)\\]");
    /** {@code if items entity <target> <slot> <item>} / {@code if items block <x> <y> <z> <slot> <item>}. */
    private static final Pattern IF_ITEMS = Pattern.compile("\\bif items (?:entity (?:@[a-z](?:\\[[^\\]]*\\])?|\\S+)|block \\S+ \\S+ \\S+) \\S+ "
            + "((?:[a-z0-9_.\\-]+:)?[a-z0-9_.\\-/]+)(?=[\\s\\[])");

    private static int generation;
    @Nullable
    private static Map<String, List<ItemStack>> packItems;
    @Nullable
    private static List<ItemStack> armor;

    private TrimRecipes() {
    }

    /** One step of a trim page: what each slot holds. */
    public static final class Combination {
        public final ArmorTrims.Pattern pattern;
        public final ArmorTrims.Material material;
        public final ItemStack template;
        public final ItemStack base;
        public final ItemStack addition;
        public final ItemStack result;

        Combination(ArmorTrims.Pattern pattern, ArmorTrims.Material material, ItemStack template, ItemStack base,
                    ItemStack addition, ItemStack result) {
            this.pattern = pattern;
            this.material = material;
            this.template = template;
            this.base = base;
            this.addition = addition;
            this.result = result;
        }
    }

    /** The trim registry or the packs' functions loaded again: the lists are read again on next use. */
    public static synchronized void forget() {
        packItems = null;
        armor = null;
        generation++;
    }

    /** @return a number that changes whenever the lists may have changed */
    public static synchronized int generation() {
        return generation;
    }

    /** @return every pattern that has a template, in registration order */
    public static List<ArmorTrims.Pattern> patterns() {
        List<ArmorTrims.Pattern> out = new ArrayList<ArmorTrims.Pattern>();
        for (ArmorTrims.Pattern p : ArmorTrims.patterns()) {
            if (p.template() != null) {
                out.add(p);
            }
        }
        return out;
    }

    /** @return every material some item in this game makes, in registration order (the backports', then packs') */
    public static List<ArmorTrims.Material> materials() {
        List<ArmorTrims.Material> out = new ArrayList<ArmorTrims.Material>();
        for (ArmorTrims.Material m : ArmorTrims.materials()) {
            if (!items(m).isEmpty()) {
                out.add(m);
            }
        }
        return out;
    }

    /** @return the items that make this material on the table, one of each: its ingredient, then what packs give it */
    public static List<ItemStack> items(ArmorTrims.Material m) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack s : m.examples()) {
            if (!s.isEmpty()) {
                ItemStack c = s.copy();
                c.setCount(1);
                out.add(c);
            }
        }
        List<ItemStack> fromPacks = packItems().get(m.id.toString());
        if (fromPacks != null) {
            for (ItemStack s : fromPacks) {
                out.add(s.copy());
            }
        }
        return out;
    }

    /**
     * @return the materials this stack is an item of: the one it makes (its component or ingredient), else those a
     *         pack gives this item to (a plain blaze rod, which Color Splash turns into its blaze material)
     */
    public static List<ArmorTrims.Material> materialsOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return Collections.emptyList();
        }
        List<ArmorTrims.Material> shown = materials();
        ArmorTrims.Material own = ArmorTrims.material(stack);
        if (own != null) {
            return shown.contains(own) ? Collections.singletonList(own) : Collections.emptyList();
        }
        List<ArmorTrims.Material> out = new ArrayList<ArmorTrims.Material>();
        for (ArmorTrims.Material m : shown) {
            for (ItemStack s : items(m)) {
                if (sameItem(s, stack)) {
                    out.add(m);
                    break;
                }
            }
        }
        return out;
    }

    /**
     * Every armor piece the table trims, in item registry order (1.20's {@code trimmable_armor}, with other mods'
     * armor after it). The hidden half of a duplicated pair is left out.
     */
    public static List<ItemStack> armor() {
        synchronized (TrimRecipes.class) {
            if (armor != null) {
                return new ArrayList<ItemStack>(armor);
            }
        }
        Set<Item> hidden = DuplicateBlocks.hiddenItems();
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (Item item : ForgeRegistries.ITEMS) {
            if (!(item instanceof ItemArmor) || hidden.contains(item)) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            try {
                if (ArmorTrims.isTrimmable(stack)) {
                    out.add(stack);
                }
            } catch (RuntimeException e) {
                BackportCore.LOGGER.debug("Trim recipes: skipped {}", item.getRegistryName(), e);
            }
        }
        synchronized (TrimRecipes.class) {
            armor = out;
        }
        return new ArrayList<ItemStack>(out);
    }

    /** @return what the table makes of these, or the trimmed base if the table takes none of them (never empty) */
    public static ItemStack result(ArmorTrims.Pattern pattern, ArmorTrims.Material material, ItemStack base, ItemStack addition) {
        Item t = pattern.template();
        SmithingTemplates.Result r = t == null ? null : SmithingTemplates.find(new ItemStack(t), base, addition);
        return r != null ? r.result() : ArmorTrims.apply(base, pattern, material);
    }

    /** @return how many steps a page of these bases and materials has: every base in every material */
    public static int size(List<ItemStack> bases, List<ArmorTrims.Material> materials) {
        return bases.size() * materials.size();
    }

    /**
     * Step {@code index} of a pattern's page: base {@code index mod n}, in material {@code (round + base) mod m}
     * (round = {@code index / n}), so each second shows another piece in another material and a full round of
     * {@link #size} steps shows every pairing once. The addition is the focused stack when it makes that material,
     * else the material's items in turn (those of the focused item first: a looked-up plain blaze rod shows as the
     * blaze rod carrying the component).
     */
    public static Combination combination(ArmorTrims.Pattern pattern, List<ItemStack> bases, List<ArmorTrims.Material> materials,
                                          @Nullable ItemStack focus, int index) {
        int n = bases.size();
        int round = index / n;
        int b = index % n;
        ArmorTrims.Material m = materials.get((round + b) % materials.size());
        ItemStack add = null;
        if (focus != null && !focus.isEmpty() && ArmorTrims.material(focus) == m) {
            add = focus.copy();
            add.setCount(1);
        } else {
            List<ItemStack> items = items(m);
            if (focus != null) {
                List<ItemStack> same = new ArrayList<ItemStack>();
                for (ItemStack s : items) {
                    if (sameItem(s, focus)) {
                        same.add(s);
                    }
                }
                if (!same.isEmpty()) {
                    items = same;
                }
            }
            if (!items.isEmpty()) {
                add = items.get(round % items.size());
            }
        }
        if (add == null) {
            add = ItemStack.EMPTY;
        }
        ItemStack base = bases.get(b);
        Item t = pattern.template();
        ItemStack template = t == null ? ItemStack.EMPTY : new ItemStack(t);
        return new Combination(pattern, m, template, base, add, result(pattern, m, base, add));
    }

    static boolean sameItem(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && (!a.getHasSubtypes() || a.getMetadata() == b.getMetadata());
    }

    // ---- the items packs give each material

    /** @return material id ({@link ArmorTrims.Material#id}) to the items pack files give it */
    static synchronized Map<String, List<ItemStack>> packItems() {
        if (packItems == null) {
            Map<String, List<ItemStack>> found = new LinkedHashMap<String, List<ItemStack>>();
            try {
                scan(found);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.error("Trim recipes: could not read the data packs' trim material items.", e);
            }
            packItems = found;
        }
        return packItems;
    }

    private static void scan(Map<String, List<ItemStack>> out) {
        for (String text : PackText.topTexts(new String[] {"functions", "function"}, ".mcfunction").values()) {
            for (String line : text.split("\r?\n|\r")) {
                if (line.contains("provides_trim_material")) {
                    line(line.trim(), out);
                }
            }
        }
        for (PackFiles.Found f : PackFiles.all(new String[] {"recipe", "recipes"}).values()) {
            json(f.json, f.format, out);
        }
        for (PackFiles.Found f : PackFiles.all(new String[] {"loot_table", "loot_tables"}).values()) {
            json(f.json, f.format, out);
        }
    }

    /** One function line: an item stack argument with the component, or {@code if items <item> ... item modify} it. */
    static void line(String line, Map<String, List<ItemStack>> out) {
        if (line.startsWith("#")) {
            return;
        }
        boolean stackForm = false;
        Matcher s = STACK.matcher(line);
        while (s.find()) {
            Matcher p = PROVIDES.matcher(s.group(2));
            if (p.find()) {
                add(out, s.group(1), p.group(1), null);
                stackForm = true;
            }
        }
        if (stackForm) {
            return;
        }
        Matcher i = IF_ITEMS.matcher(line);
        if (i.find()) {
            Matcher p = PROVIDES.matcher(line);
            if (p.find(i.end())) {
                add(out, i.group(1), p.group(1), null);
            }
        }
    }

    /** A recipe's result or a loot table's item entry that carries the component, anywhere in the file. */
    private static void json(JsonElement e, @Nullable PackFormat format, Map<String, List<ItemStack>> out) {
        if (e == null) {
            return;
        }
        if (e.isJsonArray()) {
            for (JsonElement c : e.getAsJsonArray()) {
                json(c, format, out);
            }
            return;
        }
        if (!e.isJsonObject()) {
            return;
        }
        JsonObject o = e.getAsJsonObject();
        String material = provided(o.get("components"));
        String item = string(o, "id", string(o, "item", null));
        if (material != null && item != null) {
            add(out, item, material, format);
        }
        String type = string(o, "type", "");
        if (type.endsWith("item") && o.has("name") && o.get("functions") instanceof JsonArray) {
            for (JsonElement fn : o.getAsJsonArray("functions")) {
                if (fn.isJsonObject() && string(fn.getAsJsonObject(), "function", "").endsWith("set_components")) {
                    String m = provided(fn.getAsJsonObject().get("components"));
                    if (m != null) {
                        add(out, o.get("name").getAsString(), m, format);
                    }
                }
            }
        }
        for (Map.Entry<String, JsonElement> c : o.entrySet()) {
            if (c.getValue().isJsonObject() || c.getValue().isJsonArray()) {
                json(c.getValue(), format, out);
            }
        }
    }

    @Nullable
    private static String provided(@Nullable JsonElement components) {
        if (components == null || !components.isJsonObject()) {
            return null;
        }
        JsonObject c = components.getAsJsonObject();
        JsonElement v = c.has(ArmorTrims.PROVIDES_MATERIAL) ? c.get(ArmorTrims.PROVIDES_MATERIAL) : c.get("provides_trim_material");
        return v != null && v.isJsonPrimitive() ? v.getAsString() : null;
    }

    @Nullable
    private static String string(JsonObject o, String key, @Nullable String fallback) {
        JsonElement v = o.get(key);
        return v != null && v.isJsonPrimitive() ? v.getAsString() : fallback;
    }

    /** Records {@code item} carrying material {@code id}, if both are in this game. */
    private static void add(Map<String, List<ItemStack>> out, String item, String id, @Nullable PackFormat format) {
        if (item.startsWith("#") || "*".equals(item)) {
            return;
        }
        ArmorTrims.Material m = ArmorTrims.materialById(Components.full(id));
        ItemStack s = ModernLoot.item(item, format);
        if (m == null || s.isEmpty()) {
            return;
        }
        s = s.copy();
        s.setCount(1);
        JsonObject c = new JsonObject();
        c.addProperty(ArmorTrims.PROVIDES_MATERIAL, id);
        s = Components.apply(s, c, null);
        if (s.isEmpty() || ArmorTrims.material(s) != m) {
            return;
        }
        List<ItemStack> list = out.computeIfAbsent(m.id.toString(), k -> new ArrayList<ItemStack>());
        for (ItemStack have : list) {
            if (sameItem(have, s)) {
                return;
            }
        }
        list.add(s);
    }
}
