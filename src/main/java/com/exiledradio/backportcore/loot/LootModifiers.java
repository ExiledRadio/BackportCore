package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;

import com.exiledradio.backportcore.predicate.EntityTests;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;

import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.JsonUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraft.world.storage.loot.RandomValueRange;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraft.world.storage.loot.conditions.LootConditionManager;
import net.minecraft.world.storage.loot.functions.LootFunction;
import net.minecraft.world.storage.loot.functions.LootFunctionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

/**
 * Today's global loot modifiers on 1.12.2: change what any loot table gives (vanilla's, other mods', containers,
 * mobs, fishing) and what blocks drop, from code ({@link #register}) or from data files
 * ({@code data/<ns>/loot_modifiers/*.json} in any mod jar, or a pack in {@code config/backportcore/loot_modifiers/};
 * see {@link LootModifierFiles}).
 *
 * <p>A modifier is a list of 1.12.2 {@link LootCondition}s and a {@link LootModifier}. When every condition passes,
 * the modifier gets the stacks generated so far and returns the new ones. Modifiers run in order: code ones in the
 * order registered, then data files by id. A data file with a code modifier's id takes its place, so a pack can change
 * or switch off ({@code "enabled": false}) a mod's modifier.
 *
 * <p>Where they apply ({@link LootHooks}):
 * <ul>
 * <li>Every loot table the loot table manager loads from a jar (vanilla's and mods'): containers, mob deaths, fishing,
 * and any mod's own use. The table's output is modified once, after its pools, never for tables nested inside it (a
 * {@code loot_table} entry), as today's game does.</li>
 * <li>Block drops ({@code HarvestDropsEvent}): table id {@code <ns>:blocks/<block path>}.</li>
 * <li>Mob drops that come from no loaded table ({@code LivingDropsEvent}): mobs that drop in code, and mobs whose
 * table is missing. Table id {@code <ns>:entities/<entity path>}; the list then includes equipment drops.</li>
 * </ul>
 * Not reached: tables in a world's own {@code data/loot_tables} folder (Forge fires no load event for them), tables
 * another mod replaced with its own {@code LootTable} subclass, and items a mod spawns without a table or a drop event.
 *
 * @since 1.6.0
 */
public final class LootModifiers {

    /** Reads a modifier file's own fields ({@code conditions} and {@code type} are read before). */
    @FunctionalInterface
    public interface Type {
        LootModifier parse(JsonObject json);
    }

    private static final class Entry {
        final ResourceLocation id;
        final LootCondition[] conditions;
        final LootModifier modifier;

        Entry(ResourceLocation id, LootCondition[] conditions, LootModifier modifier) {
            this.id = id;
            this.conditions = conditions;
            this.modifier = modifier;
        }
    }

    /** Conditions and functions as 1.12.2's loot tables read them, so every registered one works. */
    static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(RandomValueRange.class, new RandomValueRange.Serializer())
            .registerTypeHierarchyAdapter(LootFunction.class, new LootFunctionManager.Serializer())
            .registerTypeHierarchyAdapter(LootCondition.class, new LootConditionManager.Serializer())
            .registerTypeHierarchyAdapter(LootContext.EntityTarget.class, new LootContext.EntityTarget.Serializer())
            .create();

    private static final Map<ResourceLocation, Entry> CODE = new LinkedHashMap<ResourceLocation, Entry>();
    private static final Map<ResourceLocation, Entry> DATA = new LinkedHashMap<ResourceLocation, Entry>();
    private static final Map<ResourceLocation, Type> TYPES = new LinkedHashMap<ResourceLocation, Type>();
    /** Code then data, rebuilt on every change. */
    private static volatile List<Entry> active = Collections.emptyList();
    private static final List<String> FAILED = new ArrayList<String>();
    @Nullable
    private static Object loadedFor;
    private static boolean initialized;

    private static final ThreadLocal<Deque<LootModifierContext>> CURRENT = ThreadLocal.withInitial(ArrayDeque::new);
    /** Above 0 while a wrapped table generates or modifiers run: loot generated then is left as it is. */
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private LootModifiers() {
    }

    /** Core's pre-init: the built-in types, today's conditions, the hooks. */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        registerType(new ResourceLocation(BackportCore.MOD_ID, "add_item"), LootModifiers::parseAddItem);
        registerType(new ResourceLocation(BackportCore.MOD_ID, "remove_item"),
                json -> removeItems(ItemMatch.fromJson(json.get("match"))));
        registerType(new ResourceLocation(BackportCore.MOD_ID, "replace_item"), LootModifiers::parseReplace);
        Type addTable = json -> addTable(new ResourceLocation(JsonUtils.getString(json, "table")), JsonUtils.getInt(json, "rolls", 1));
        registerType(new ResourceLocation(BackportCore.MOD_ID, "add_table"), addTable);
        // NeoForge 1.20.2+'s AddTableLootModifier: the same fields.
        registerType(new ResourceLocation("neoforge", "add_table"), addTable);
        registerType(new ResourceLocation(BackportCore.MOD_ID, "multiply_count"),
                json -> multiplyCount(ItemMatch.fromJson(json.get("match")), JsonUtils.getFloat(json, "factor")));
        registerType(new ResourceLocation(BackportCore.MOD_ID, "none"), json -> (list, ctx) -> list);
        ModernConditions.register();
        MinecraftForge.EVENT_BUS.register(new LootHooks());
        MinecraftForge.EVENT_BUS.register(new PackLootTables());
        MinecraftForge.EVENT_BUS.register(new PlayerLoot());
        MinecraftForge.EVENT_BUS.register(new EntityTests());
    }

    // ---------------------------------------------------------------------------------------------
    // Registering
    // ---------------------------------------------------------------------------------------------

    /**
     * Adds a modifier, or replaces the code modifier of the same id. Any time; it applies from the next loot
     * generated. A data file of the same id still wins.
     *
     * @param conditions 1.12.2 loot conditions, all of which must pass ({@code random_chance}, {@code killed_by_player},
     *                   {@code entity_properties}, and {@link ModernConditions}' ones)
     */
    public static synchronized void register(ResourceLocation id, LootCondition[] conditions, LootModifier modifier) {
        CODE.put(id, new Entry(id, conditions.clone(), modifier));
        rebuild();
    }

    /** {@link #register} with one condition: the table's id must be {@code table}. */
    public static void register(ResourceLocation id, ResourceLocation table, LootModifier modifier) {
        register(id, new LootCondition[] {new ModernConditions.TableId(table.toString())}, modifier);
    }

    /** Removes a code modifier. */
    public static synchronized void unregister(ResourceLocation id) {
        if (CODE.remove(id) != null) {
            rebuild();
        }
    }

    /** A modifier type data files can name in {@code "type"}. Pre-init, before any world loads. */
    public static synchronized void registerType(ResourceLocation id, Type type) {
        if (TYPES.containsKey(id)) {
            throw new IllegalArgumentException("Loot modifier type " + id + " is already registered");
        }
        TYPES.put(id, type);
    }

    /** @return every modifier in the order they run: code ones, then data files */
    public static synchronized List<ResourceLocation> ids() {
        ensureLoaded();
        List<ResourceLocation> out = new ArrayList<ResourceLocation>();
        for (Entry e : active) {
            out.add(e.id);
        }
        return out;
    }

    /** @return data files that could not be read at the last load, with why */
    public static synchronized List<String> failed() {
        return new ArrayList<String>(FAILED);
    }

    private static void rebuild() {
        Map<ResourceLocation, Entry> all = new LinkedHashMap<ResourceLocation, Entry>(CODE);
        for (Entry e : DATA.values()) {
            all.remove(e.id);
        }
        List<Entry> list = new ArrayList<Entry>(all.values());
        for (Entry e : DATA.values()) {
            if (e.modifier != null) {
                list.add(e);
            }
        }
        active = Collections.unmodifiableList(list);
    }

    // ---------------------------------------------------------------------------------------------
    // Data files
    // ---------------------------------------------------------------------------------------------

    /** @return the drop-in folder, {@code config/backportcore/loot_modifiers} */
    public static File dropInFolder() {
        return new File(Loader.instance().getConfigDir(), LootModifierFiles.DROP_IN);
    }

    /** Reads the data files again. Done for each server as it first needs them; call it after changing files. */
    public static synchronized void reload() {
        DATA.clear();
        FAILED.clear();
        Map<ResourceLocation, JsonElement> files = LootModifierFiles.read();
        for (Map.Entry<ResourceLocation, JsonElement> f : files.entrySet()) {
            ResourceLocation id = f.getKey();
            try {
                JsonObject o = JsonUtils.getJsonObject(f.getValue(), id.toString());
                if (!JsonUtils.getBoolean(o, "enabled", true)) {
                    // Switched off: no modifier, but a code modifier of this id stays off too.
                    DATA.put(id, new Entry(id, new LootCondition[0], null));
                    continue;
                }
                DATA.put(id, parse(id, o));
            } catch (RuntimeException e) {
                FAILED.add(id + ": " + e.getMessage());
                BackportCore.LOGGER.error("Loot modifier {} could not be read and is left out: {}", id, e.toString());
            }
        }
        rebuild();
        loadedFor = FMLCommonHandler.instance().getMinecraftServerInstance();
        BackportCore.LOGGER.info("Loot modifiers: {} from code, {} from data files ({} left out).", CODE.size(), DATA.size(), FAILED.size());
    }

    private static Entry parse(ResourceLocation id, JsonObject o) {
        String typeName = JsonUtils.getString(o, "type");
        Type type = TYPES.get(new ResourceLocation(typeName.toLowerCase(Locale.ROOT)));
        if (type == null) {
            throw new JsonSyntaxException("Unknown loot modifier type '" + typeName + "'");
        }
        LootCondition[] conditions = conditions(o.get("conditions"));
        return new Entry(id, conditions, type.parse(o));
    }

    /** A JSON array of 1.12.2 loot conditions (any registered with {@link LootConditionManager}). */
    public static LootCondition[] conditions(@Nullable JsonElement json) {
        if (json == null || json.isJsonNull()) {
            return new LootCondition[0];
        }
        return GSON.fromJson(json, LootCondition[].class);
    }

    /** A JSON array of 1.12.2 loot functions (any registered with {@link LootFunctionManager}). */
    public static LootFunction[] functions(@Nullable JsonElement json) {
        if (json == null || json.isJsonNull()) {
            return new LootFunction[0];
        }
        return GSON.fromJson(json, LootFunction[].class);
    }

    static void ensureLoaded() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null && server != loadedFor) {
            synchronized (LootModifiers.class) {
                if (server != loadedFor) {
                    reload();
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Running
    // ---------------------------------------------------------------------------------------------

    /** @return the loot being modified, or generated by a table Core wraps, on this thread; null otherwise */
    @Nullable
    public static LootModifierContext current() {
        return CURRENT.get().peek();
    }

    static boolean hasAny() {
        ensureLoaded();
        return !active.isEmpty();
    }

    static int depth() {
        return DEPTH.get()[0];
    }

    static void enter(LootModifierContext ctx) {
        DEPTH.get()[0]++;
        CURRENT.get().push(ctx);
    }

    static void exit() {
        CURRENT.get().pop();
        DEPTH.get()[0]--;
    }

    /**
     * Runs every modifier whose conditions pass over the stacks. Loot tables generated meanwhile (an
     * {@link #addTable}) are not modified again.
     *
     * @return the new stacks, without empty ones; {@code generated} itself when no modifier ran
     */
    static List<ItemStack> apply(List<ItemStack> generated, LootModifierContext ctx) {
        ensureLoaded();
        List<Entry> entries = active;
        if (entries.isEmpty()) {
            return generated;
        }
        List<ItemStack> list = generated;
        enter(ctx);
        try {
            for (Entry e : entries) {
                try {
                    if (LootConditionManager.testAllConditions(e.conditions, ctx.random(), ctx.lootContext())) {
                        List<ItemStack> out = e.modifier.apply(list, ctx);
                        list = out == null ? new ArrayList<ItemStack>() : out;
                    }
                } catch (RuntimeException ex) {
                    BackportCore.LOGGER.error("Loot modifier {} failed on {}; skipped.", e.id, ctx, ex);
                }
            }
        } finally {
            exit();
        }
        if (list != generated || list.contains(ItemStack.EMPTY)) {
            List<ItemStack> clean = new ArrayList<ItemStack>(list.size());
            for (ItemStack s : list) {
                if (s != null && !s.isEmpty()) {
                    clean.add(s);
                }
            }
            return clean;
        }
        return list;
    }

    // ---------------------------------------------------------------------------------------------
    // Built-in modifiers
    // ---------------------------------------------------------------------------------------------

    /**
     * Adds the item. JSON {@code backportcore:add_item}: {@code item}, {@code data}, {@code nbt}, {@code count}
     * (number or range, default 1), {@code chance} (default 1), {@code functions} (1.12.2 loot functions).
     *
     * @param stack     the item, its count ignored
     * @param count     how many, rolled each time
     * @param chance    0 to 1
     * @param functions applied to the stack (their own conditions honored) before it is split into full stacks
     */
    public static LootModifier addItem(ItemStack stack, RandomValueRange count, float chance, LootFunction... functions) {
        ItemStack base = stack.copy();
        LootFunction[] fns = functions.clone();
        return (list, ctx) -> {
            Random rand = ctx.random();
            if (chance < 1.0F && rand.nextFloat() >= chance) {
                return list;
            }
            int n = count.generateInt(rand);
            if (n <= 0) {
                return list;
            }
            ItemStack s = base.copy();
            s.setCount(n);
            for (LootFunction f : fns) {
                if (LootConditionManager.testAllConditions(f.getConditions(), rand, ctx.lootContext())) {
                    s = f.apply(s, rand, ctx.lootContext());
                }
            }
            split(s, s.getCount(), list);
            return list;
        };
    }

    /** One of the item, always. */
    public static LootModifier addItem(ItemStack stack) {
        return addItem(stack, new RandomValueRange(Math.max(1, stack.getCount())), 1.0F);
    }

    /** Removes every matching stack. JSON {@code backportcore:remove_item}: {@code match}. */
    public static LootModifier removeItems(Predicate<ItemStack> match) {
        return (list, ctx) -> {
            list.removeIf(match);
            return list;
        };
    }

    /**
     * Replaces every matching stack. JSON {@code backportcore:replace_item}: {@code match}, {@code with} (an item:
     * {@code item}, {@code data}, {@code nbt}, and {@code count}; without a count the replaced stack's count is kept).
     *
     * @param count null to keep each replaced stack's count
     */
    public static LootModifier replaceItems(Predicate<ItemStack> match, ItemStack with, @Nullable RandomValueRange count) {
        ItemStack base = with.copy();
        return (list, ctx) -> {
            List<ItemStack> out = new ArrayList<ItemStack>(list.size());
            for (ItemStack s : list) {
                if (!match.test(s)) {
                    out.add(s);
                    continue;
                }
                int n = count == null ? s.getCount() : count.generateInt(ctx.random());
                split(base, n, out);
            }
            return out;
        };
    }

    /**
     * Adds another table's loot, rolled {@code rolls} times with the same context. JSON {@code backportcore:add_table}
     * (or NeoForge's {@code neoforge:add_table}): {@code table}, {@code rolls} (default 1). The added table's own loot
     * is not modified.
     */
    public static LootModifier addTable(ResourceLocation table, int rolls) {
        return (list, ctx) -> {
            LootTable t = ctx.lootContext().getLootTableManager().getLootTableFromLocation(table);
            for (int i = 0; i < rolls; i++) {
                list.addAll(t.generateLootForPools(ctx.random(), ctx.lootContext()));
            }
            return list;
        };
    }

    /**
     * Multiplies each matching stack's count; a fraction is rounded up with that chance (2 times 1.5 is 3, 1 times 1.5
     * is 1 or 2). Counts past a stack's size become more stacks. JSON {@code backportcore:multiply_count}:
     * {@code match} (default every stack), {@code factor}.
     */
    public static LootModifier multiplyCount(Predicate<ItemStack> match, float factor) {
        return (list, ctx) -> {
            List<ItemStack> out = new ArrayList<ItemStack>(list.size());
            for (ItemStack s : list) {
                if (!match.test(s)) {
                    out.add(s);
                    continue;
                }
                float exact = s.getCount() * factor;
                int n = (int) Math.floor(exact);
                if (ctx.random().nextFloat() < exact - n) {
                    n++;
                }
                split(s, n, out);
            }
            return out;
        };
    }

    /** Adds {@code count} of the stack to the list as full stacks and a rest. */
    private static void split(ItemStack stack, int count, List<ItemStack> out) {
        int max = Math.max(1, stack.getMaxStackSize());
        while (count > 0) {
            ItemStack s = stack.copy();
            s.setCount(Math.min(count, max));
            count -= s.getCount();
            out.add(s);
        }
    }

    private static LootModifier parseAddItem(JsonObject json) {
        ItemStack stack = ItemMatch.stack(json);
        return addItem(stack, ItemMatch.range(json.get("count"), 1.0F), JsonUtils.getFloat(json, "chance", 1.0F),
                functions(json.get("functions")));
    }

    private static LootModifier parseReplace(JsonObject json) {
        JsonElement with = json.get("with");
        if (with == null) {
            throw new JsonSyntaxException("Missing 'with', the item to give instead");
        }
        RandomValueRange count = with.isJsonObject() && with.getAsJsonObject().has("count")
                ? ItemMatch.range(with.getAsJsonObject().get("count"), 1.0F) : null;
        return replaceItems(ItemMatch.fromJson(json.get("match")), ItemMatch.stack(with), count);
    }
}
