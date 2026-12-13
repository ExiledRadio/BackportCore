package com.exiledradio.backportcore.recipe;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.tag.ItemTag;
import com.exiledradio.backportcore.tag.Tags;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntComparators;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.client.util.RecipeItemHelper;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import net.minecraftforge.registries.IForgeRegistry;
import net.minecraftforge.registries.IForgeRegistryModifiable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Recipes from the global data packs ({@code data/<ns>/recipe/} from 1.21, {@code recipes/} before), in every
 * format from 1.13 to 26.x: crafting (shaped, shapeless, transmute) into the recipe registry, smelting into
 * {@link FurnaceRecipes}. Ids are read as the pack's release names them.
 *
 * <p>A pack's recipe replaces the one of the same id, else the 1.12.2 or family recipe that makes the same item
 * from the same ingredients in the same shape (1.12.2's ids differ: {@code wooden_door} for {@code oak_door}). A
 * recipe that a loader condition turns off ({@code neoforge:false}, {@code forge:false}, {@code fabric:not} of
 * nothing), or that makes nothing, removes that recipe instead. {@code data/<ns>/backportcore/removed_recipes.json}
 * ({@code {"recipes": ["minecraft:wooden_door", ...]}}) removes recipes by their 1.12.2 id.
 *
 * <p>A world's own packs' recipes are {@link WorldRecipes}', read when the world loads.
 */
public final class PackRecipes {

    /** For the report and the self-test. */
    public static volatile int added;
    public static volatile int replaced;
    public static volatile int removed;
    public static volatile int smelting;
    public static volatile int machines;
    public static final List<String> SKIPPED = Collections.synchronizedList(new ArrayList<String>());

    /** Smelting is added in post-init, when every furnace recipe and ore name is in. */
    private static final List<Pending> PENDING_SMELTING = new ArrayList<Pending>();

    /** Every pack recipe file read at startup. */
    private static final Map<ResourceLocation, Pending> STARTUP = new LinkedHashMap<ResourceLocation, Pending>();
    /** What startup changed, in order: what {@link WorldRecipes} takes back in a world that turns a drop-in pack off. */
    private static final List<Done> DONE = new ArrayList<Done>();

    public PackRecipes() {
    }

    /** One change startup made for a pack: a crafting recipe put in, one taken out, or furnace entries. Since 1.9.0. */
    static final class Done {
        /** The pack recipe's id; null for a {@code removed_recipes.json} entry. */
        @Nullable
        final ResourceLocation id;
        /** The recipe put in under {@link #id}, or null. */
        @Nullable
        IRecipe made;
        /** The recipe taken out, and its id. */
        @Nullable
        IRecipe old;
        @Nullable
        ResourceLocation oldId;
        final Map<ItemStack, ItemStack> smeltRemoved = new LinkedHashMap<ItemStack, ItemStack>();
        final List<ItemStack> smeltAdded = new ArrayList<ItemStack>();

        Done(@Nullable ResourceLocation id, @Nullable IRecipe made, @Nullable IRecipe old, @Nullable ResourceLocation oldId) {
            this.id = id;
            this.made = made;
            this.old = old;
            this.oldId = oldId;
        }
    }

    static Map<ResourceLocation, Pending> startup() {
        return Collections.unmodifiableMap(STARTUP);
    }

    static List<Done> done() {
        return new ArrayList<Done>(DONE);
    }

    static final class Pending {
        final ResourceLocation id;
        final JsonObject json;
        @Nullable
        final PackFormat format;

        Pending(ResourceLocation id, JsonObject json, @Nullable PackFormat format) {
            this.id = id;
            this.json = json;
            this.format = format;
        }
    }

    /** @return every pack recipe, the topmost pack's copy of each id, in id order */
    static Map<ResourceLocation, Pending> read() {
        Map<ResourceLocation, Pending> out = new LinkedHashMap<ResourceLocation, Pending>();
        for (String folder : new String[] {"recipes", "recipe"}) {
            for (Map.Entry<ResourceLocation, String> e : DataPacks.list(folder, ".json").entrySet()) {
                ResourceLocation id = e.getKey();
                DataPacks.Sourced top = null;
                for (DataPacks.Sourced s : DataPacks.jsonAllSourced("data/" + id.getNamespace() + "/" + folder + "/" + id.getPath() + ".json")) {
                    if (s.format != null && s.json != null && s.json.isJsonObject()) {
                        top = s;
                    }
                }
                if (top != null) {
                    out.put(id, new Pending(id, top.json.getAsJsonObject(), top.format));
                }
            }
        }
        return out;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        IForgeRegistry<IRecipe> registry = event.getRegistry();
        STARTUP.clear();
        DONE.clear();
        for (ResourceLocation id : removals()) {
            IRecipe old = registry.containsKey(id) ? registry.getValue(id) : null;
            if (retire(registry, id)) {
                DONE.add(new Done(null, null, old, id));
            }
        }
        STARTUP.putAll(read());
        for (Pending p : STARTUP.values()) {
            try {
                crafting(registry, p);
            } catch (RuntimeException e) {
                skip(p.id, "does not read: " + e);
            }
        }
        if (added + replaced + removed + machines > 0) {
            BackportCore.LOGGER.info("Data pack recipes: {} added, {} replaced, {} removed, {} machine, {} skipped.", added, replaced, removed, machines,
                    SKIPPED.size());
        }
    }

    /** From post-init: the furnace recipes. */
    public static void postInit() {
        synchronized (PENDING_SMELTING) {
            for (Pending p : PENDING_SMELTING) {
                try {
                    smelt(p);
                } catch (RuntimeException e) {
                    skip(p.id, "does not read: " + e);
                }
            }
            if (!PENDING_SMELTING.isEmpty()) {
                BackportCore.LOGGER.info("Data pack smelting: {} furnace recipes from {} files.", smelting, PENDING_SMELTING.size());
            }
            PENDING_SMELTING.clear();
        }
    }

    static List<ResourceLocation> removals() {
        List<ResourceLocation> out = new ArrayList<ResourceLocation>();
        for (Map.Entry<ResourceLocation, String> e : DataPacks.list("backportcore", ".json").entrySet()) {
            if (!"removed_recipes".equals(e.getKey().getPath())) {
                continue;
            }
            for (JsonElement json : DataPacks.jsonAll("data/" + e.getKey().getNamespace() + "/backportcore/removed_recipes.json")) {
                if (json.isJsonObject() && json.getAsJsonObject().has("recipes")) {
                    for (JsonElement r : json.getAsJsonObject().getAsJsonArray("recipes")) {
                        out.add(location(r.getAsString()));
                    }
                }
            }
        }
        return out;
    }

    private static java.lang.reflect.Field registryName;

    /**
     * Names a pack's recipe with the pack's id. {@code setRegistryName} logs FML's "Potentially Dangerous alternative
     * prefix" warning for every namespace but the active mod's; this sets the name as Forge's own
     * {@code GameData.forceRegistryName} does. Since 1.9.0.
     */
    public static void name(IRecipe recipe, ResourceLocation id) {
        if (recipe instanceof net.minecraftforge.registries.IForgeRegistryEntry.Impl) {
            forceName((net.minecraftforge.registries.IForgeRegistryEntry.Impl<?>) recipe, id);
        } else {
            recipe.setRegistryName(id);
        }
    }

    /**
     * Names any registry entry as {@code GameData.forceRegistryName} does, with no prefix warning: for entries Core
     * makes while another mod is the active one (its goat sounds, made when a backport asks for the goat). Since 1.9.0.
     */
    public static void forceName(net.minecraftforge.registries.IForgeRegistryEntry.Impl<?> entry, ResourceLocation id) {
        if (entry.getRegistryName() == null) {
            try {
                if (registryName == null) {
                    java.lang.reflect.Field f = net.minecraftforge.registries.IForgeRegistryEntry.Impl.class.getDeclaredField("registryName");
                    f.setAccessible(true);
                    registryName = f;
                }
                registryName.set(entry, id);
                return;
            } catch (ReflectiveOperationException | RuntimeException e) {
                BackportCore.LOGGER.debug("Could not name {} directly: {}", id, e.toString());
            }
        }
        entry.setRegistryName(id);
    }

    // ---- crafting

    private static void crafting(IForgeRegistry<IRecipe> registry, Pending p) {
        JsonObject json = p.json;
        String type = ModernLoot.name(ModernLoot.string(json, "type", ""));
        switch (type) {
            case "smelting":
                synchronized (PENDING_SMELTING) {
                    PENDING_SMELTING.add(p);
                }
                return;
            case "crafting_shaped":
            case "crafting_shapeless":
            case "crafting_transmute":
                break;
            case "blasting":
            case "smoking":
            case "campfire_cooking":
            case "stonecutting":
                machine(type, p);
                return;
            case "smithing":
            case "smithing_transform":
                smithing(type, p);
                return;
            case "smithing_trim":
                // Core's armor trims take every registered pattern's template already.
                return;
            default:
                // crafting_special_* and crafting_decorated_pot are 1.12.2's or the family's own dynamic recipes.
                if (!type.startsWith("crafting_special") && !"crafting_decorated_pot".equals(type) && !"crafting_dye".equals(type)
                        && !"crafting_imbue".equals(type)) {
                    skip(p.id, "type " + type + " is not read");
                }
                return;
        }
        IRecipe made = off(json) ? null : build(type, json, p.format);
        IRecipe old = registry.containsKey(p.id) ? registry.getValue(p.id) : made == null ? null : same(registry, made);
        ResourceLocation oldId = old == null ? null : old.getRegistryName();
        if (made == null) {
            if (off(json) || makesNothing(json, p.format)) {
                if (old != null && retire(registry, oldId)) {
                    DONE.add(new Done(p.id, null, old, oldId));
                    removed++;
                }
            } else {
                skip(p.id, "names an item this game does not have");
            }
            return;
        }
        if (old != null) {
            if (p.id.equals(old.getRegistryName())) {
                remove(registry, p.id);
            } else {
                retire(registry, old.getRegistryName());
            }
            replaced++;
        } else {
            added++;
        }
        name(made, p.id);
        registry.register(made);
        DONE.add(new Done(p.id, made, old, oldId));
        // Unlocked in the recipe book as vanilla's rule for its result says, else by any ingredient.
        RecipeUnlocks.addRecipe(p.id);
    }

    @Nullable
    /**
     * How a recipe's item ids and tags become 1.12.2's stacks. Data packs use {@link #DEFAULT}; Core's supplied
     * blocks' table resolves its own way ({@code supply.SuppliedRecipes}). Since 1.9.0.
     */
    public interface Resolver {
        /** @return this game's stack for an item id, or EMPTY */
        ItemStack item(String id, @Nullable PackFormat format);

        /** Adds what a tag holds: stacks, Core item tags, ore names. */
        void tag(String tag, List<ItemStack> items, List<ItemTag> tags, List<String> ores);

        /** @return true to list a mixed ingredient's ore name's stacks before its items */
        default boolean oresFirst() {
            return false;
        }
    }

    /** Data packs': {@link ModernLoot#item} and Core's item tags. */
    public static final Resolver DEFAULT = new Resolver() {
        @Override
        public ItemStack item(String id, @Nullable PackFormat format) {
            return ModernLoot.item(id, format);
        }

        @Override
        public void tag(String tag, List<ItemStack> items, List<ItemTag> tags, List<String> ores) {
            tags.add(Tags.item(tag));
        }
    };

    /**
     * A crafting recipe (shaped, shapeless, transmute) of any version's JSON, its items resolved this way. Since 1.9.0.
     *
     * @return the recipe, or null when its result or an ingredient is not in this game
     */
    @Nullable
    public static IRecipe crafting(JsonObject json, @Nullable PackFormat format, Resolver resolver) {
        return build(ModernLoot.name(ModernLoot.string(json, "type", "crafting_shaped")), json, format, resolver);
    }

    @Nullable
    static IRecipe build(String type, JsonObject json, @Nullable PackFormat format) {
        return build(type, json, format, DEFAULT);
    }

    @Nullable
    private static IRecipe build(String type, JsonObject json, @Nullable PackFormat format, Resolver resolver) {
        ItemStack result = result(json.get("result"), json, format, resolver);
        if (result.isEmpty()) {
            return null;
        }
        ResourceLocation group = json.has("group") ? new ResourceLocation(BackportCore.MOD_ID, json.get("group").getAsString()) : null;
        if ("crafting_shapeless".equals(type) || "crafting_transmute".equals(type)) {
            List<Ingredient> read = new ArrayList<Ingredient>();
            if ("crafting_transmute".equals(type)) {
                read.add(ingredient(json.get("input"), format, resolver));
                read.add(ingredient(json.get("material"), format, resolver));
            } else {
                for (JsonElement e : json.getAsJsonArray("ingredients")) {
                    read.add(ingredient(e, format, resolver));
                }
            }
            // An ingredient this game lacks is null: the recipe is left out (NonNullList would throw on it).
            NonNullList<Ingredient> input = NonNullList.create();
            for (Ingredient i : read) {
                if (i == null) {
                    return null;
                }
                input.add(i);
            }
            return "crafting_transmute".equals(type) ? new Transmute(group, input, result) : new ShapelessOreRecipe(group, input, result);
        }
        JsonArray pattern = json.getAsJsonArray("pattern");
        Map<Character, Ingredient> key = new LinkedHashMap<Character, Ingredient>();
        key.put(' ', Ingredient.EMPTY);
        for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("key").entrySet()) {
            Ingredient i = ingredient(e.getValue(), format, resolver);
            if (i == null) {
                return null;
            }
            key.put(e.getKey().charAt(0), i);
        }
        CraftingHelper.ShapedPrimer primer = new CraftingHelper.ShapedPrimer();
        primer.height = pattern.size();
        primer.width = pattern.get(0).getAsString().length();
        primer.mirrored = true;
        primer.input = NonNullList.withSize(primer.width * primer.height, Ingredient.EMPTY);
        for (int y = 0; y < primer.height; y++) {
            String row = pattern.get(y).getAsString();
            for (int x = 0; x < primer.width && x < row.length(); x++) {
                Ingredient i = key.get(row.charAt(x));
                if (i == null) {
                    throw new IllegalArgumentException("pattern names '" + row.charAt(x) + "', which the key lacks");
                }
                primer.input.set(y * primer.width + x, i);
            }
        }
        return new ShapedOreRecipe(group, result, primer);
    }

    /** Today's transmute: the input's tag (a shulker box's contents) goes over to the result. */
    static final class Transmute extends ShapelessOreRecipe {
        Transmute(@Nullable ResourceLocation group, NonNullList<Ingredient> input, ItemStack result) {
            super(group, input, result);
        }

        @Override
        public ItemStack getCraftingResult(InventoryCrafting inv) {
            ItemStack out = super.getCraftingResult(inv);
            Ingredient first = this.input.get(0);
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (!s.isEmpty() && first.apply(s) && s.hasTagCompound()) {
                    out.setTagCompound(s.getTagCompound().copy());
                    break;
                }
            }
            return out;
        }
    }

    /** @return the registry's recipe that makes the same item from the same ingredients in the same shape, or null */
    @Nullable
    static IRecipe same(IForgeRegistry<IRecipe> registry, IRecipe made) {
        ItemStack out = made.getRecipeOutput();
        for (IRecipe r : registry) {
            ItemStack o = r.getRecipeOutput();
            if (o.isEmpty() || o.getItem() != out.getItem() || o.getMetadata() != out.getMetadata()) {
                continue;
            }
            if (sameShape(r, made)) {
                return r;
            }
        }
        return null;
    }

    private static boolean sameShape(IRecipe a, IRecipe b) {
        boolean shapedA = a instanceof net.minecraftforge.common.crafting.IShapedRecipe;
        boolean shapedB = b instanceof net.minecraftforge.common.crafting.IShapedRecipe;
        List<Ingredient> ia = filled(a.getIngredients());
        List<Ingredient> ib = filled(b.getIngredients());
        if (shapedA != shapedB || ia.size() != ib.size()) {
            return false;
        }
        if (shapedA) {
            net.minecraftforge.common.crafting.IShapedRecipe sa = (net.minecraftforge.common.crafting.IShapedRecipe) a;
            net.minecraftforge.common.crafting.IShapedRecipe sb = (net.minecraftforge.common.crafting.IShapedRecipe) b;
            if (sa.getRecipeWidth() != sb.getRecipeWidth() || sa.getRecipeHeight() != sb.getRecipeHeight()) {
                return false;
            }
            List<Ingredient> fa = a.getIngredients();
            List<Ingredient> fb = b.getIngredients();
            for (int i = 0; i < fa.size() && i < fb.size(); i++) {
                if (!overlap(fa.get(i), fb.get(i))) {
                    return false;
                }
            }
            return true;
        }
        List<Ingredient> left = new ArrayList<Ingredient>(ib);
        for (Ingredient i : ia) {
            Iterator<Ingredient> it = left.iterator();
            boolean found = false;
            while (it.hasNext()) {
                if (overlap(i, it.next())) {
                    it.remove();
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private static List<Ingredient> filled(List<Ingredient> list) {
        List<Ingredient> out = new ArrayList<Ingredient>();
        for (Ingredient i : list) {
            if (i != Ingredient.EMPTY && i.getMatchingStacks().length > 0) {
                out.add(i);
            }
        }
        return out;
    }

    private static boolean overlap(Ingredient a, Ingredient b) {
        boolean emptyA = a == Ingredient.EMPTY || a.getMatchingStacks().length == 0;
        boolean emptyB = b == Ingredient.EMPTY || b.getMatchingStacks().length == 0;
        if (emptyA || emptyB) {
            return emptyA == emptyB;
        }
        for (ItemStack s : a.getMatchingStacks()) {
            if (b.apply(s)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Removes a recipe a pack replaced under another id or turned off, leaving a {@link Retired} one in its place: a
     * mod's recipe-unlock advancements still name that id, and 1.12.2 will not load one that names no recipe.
     */
    private static boolean retire(IForgeRegistry<IRecipe> registry, @Nullable ResourceLocation id) {
        if (!remove(registry, id)) {
            return false;
        }
        Retired retired = new Retired();
        name(retired, id);
        registry.register(retired);
        return true;
    }

    /** A recipe that is no longer there: matches nothing, makes nothing, not in the book. Since 1.9.0. */
    public static final class Retired extends net.minecraftforge.registries.IForgeRegistryEntry.Impl<IRecipe> implements IRecipe {
        @Override
        public boolean matches(net.minecraft.inventory.InventoryCrafting inv, net.minecraft.world.World world) {
            return false;
        }

        @Override
        public ItemStack getCraftingResult(net.minecraft.inventory.InventoryCrafting inv) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canFit(int width, int height) {
            return false;
        }

        @Override
        public ItemStack getRecipeOutput() {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isDynamic() {
            return true;
        }
    }

    private static boolean remove(IForgeRegistry<IRecipe> registry, @Nullable ResourceLocation id) {
        if (id == null || !(registry instanceof IForgeRegistryModifiable) || !registry.containsKey(id)) {
            return false;
        }
        ((IForgeRegistryModifiable<IRecipe>) registry).remove(id);
        return true;
    }

    // ---- machines

    /**
     * Blasting, smoking and campfire cooking (one result per input: the pack's replaces the machine's) and
     * stonecutting (many per input: the pack's replaces the same input's cut to the same item), into the pack layer of
     * Core's machine lists, so scripts can still change them.
     */
    private static void machine(String type, Pending p) {
        if (off(p.json)) {
            return;
        }
        ItemStack result = result(p.json.get("result"), p.json, p.format);
        Ingredient input = ingredient(p.json.get("ingredient"), p.format);
        if (result.isEmpty() || input == null) {
            skip(p.id, "names an item this game does not have");
            return;
        }
        float xp = p.json.has("experience") ? p.json.get("experience").getAsFloat() : 0.0F;
        com.exiledradio.backportcore.tweak.TweakList<com.exiledradio.backportcore.tweak.TweakRecipe> list;
        switch (type) {
            case "blasting":
                list = com.exiledradio.backportcore.tweak.RecipeTweaks.BLAST_FURNACE_RECIPES;
                break;
            case "smoking":
                list = com.exiledradio.backportcore.tweak.RecipeTweaks.SMOKER_RECIPES;
                break;
            case "campfire_cooking":
                list = com.exiledradio.backportcore.tweak.RecipeTweaks.CAMPFIRE_RECIPES;
                break;
            default:
                list = com.exiledradio.backportcore.tweak.RecipeTweaks.STONECUTTER_RECIPES;
                break;
        }
        boolean cutter = "stonecutting".equals(type);
        list.packRemove(r -> overlap(r.input, input) && (!cutter || r.output.getItem() == result.getItem() && r.output.getMetadata() == result.getMetadata()));
        list.packAdd(new com.exiledradio.backportcore.tweak.TweakRecipe(input, result, null, xp));
        machines++;
    }

    // ---- smithing

    /** 1.16-1.19's {@code smithing} (base + addition) and 1.20's {@code smithing_transform} (template too). */
    private static void smithing(String type, Pending p) {
        if (off(p.json)) {
            return;
        }
        ItemStack result = result(p.json.get("result"), p.json, p.format);
        Ingredient base = ingredient(p.json.get("base"), p.format);
        Ingredient addition = ingredient(p.json.get("addition"), p.format);
        Ingredient template = "smithing".equals(type) ? null : ingredient(p.json.get("template"), p.format);
        if (result.isEmpty() || base == null || addition == null || !"smithing".equals(type) && template == null) {
            skip(p.id, "names an item this game does not have");
            return;
        }
        if (template != null) {
            com.exiledradio.backportcore.smithing.SmithingTemplates.addTransform(template, base, addition, result, "datapack");
        } else {
            for (ItemStack b : base.getMatchingStacks()) {
                com.exiledradio.backportcore.smithing.SmithingUpgrades.add(b.getItem(), addition, result, "datapack");
            }
        }
        machines++;
    }

    // ---- smelting

    private static void smelt(Pending p) {
        if (off(p.json)) {
            return;
        }
        ItemStack result = result(p.json.get("result"), p.json, p.format);
        Ingredient input = ingredient(p.json.get("ingredient"), p.format);
        if (result.isEmpty() || input == null) {
            skip(p.id, "names an item this game does not have");
            return;
        }
        float xp = p.json.has("experience") ? p.json.get("experience").getAsFloat() : 0.0F;
        Map<ItemStack, ItemStack> list = FurnaceRecipes.instance().getSmeltingList();
        Done done = new Done(p.id, null, null, null);
        DONE.add(done);
        for (ItemStack in : input.getMatchingStacks()) {
            // One result per input: the pack's replaces the furnace's.
            for (Iterator<Map.Entry<ItemStack, ItemStack>> it = list.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<ItemStack, ItemStack> e = it.next();
                ItemStack key = e.getKey();
                if (key.getItem() == in.getItem() && (key.getMetadata() == OreDictionary.WILDCARD_VALUE || in.getMetadata() == OreDictionary.WILDCARD_VALUE
                        || key.getMetadata() == in.getMetadata())) {
                    if (!done.smeltAdded.contains(key)) {
                        done.smeltRemoved.put(key, e.getValue());
                    }
                    it.remove();
                }
            }
            ItemStack key = in.copy();
            FurnaceRecipes.instance().addSmeltingRecipe(key, result.copy(), xp);
            done.smeltAdded.add(key);
            smelting++;
        }
    }

    // ---- reading

    /** {@code neoforge:conditions}, {@code forge:conditions}, {@code fabric:load_conditions} that are always false. */
    static boolean off(JsonObject json) {
        for (String key : new String[] {"neoforge:conditions", "forge:conditions", "conditions", "fabric:load_conditions"}) {
            JsonArray list = json.has(key) && json.get(key).isJsonArray() ? json.getAsJsonArray(key) : null;
            if (list == null) {
                continue;
            }
            for (JsonElement c : list) {
                if (c.isJsonObject() && alwaysFalse(c.getAsJsonObject())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean alwaysFalse(JsonObject c) {
        String type = ModernLoot.string(c, "type", ModernLoot.string(c, "condition", ""));
        if ("neoforge:false".equals(type) || "forge:false".equals(type)) {
            return true;
        }
        if ("fabric:not".equals(type) || "neoforge:not".equals(type) || "forge:not".equals(type)) {
            JsonElement v = c.get("value");
            return v != null && v.isJsonObject() && alwaysTrue(v.getAsJsonObject());
        }
        return false;
    }

    private static boolean alwaysTrue(JsonObject c) {
        String type = ModernLoot.string(c, "type", ModernLoot.string(c, "condition", ""));
        return "neoforge:true".equals(type) || "forge:true".equals(type) || "fabric:true".equals(type)
                || "fabric:all_mods_loaded".equals(type) && (!c.has("values") || c.getAsJsonArray("values").size() == 0);
    }

    static boolean makesNothing(JsonObject json, @Nullable PackFormat format) {
        JsonElement r = json.get("result");
        if (r == null) {
            return true;
        }
        String id = r.isJsonPrimitive() ? r.getAsString() : ModernLoot.string(r.getAsJsonObject(), "id", ModernLoot.string(r.getAsJsonObject(), "item", ""));
        return id.isEmpty() || "minecraft:air".equals(id) || "air".equals(id);
    }

    /**
     * 1.13-1.20.4 {@code {"item": id, "count": n}} (a bare id string for smelting and stonecutting), 1.20.5 on
     * {@code {"id": id, "count": n, "components": ...}}; 1.12.2's {@code "data"}. Stonecutting's {@code "count"}
     * sits beside the result before 1.20.5.
     */
    static ItemStack result(@Nullable JsonElement r, JsonObject recipe, @Nullable PackFormat format) {
        return result(r, recipe, format, DEFAULT);
    }

    /** A recipe's result (an id, or an object with {@code id}/{@code item} and {@code count}). Since 1.9.0. */
    public static ItemStack result(@Nullable JsonElement r, JsonObject recipe, @Nullable PackFormat format, Resolver resolver) {
        if (r == null || r.isJsonNull()) {
            return ItemStack.EMPTY;
        }
        String id;
        int count = recipe.has("count") ? recipe.get("count").getAsInt() : 1;
        JsonObject o = r.isJsonObject() ? r.getAsJsonObject() : null;
        if (o == null) {
            id = r.getAsString();
        } else {
            id = ModernLoot.string(o, "id", ModernLoot.string(o, "item", ""));
            if (o.has("count")) {
                count = o.get("count").getAsInt();
            }
        }
        ItemStack stack = resolver.item(id, format);
        if (stack.isEmpty()) {
            return stack;
        }
        stack = stack.copy();
        if (o != null && o.has("data")) {
            stack.setItemDamage(o.get("data").getAsInt());
        }
        stack.setCount(Math.max(1, count));
        if (o != null && o.has("nbt")) {
            // Forge's and NeoForge's 1.13-1.20.4 result NBT, as 1.12.2 keeps it.
            NBTTagCompound tag = Components.nbt(o.get("nbt"));
            if (tag != null) {
                stack = Components.applyOldTag(stack, tag, format);
            }
        }
        if (o != null && o.has("components") && o.get("components").isJsonObject()) {
            // 1.20.5 on: the result's item data.
            stack = Components.apply(stack, o.getAsJsonObject("components"), format);
        }
        return stack;
    }

    /**
     * 1.13-1.21.1 {@code {"item": id}}, {@code {"tag": id}} or a list of them; 1.21.2 on {@code "id"},
     * {@code "#tag"} or a list of those; 1.12.2's {@code {"item": id, "data": n}} and {@code {"type": "forge:ore_dict",
     * "ore": name}}.
     *
     * @return the ingredient, or null when none of its items exist
     */
    @Nullable
    static Ingredient ingredient(@Nullable JsonElement e, @Nullable PackFormat format) {
        return ingredient(e, format, DEFAULT);
    }

    /** One ingredient of any version's JSON, resolved this way; null when none of its items exist. Since 1.9.0. */
    @Nullable
    public static Ingredient ingredient(@Nullable JsonElement e, @Nullable PackFormat format, Resolver resolver) {
        if (e == null || e.isJsonNull()) {
            return null;
        }
        List<ItemStack> items = new ArrayList<ItemStack>();
        List<ItemTag> tags = new ArrayList<ItemTag>();
        List<String> ores = new ArrayList<String>();
        collect(e, format, items, tags, ores, resolver);
        if (items.isEmpty() && tags.isEmpty() && ores.isEmpty()) {
            return null;
        }
        return new PackIngredient(items, tags, ores, resolver.oresFirst());
    }

    private static void collect(JsonElement e, @Nullable PackFormat format, List<ItemStack> items, List<ItemTag> tags, List<String> ores,
            Resolver resolver) {
        if (e.isJsonArray()) {
            for (JsonElement c : e.getAsJsonArray()) {
                collect(c, format, items, tags, ores, resolver);
            }
            return;
        }
        if (e.isJsonPrimitive()) {
            String s = e.getAsString();
            if (s.startsWith("#")) {
                resolver.tag(s.substring(1), items, tags, ores);
            } else {
                add(items, resolver.item(s, format));
            }
            return;
        }
        JsonObject o = e.getAsJsonObject();
        if (o.has("tag")) {
            resolver.tag(o.get("tag").getAsString(), items, tags, ores);
        } else if (o.has("ore")) {
            ores.add(o.get("ore").getAsString());
        } else if (o.has("item")) {
            ItemStack s = resolver.item(o.get("item").getAsString(), format);
            if (!s.isEmpty() && o.has("data")) {
                s = s.copy();
                s.setItemDamage(o.get("data").getAsInt());
            }
            add(items, s);
        }
    }

    private static void add(List<ItemStack> items, ItemStack s) {
        if (!s.isEmpty()) {
            ItemStack one = s.copy();
            one.setCount(1);
            items.add(one);
        }
    }

    /** Items, item tags and ore names, looked up when asked (tags and ore names fill in after the recipes load). */
    static final class PackIngredient extends Ingredient {
        private final List<ItemStack> items;
        private final List<ItemTag> tags;
        private final List<String> ores;
        @Nullable
        private ItemStack[] stacks;
        @Nullable
        private IntList packed;

        private final boolean oresFirst;

        PackIngredient(List<ItemStack> items, List<ItemTag> tags, List<String> ores, boolean oresFirst) {
            super(0);
            this.items = items;
            this.tags = tags;
            this.ores = ores;
            this.oresFirst = oresFirst;
        }

        @Override
        public ItemStack[] getMatchingStacks() {
            if (this.stacks == null) {
                List<ItemStack> all = new ArrayList<ItemStack>();
                if (this.oresFirst) {
                    oreStacks(all);
                }
                for (ItemStack s : this.items) {
                    expand(s, all);
                }
                for (ItemTag t : this.tags) {
                    for (ItemStack s : t.stacks()) {
                        expand(s, all);
                    }
                }
                if (!this.oresFirst) {
                    oreStacks(all);
                }
                this.stacks = all.toArray(new ItemStack[0]);
            }
            return this.stacks;
        }

        private void oreStacks(List<ItemStack> into) {
            for (String ore : this.ores) {
                for (ItemStack s : OreDictionary.getOres(ore, false)) {
                    expand(s, into);
                }
            }
        }

        private static void expand(ItemStack s, List<ItemStack> into) {
            if (s.getMetadata() == OreDictionary.WILDCARD_VALUE) {
                NonNullList<ItemStack> subs = NonNullList.create();
                s.getItem().getSubItems(net.minecraft.creativetab.CreativeTabs.SEARCH, subs);
                if (subs.isEmpty()) {
                    into.add(s);
                } else {
                    into.addAll(subs);
                }
            } else {
                into.add(s);
            }
        }

        @Override
        public boolean apply(@Nullable ItemStack stack) {
            if (stack == null || stack.isEmpty()) {
                return false;
            }
            for (ItemStack s : this.items) {
                if (OreDictionary.itemMatches(s, stack, false) && com.exiledradio.backportcore.structure.ModernItems.sameEgg(s, stack)) {
                    return true;
                }
            }
            for (ItemTag t : this.tags) {
                if (t.contains(stack)) {
                    return true;
                }
            }
            for (String ore : this.ores) {
                for (ItemStack s : OreDictionary.getOres(ore, false)) {
                    if (OreDictionary.itemMatches(s, stack, false)) {
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public IntList getValidItemStacksPacked() {
            if (this.packed == null) {
                this.packed = new IntArrayList();
                for (ItemStack s : getMatchingStacks()) {
                    this.packed.add(RecipeItemHelper.pack(s));
                }
                this.packed.sort(IntComparators.NATURAL_COMPARATOR);
            }
            return this.packed;
        }

        @Override
        public boolean isSimple() {
            return false;
        }

        @Override
        protected void invalidate() {
            this.stacks = null;
            this.packed = null;
        }
    }

    private static void skip(ResourceLocation id, String why) {
        SKIPPED.add(id + ": " + why);
        BackportCore.LOGGER.info("Data pack recipe {} skipped: {}", id, why);
    }

    private static ResourceLocation location(String id) {
        String s = id.toLowerCase(Locale.ROOT);
        int colon = s.indexOf(':');
        return colon < 0 ? new ResourceLocation("minecraft", s) : new ResourceLocation(s.substring(0, colon), s.substring(colon + 1));
    }
}
