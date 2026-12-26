package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.catalog.Catalog;
import com.exiledradio.backportcore.catalog.Entry;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.init.Items;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Rolls a loot table file of today's game (any release from 1.13 to 26.x) on 1.12.2. Ids are read at roll time, as
 * the pack's release names them ({@link Catalog#at}), so an item no installed mod has is left out of its pool and the
 * other entries keep their weights.
 *
 * <p>Entries: {@code item}, {@code tag}, {@code loot_table} (by id or inline), {@code empty}, {@code dynamic} (gives
 * nothing), {@code alternatives}, {@code group}, {@code sequence}. Numbers: plain, {@code constant}, {@code uniform},
 * {@code binomial}, {@code sum}, 1.13-1.16's {@code {min, max}}; {@code score}, {@code storage} and
 * {@code enchantment_level} are 0. Conditions and functions: see {@link #condition} and {@link #function}; one this
 * reader lacks is logged once (a condition counts as false, a function leaves the item as it is). Conditions and
 * functions are read under {@code condition}/{@code function} and 26.3's {@code type}.
 *
 * @since 1.8.0
 */
public final class ModernLoot {

    private static final Set<String> REPORTED = Collections.synchronizedSet(new HashSet<String>());

    /** Functions that change only what 1.12.2 cannot show or keep (components, banners, maps): the item stays as it is. */
    private static final Set<String> KEEP = new HashSet<String>(java.util.Arrays.asList(
            "explosion_decay", "copy_state", "set_instrument", "set_ominous_bottle_amplifier", "set_random_dyes"));

    /** Functions a mod adds or reads its own way, by name without namespace; read before the built-in ones. */
    private static final Map<String, List<Function>> FUNCTIONS = new java.util.concurrent.ConcurrentHashMap<String, List<Function>>();

    /** What a {@link Function} returns for a function it leaves to the next one (another mod's, then Core's). */
    public static final ItemStack PASS = new ItemStack(Items.AIR);
    /** Where tables no pack has come from (a mod's own modern tables), in the order they were added. */
    private static final List<TableSource> SOURCES = new java.util.concurrent.CopyOnWriteArrayList<TableSource>();

    private ModernLoot() {
    }

    /** A loot function: returns the stack (changed or another), or null to drop it. */
    public interface Function {
        @Nullable
        ItemStack apply(JsonObject fn, ItemStack stack, Context ctx);
    }

    /** A mod's own modern tables: the json of a table id, or null when it has none. Read as today's ids. */
    public interface TableSource {
        @Nullable
        JsonElement table(String id);
    }

    /** Reads a function the way a mod needs, before Core's own reading of that name; the newest first. Return {@link #PASS} to leave it to the next. */
    public static void registerFunction(String name, Function function) {
        FUNCTIONS.computeIfAbsent(name(name), k -> new java.util.concurrent.CopyOnWriteArrayList<Function>()).add(0, function);
    }

    /** A loot condition a mod adds or reads its own way. */
    public interface Condition {
        boolean test(JsonObject condition, Context ctx);
    }

    private static final Map<String, Condition> CONDITIONS = new java.util.concurrent.ConcurrentHashMap<String, Condition>();

    /** Reads a condition the way a mod needs; replaces Core's own reading of that name. */
    public static void registerCondition(String name, Condition condition) {
        CONDITIONS.put(name(name), condition);
    }

    /** Adds tables to look in after the data packs, for an id and for a {@code loot_table} entry. */
    public static void registerTableSource(TableSource source) {
        SOURCES.add(source);
    }

    /** @return true when a function of this name is read (Core's own, a mod's, or one kept as a no-op) */
    public static boolean readsFunction(String name) {
        String n = name(name);
        return FUNCTIONS.containsKey(n) || KEEP.contains(n) || BUILT_IN.contains(n);
    }

    private static final Set<String> BUILT_IN = new HashSet<String>(java.util.Arrays.asList(
            "set_count", "set_damage", "set_name", "set_lore", "set_enchantments", "enchant_randomly", "enchant_with_levels",
            "set_potion", "set_nbt", "set_custom_data", "furnace_smelt", "looting_enchant", "enchanted_count_increase",
            "limit_count", "apply_bonus", "set_item", "sequence", "exploration_map", "reference", "discard", "set_attributes",
            "set_book_cover", "set_written_book_pages", "set_writable_book_pages", "set_fireworks", "set_firework_explosion",
            "set_banner_pattern", "set_loot_table", "fill_player_head", "toggle_tooltips", "set_random_potion", "copy_name",
            "copy_nbt", "copy_custom_data", "copy_components", "set_contents", "modify_contents", "set_components",
            "set_custom_model_data", "set_stew_effect", "filtered"));

    /**
     * Rolls a table by its modern id: a data pack's first, then a mod's own source, then 1.12.2's
     * table of that name. Stacks come split to their item's size.
     */
    public static List<ItemStack> roll(WorldServer world, String id, Random random, float luck) {
        return roll(id, random, new LootContext.Builder(world).withLuck(luck).build(), null);
    }

    /** {@link #roll(WorldServer, String, Random, float)} inside a 1.12.2 roll, at an origin (a container's block) or null. */
    public static List<ItemStack> roll(String id, Random random, LootContext legacy, @Nullable net.minecraft.util.math.BlockPos origin) {
        WorldServer world = legacy.getWorld();
        List<ItemStack> out;
        PackLootTables.Found found = PackLootTables.find(id);
        JsonElement own = found == null ? source(id) : null;
        if (found != null) {
            out = roll(found.json, new Context(random, legacy, found.format).at(origin));
        } else if (own != null && own.isJsonObject()) {
            out = roll(own.getAsJsonObject(), new Context(random, legacy, null).at(origin));
        } else {
            String old = ModernPalette.lootTable(id);
            LootTable t = world.getLootTableManager().getLootTableFromLocation(location(old == null ? id : old));
            out = t.generateLootForPools(random, legacy);
        }
        List<ItemStack> split = new ArrayList<ItemStack>();
        for (ItemStack stack : out) {
            while (stack.getCount() > stack.getMaxStackSize()) {
                split.add(stack.splitStack(stack.getMaxStackSize()));
            }
            if (!stack.isEmpty()) {
                split.add(stack);
            }
        }
        return split;
    }

    @Nullable
    private static JsonElement source(String id) {
        for (TableSource s : SOURCES) {
            JsonElement json = s.table(id);
            if (json != null) {
                return json;
            }
        }
        return null;
    }

    /** One roll: the random, the 1.12.2 context it came from, and the format of the pack the table is from. */
    public static final class Context {
        public final Random random;
        @Nullable
        public final LootContext legacy;
        /** The pack's format; null reads ids as today's. */
        @Nullable
        public final PackFormat format;
        /** A block drop's world, when there is no 1.12.2 loot context. */
        @Nullable
        private WorldServer blockWorld;
        /** The tool that broke the block, or EMPTY. */
        private ItemStack tool = ItemStack.EMPTY;
        int depth;
        @Nullable
        private net.minecraft.util.math.BlockPos origin;
        /** The broken block's block entity as NBT, or null. Since 1.9.0. */
        @Nullable
        private net.minecraft.nbt.NBTTagCompound blockEntity;
        /** The entity a predicate is about ({@code this}), when there is no 1.12.2 loot context. Since 1.9.0. */
        @Nullable
        private Entity self;
        /** The broken block, or null. Since 1.9.0. */
        @Nullable
        private net.minecraft.block.state.IBlockState state;

        /** The block a roll or a predicate is about ({@code block_state_property}, {@code match_block}). Since 1.9.0. */
        public Context withState(@Nullable net.minecraft.block.state.IBlockState state) {
            this.state = state;
            return this;
        }

        /**
         * A predicate about an entity (an advancement's player, an entity test's list of loot conditions): {@code this}
         * is the entity (null for none, with an origin), the origin is where distances count from (the entity itself
         * with none). Since 1.9.0.
         */
        public Context about(@Nullable Entity entity, WorldServer world, @Nullable net.minecraft.util.math.Vec3d origin) {
            this.self = entity;
            this.blockWorld = world;
            this.origin = origin == null ? new net.minecraft.util.math.BlockPos(entity) : new net.minecraft.util.math.BlockPos(origin);
            return this;
        }

        /** {@code this} of a block's drops: who broke it, or null. Since 1.9.0. */
        public Context by(@Nullable Entity entity) {
            this.self = entity;
            return this;
        }

        /** The broken block's block entity, saved as NBT (null for none), for the copy functions. Since 1.9.0. */
        public Context withBlockEntity(@Nullable net.minecraft.nbt.NBTTagCompound nbt) {
            this.blockEntity = nbt;
            return this;
        }

        @Nullable
        net.minecraft.nbt.NBTTagCompound blockEntity() {
            return this.blockEntity;
        }

        /** The roll's origin (a container's or a block's position). */
        public Context at(@Nullable net.minecraft.util.math.BlockPos origin) {
            this.origin = origin;
            return this;
        }

        /** @return the origin; else the looted entity's or the player's block; null with none */
        @Nullable
        public net.minecraft.util.math.BlockPos origin() {
            if (this.origin != null) {
                return this.origin;
            }
            Entity e = this.legacy == null ? null : this.legacy.getLootedEntity() != null ? this.legacy.getLootedEntity() : this.legacy.getKillerPlayer();
            return e == null ? null : new net.minecraft.util.math.BlockPos(e);
        }

        public Context(Random random, @Nullable LootContext legacy, @Nullable PackFormat format) {
            this.random = random;
            this.legacy = legacy;
            this.format = format;
        }

        /** The same roll, reading ids at another file's format (a referenced predicate or item modifier). Since 1.9.0. */
        Context reading(@Nullable PackFormat other) {
            Context c = new Context(this.random, this.legacy, other);
            c.blockWorld = this.blockWorld;
            c.tool = this.tool;
            c.depth = this.depth;
            c.origin = this.origin;
            c.blockEntity = this.blockEntity;
            c.self = this.self;
            c.state = this.state;
            return c;
        }

        /** A block broken with this tool (EMPTY for none: a hand, a piston, an explosion). */
        public Context forBlock(WorldServer world, ItemStack tool) {
            this.blockWorld = world;
            this.tool = tool == null ? ItemStack.EMPTY : tool;
            return this;
        }

        /** @return the tool's level of an enchantment (today's id), 0 with no tool */
        int toolLevel(String enchantment) {
            Enchantment e = enchantment(enchantment);
            return e == null || this.tool.isEmpty() ? 0 : EnchantmentHelper.getEnchantmentLevel(e, this.tool);
        }

        float luck() {
            return this.legacy == null ? 0.0F : this.legacy.getLuck();
        }

        int looting() {
            return this.legacy == null ? 0 : Math.max(0, this.legacy.getLootingModifier());
        }

        boolean killedByPlayer() {
            return this.legacy != null && this.legacy.getKillerPlayer() != null;
        }

        /** {@code this}: the entity the roll is about; a container's is the player who opens it. */
        @Nullable
        Entity entity() {
            if (this.self != null || this.legacy == null) {
                return this.self;
            }
            return this.legacy.getLootedEntity() != null ? this.legacy.getLootedEntity() : this.legacy.getKillerPlayer();
        }

        /** {@code entity} of entity_properties: this, the killer (attacker), the direct killer, the killer player. */
        @Nullable
        Entity entity(String which) {
            switch (which) {
                case "killer":
                case "attacker":
                case "direct_killer":
                case "direct_attacker":
                    return this.legacy == null ? null : this.legacy.getKiller();
                case "killer_player":
                case "attacking_player":
                    return this.legacy == null ? null : this.legacy.getKillerPlayer();
                default:
                    return entity();
            }
        }

        /** The damage that killed the looted entity, or null. Since 1.9.0. */
        @Nullable
        net.minecraft.util.DamageSource damageSource() {
            if (this.legacy == null) {
                return null;
            }
            try {
                return net.minecraftforge.fml.common.ObfuscationReflectionHelper.getPrivateValue(LootContext.class, this.legacy, "field_186503_f");
            } catch (RuntimeException e) {
                return null;
            }
        }

        @Nullable
        public WorldServer world() {
            return this.legacy == null ? this.blockWorld : this.legacy.getWorld();
        }
    }

    /** Rolls a whole table: every pool, then the table's functions. */
    public static List<ItemStack> roll(JsonObject table, Context ctx) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        if (ctx.depth > 16 || !table.has("pools")) {
            return out;
        }
        for (JsonElement p : table.getAsJsonArray("pools")) {
            if (p.isJsonObject()) {
                rollPool(p.getAsJsonObject(), ctx, out, Collections.<Candidate>emptyList());
            }
        }
        return applyFunctions(table, out, ctx);
    }

    // ---- pools and entries

    /** A choice in a pool roll: its weight, and what it adds. */
    interface Candidate {
        int weight();

        void add(List<ItemStack> out, Context ctx);
    }

    /**
     * Rolls one pool into {@code out}: its rolls, each a weighted pick among the entries that expand (and the
     * {@code extra} candidates 1.12.2 code added to the pool), then the pool's functions.
     */
    static void rollPool(JsonObject pool, Context ctx, List<ItemStack> out, List<Candidate> extra) {
        if (!conditions(pool, ctx)) {
            return;
        }
        int rolls = intOf(pool.get("rolls"), ctx, 1) + MathHelper.floor(floatOf(pool.get("bonus_rolls"), ctx, 0.0F) * ctx.luck());
        List<ItemStack> made = new ArrayList<ItemStack>();
        JsonArray entries = pool.has("entries") ? pool.getAsJsonArray("entries") : new JsonArray();
        for (int r = 0; r < rolls; r++) {
            List<Candidate> live = new ArrayList<Candidate>();
            for (JsonElement e : entries) {
                if (e.isJsonObject()) {
                    expand(e.getAsJsonObject(), ctx, live);
                }
            }
            live.addAll(extra);
            Candidate chosen = pick(live, ctx.random);
            if (chosen != null) {
                chosen.add(made, ctx);
            }
        }
        out.addAll(applyFunctions(pool, made, ctx));
    }

    @Nullable
    private static Candidate pick(List<Candidate> live, Random random) {
        if (live.isEmpty()) {
            return null;
        }
        if (live.size() == 1) {
            return live.get(0);
        }
        int total = 0;
        for (Candidate c : live) {
            total += Math.max(0, c.weight());
        }
        if (total <= 0) {
            return null;
        }
        int at = random.nextInt(total);
        for (Candidate c : live) {
            at -= Math.max(0, c.weight());
            if (at < 0) {
                return c;
            }
        }
        return null;
    }

    /** @return true when the entry expanded (its conditions held and, for an item, the item exists) */
    private static boolean expand(JsonObject e, Context ctx, List<Candidate> out) {
        if (!conditions(e, ctx)) {
            return false;
        }
        String type = name(string(e, "type", "item"));
        switch (type) {
            case "alternatives":
                for (JsonElement c : children(e)) {
                    if (c.isJsonObject() && expand(c.getAsJsonObject(), ctx, out)) {
                        return true;
                    }
                }
                return false;
            case "group":
                for (JsonElement c : children(e)) {
                    if (c.isJsonObject()) {
                        expand(c.getAsJsonObject(), ctx, out);
                    }
                }
                return true;
            case "sequence":
                for (JsonElement c : children(e)) {
                    if (c.isJsonObject() && !expand(c.getAsJsonObject(), ctx, out)) {
                        return false;
                    }
                }
                return true;
            case "item": {
                ItemStack stack = item(string(e, "name", "minecraft:air"), ctx.format);
                if (stack.isEmpty()) {
                    return false;
                }
                out.add(leaf(e, ctx, (list, c) -> list.add(stack.copy())));
                return true;
            }
            case "tag": {
                String tag = string(e, "name", "");
                List<ItemStack> stacks = new ArrayList<ItemStack>();
                for (ItemStack s : Tags.item(tag).stacks()) {
                    ItemStack one = s.copy();
                    if (one.getMetadata() == net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE) {
                        one.setItemDamage(0);
                    }
                    stacks.add(one);
                }
                if (e.has("expand") && e.get("expand").getAsBoolean()) {
                    for (ItemStack s : stacks) {
                        out.add(leaf(e, ctx, (list, c) -> list.add(s.copy())));
                    }
                    return !stacks.isEmpty();
                }
                out.add(leaf(e, ctx, (list, c) -> {
                    for (ItemStack s : stacks) {
                        list.add(s.copy());
                    }
                }));
                return true;
            }
            case "loot_table": {
                JsonElement value = e.has("value") ? e.get("value") : e.get("name");
                out.add(leaf(e, ctx, (list, c) -> list.addAll(rollReference(value, c))));
                return true;
            }
            case "empty":
            case "dynamic":
                out.add(leaf(e, ctx, (list, c) -> {
                }));
                return true;
            default:
                report("entry type " + type);
                return false;
        }
    }

    private static JsonArray children(JsonObject e) {
        return e.has("children") ? e.getAsJsonArray("children") : new JsonArray();
    }

    private interface Adds {
        void add(List<ItemStack> out, Context ctx);
    }

    /** A leaf entry: weight and quality with luck, and the entry's functions over what it adds. */
    private static Candidate leaf(JsonObject e, Context ctx, Adds adds) {
        int weight = Math.max(0, MathHelper.floor(intOf(e.get("weight"), ctx, 1) + intOf(e.get("quality"), ctx, 0) * ctx.luck()));
        return new Candidate() {
            @Override
            public int weight() {
                return weight;
            }

            @Override
            public void add(List<ItemStack> out, Context c) {
                List<ItemStack> made = new ArrayList<ItemStack>();
                adds.add(made, c);
                out.addAll(applyFunctions(e, made, c));
            }
        };
    }

    private static List<ItemStack> rollReference(@Nullable JsonElement value, Context ctx) {
        if (value == null) {
            return Collections.emptyList();
        }
        ctx.depth++;
        try {
            if (value.isJsonObject()) {
                return roll(value.getAsJsonObject(), ctx);
            }
            String id = value.getAsString();
            PackLootTables.Found found = PackLootTables.find(id);
            if (found != null) {
                return roll(found.json, ctx.reading(found.format));
            }
            JsonElement own = source(id);
            if (own != null && own.isJsonObject()) {
                return roll(own.getAsJsonObject(), ctx.reading(null));
            }
            WorldServer world = ctx.world();
            if (world == null || ctx.legacy == null) {
                return Collections.emptyList();
            }
            String legacy = ModernPalette.lootTable(id);
            LootTable t = world.getLootTableManager().getLootTableFromLocation(location(legacy == null ? id : legacy));
            return t.generateLootForPools(ctx.random, ctx.legacy);
        } finally {
            ctx.depth--;
        }
    }

    // ---- ids

    /** @return 1.12.2's stack for an item id as a pack of this format names it (count 1), or EMPTY */
    public static ItemStack item(String id, @Nullable PackFormat format) {
        String name = id.indexOf(':') < 0 ? "minecraft:" + id : id;
        Entry today = format == null ? Catalog.item(name) : Catalog.at(format).item(name);
        if (today != null) {
            ItemStack s = Tags.modernStack(today.id);
            if (!s.isEmpty()) {
                return s;
            }
        }
        if ("minecraft:air".equals(name)) {
            return ItemStack.EMPTY;
        }
        return Tags.modernStack(name);
    }

    @Nullable
    static Enchantment enchantment(String id) {
        String name = id.indexOf(':') < 0 ? "minecraft:" + id : id;
        if ("minecraft:sweeping_edge".equals(name)) {
            name = "minecraft:sweeping";
        }
        Enchantment e = Enchantment.getEnchantmentByLocation(name);
        if (e == null && name.startsWith("minecraft:")) {
            e = Tags.familyEnchantment(name);
        }
        return e;
    }

    private static ResourceLocation location(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? new ResourceLocation("minecraft", id) : new ResourceLocation(id.substring(0, colon), id.substring(colon + 1));
    }

    // ---- numbers

    public static float floatOf(@Nullable JsonElement e, Context ctx, float fallback) {
        if (e == null || e.isJsonNull()) {
            return fallback;
        }
        if (e.isJsonPrimitive()) {
            return number(e) ? e.getAsFloat() : (float) ModernNumbers.file(e.getAsString(), ctx, false);
        }
        JsonObject o = e.getAsJsonObject();
        String type = o.has("type") ? name(o.get("type").getAsString()) : (o.has("min") || o.has("max") ? "uniform" : "constant");
        switch (type) {
            case "constant":
                return floatOf(o.get("value"), ctx, fallback);
            case "uniform": {
                float min = floatOf(o.get("min"), ctx, 0.0F);
                float max = floatOf(o.get("max"), ctx, min);
                return max <= min ? min : min + ctx.random.nextFloat() * (max - min);
            }
            case "binomial":
                return binomial(o, ctx);
            case "sum": {
                float sum = 0.0F;
                if (o.has("summands")) {
                    for (JsonElement s : o.getAsJsonArray("summands")) {
                        sum += floatOf(s, ctx, 0.0F);
                    }
                }
                return sum;
            }
            default:
                return (float) ModernNumbers.of(o, type, ctx, false);
        }
    }

    /** A number (or one written as text), not the id of a number provider's file. */
    private static boolean number(JsonElement e) {
        if (e.getAsJsonPrimitive().isNumber()) {
            return true;
        }
        try {
            Double.parseDouble(e.getAsString());
            return true;
        } catch (NumberFormatException x) {
            return false;
        }
    }

    public static int intOf(@Nullable JsonElement e, Context ctx, int fallback) {
        if (e == null || e.isJsonNull()) {
            return fallback;
        }
        if (e.isJsonPrimitive()) {
            if (!number(e)) {
                return (int) ModernNumbers.file(e.getAsString(), ctx, true);
            }
            double n = e.getAsDouble();
            return n == Math.rint(n) ? (int) n : Math.round((float) n);
        }
        JsonObject o = e.getAsJsonObject();
        String type = o.has("type") ? name(o.get("type").getAsString()) : (o.has("min") || o.has("max") ? "uniform" : "constant");
        if ("uniform".equals(type)) {
            int min = o.has("type") ? intOf(o.get("min"), ctx, 0) : MathHelper.floor(floatOf(o.get("min"), ctx, 0.0F));
            int max = o.has("type") ? intOf(o.get("max"), ctx, min) : MathHelper.floor(floatOf(o.get("max"), ctx, min));
            return max <= min ? min : MathHelper.getInt(ctx.random, min, max);
        }
        if ("binomial".equals(type)) {
            return (int) binomial(o, ctx);
        }
        if ("constant".equals(type)) {
            return intOf(o.get("value"), ctx, fallback);
        }
        return "sum".equals(type) ? Math.round(floatOf(e, ctx, fallback)) : (int) Math.round(ModernNumbers.of(o, type, ctx, true));
    }

    private static float binomial(JsonObject o, Context ctx) {
        int n = intOf(o.get("n"), ctx, 0);
        float p = floatOf(o.get("p"), ctx, 0.0F);
        int k = 0;
        for (int i = 0; i < n; i++) {
            if (ctx.random.nextFloat() < p) {
                k++;
            }
        }
        return k;
    }

    /** 1.21's level-based value at an enchantment level. */
    static float levelBased(@Nullable JsonElement e, int level, float fallback) {
        if (e == null || e.isJsonNull()) {
            return fallback;
        }
        if (e.isJsonPrimitive()) {
            return e.getAsFloat();
        }
        JsonObject o = e.getAsJsonObject();
        switch (name(string(o, "type", "constant"))) {
            case "linear":
                return levelBased(o.get("base"), level, 0.0F) + levelBased(o.get("per_level_above_first"), level, 0.0F) * (level - 1);
            case "clamped":
                return MathHelper.clamp(levelBased(o.get("value"), level, 0.0F), levelBased(o.get("min"), level, 0.0F),
                        levelBased(o.get("max"), level, Float.MAX_VALUE));
            case "fraction": {
                float d = levelBased(o.get("denominator"), level, 1.0F);
                return d == 0.0F ? 0.0F : levelBased(o.get("numerator"), level, 0.0F) / d;
            }
            case "levels_squared":
                return level * level + levelBased(o.get("added"), level, 0.0F);
            default:
                return levelBased(o.get("value"), level, fallback);
        }
    }

    // ---- conditions

    /** Tests one loot condition or a list that must all hold (a predicate file's shape). Since 1.9.0. */
    public static boolean test(JsonElement conditions, Context ctx) {
        for (JsonElement c : conditions.isJsonArray() ? conditions.getAsJsonArray() : single(conditions)) {
            if (!holds(c, ctx)) {
                return false;
            }
        }
        return true;
    }

    static boolean conditions(JsonObject holder, Context ctx) {
        JsonArray list = list(holder, "conditions", "condition");
        if (list == null) {
            return true;
        }
        for (JsonElement c : list) {
            if (!holds(c, ctx)) {
                return false;
            }
        }
        return true;
    }

    /** One condition, 26.3's id of a predicate file, or a list that must all hold; nothing holds. */
    static boolean holds(@Nullable JsonElement c, Context ctx) {
        if (c == null || c.isJsonNull()) {
            return true;
        }
        if (c.isJsonArray()) {
            return test(c, ctx);
        }
        return c.isJsonPrimitive() ? reference(c.getAsString(), ctx) : condition(c.getAsJsonObject(), ctx);
    }

    /** {@code terms}: a list, or 26.3's one condition or predicate id. */
    private static JsonArray terms(JsonObject c) {
        JsonElement t = c.get("terms");
        return t == null ? new JsonArray() : t.isJsonArray() ? t.getAsJsonArray() : single(t);
    }

    /**
     * {@code random_chance}, {@code random_chance_with_looting}, {@code random_chance_with_enchanted_bonus},
     * {@code killed_by_player}, {@code inverted}, {@code any_of}/{@code alternative}, {@code all_of},
     * {@code survives_explosion} (no explosion rolls these tables), {@code table_bonus} (no tool: its first chance),
     * {@code entity_properties} and {@code location_check} (through ModernPredicates), {@code value_check}
     * (26.3's {@code int_value_check}, {@code float_value_check}), {@code time_check}, {@code weather_check},
     * {@code block_state_property} and 26.3's {@code match_block} (the broken block); {@code match_tool}
     * and {@code damage_source_properties} are false (no tool or source to test here).
     */
    static boolean condition(JsonObject c, Context ctx) {
        String type = name(string(c, "condition", string(c, "type", "")));
        Condition own = CONDITIONS.get(type);
        if (own != null) {
            return own.test(c, ctx);
        }
        switch (type) {
            case "random_chance":
                return ctx.random.nextFloat() < floatOf(c.get("chance"), ctx, 1.0F);
            case "random_chance_with_looting":
                return ctx.random.nextFloat() < floatOf(c.get("chance"), ctx, 0.0F) + ctx.looting() * floatOf(c.get("looting_multiplier"), ctx, 0.0F);
            case "random_chance_with_enchanted_bonus": {
                int level = isLooting(string(c, "enchantment", "minecraft:looting")) ? ctx.looting() : 0;
                float chance = level > 0 ? levelBased(c.get("enchanted_chance"), level, 0.0F)
                        : floatOf(c.get("unenchanted_chance"), ctx, 0.0F);
                return ctx.random.nextFloat() < chance;
            }
            case "killed_by_player": {
                boolean inverse = c.has("inverse") && c.get("inverse").getAsBoolean();
                return ctx.killedByPlayer() != inverse;
            }
            case "inverted":
                return c.has("term") && !holds(c.get("term"), ctx);
            case "alternative":
            case "any_of":
                for (JsonElement t : terms(c)) {
                    if (holds(t, ctx)) {
                        return true;
                    }
                }
                return false;
            case "all_of":
                for (JsonElement t : terms(c)) {
                    if (!holds(t, ctx)) {
                        return false;
                    }
                }
                return true;
            case "survives_explosion":
                return true;
            case "table_bonus": {
                JsonArray chances = c.getAsJsonArray("chances");
                if (chances == null || chances.size() == 0) {
                    return false;
                }
                int level = ctx.toolLevel(string(c, "enchantment", "minecraft:fortune"));
                return ctx.random.nextFloat() < chances.get(Math.min(level, chances.size() - 1)).getAsFloat();
            }
            case "entity_properties":
                return entityProperties(c, ctx);
            case "weather_check": {
                WorldServer w = ctx.world();
                if (w == null) {
                    return false;
                }
                return (!c.has("raining") || c.get("raining").getAsBoolean() == w.isRaining())
                        && (!c.has("thundering") || c.get("thundering").getAsBoolean() == w.isThundering());
            }
            case "match_tool":
                return matchTool(c.has("predicate") && c.get("predicate").isJsonObject() ? c.getAsJsonObject("predicate") : new JsonObject(), ctx);
            case "damage_source_properties": {
                net.minecraft.util.DamageSource source = ctx.damageSource();
                net.minecraft.util.math.BlockPos at = ctx.origin();
                return source != null && (!c.has("predicate") || com.exiledradio.backportcore.predicate.ModernPredicates.damageSource(
                        c.getAsJsonObject("predicate"), source, at == null ? null : new net.minecraft.util.math.Vec3d(at), ctx.format));
            }
            case "entity_scores":
                return entityScores(c, ctx);
            case "reference":
                return reference(string(c, "name", string(c, "id", "")), ctx);
            case "block_state_property":
                return ctx.state != null && (!c.has("block") || com.exiledradio.backportcore.predicate.ModernPredicates.isBlock(
                        c.get("block").getAsString(), ctx.state, ctx.format))
                        && (!c.has("properties") || com.exiledradio.backportcore.predicate.ModernPredicates.state(c.getAsJsonObject("properties"), ctx.state));
            case "match_block":
                return ctx.state != null && com.exiledradio.backportcore.predicate.ModernPredicates.matchBlock(
                        c.has("predicate") ? c.getAsJsonObject("predicate") : c, ctx.state, ctx.format);
            case "int_value_check":
            case "float_value_check": {
                boolean whole = "int_value_check".equals(type);
                JsonElement test = c.has("test") ? c.get("test") : c.get("range");
                float value = whole ? intOf(c.get("value"), ctx, 0) : floatOf(c.get("value"), ctx, 0.0F);
                if (test != null && (test.isJsonPrimitive() || test.isJsonObject() && test.getAsJsonObject().has("type"))) {
                    return value == (whole ? intOf(test, ctx, 0) : floatOf(test, ctx, 0.0F));
                }
                return com.exiledradio.backportcore.predicate.ModernPredicates.within(range(test, ctx), value);
            }
            case "location_check": {
                WorldServer w = ctx.world();
                net.minecraft.util.math.BlockPos at = ctx.origin();
                if (w == null || at == null) {
                    return false;
                }
                at = at.add(c.has("offsetX") ? c.get("offsetX").getAsInt() : 0, c.has("offsetY") ? c.get("offsetY").getAsInt() : 0,
                        c.has("offsetZ") ? c.get("offsetZ").getAsInt() : 0);
                return !c.has("predicate") || com.exiledradio.backportcore.predicate.ModernPredicates.location(c.getAsJsonObject("predicate"), w, at, ctx.format);
            }
            case "value_check":
                return com.exiledradio.backportcore.predicate.ModernPredicates.within(range(c.get("range"), ctx), floatOf(c.get("value"), ctx, 0.0F));
            case "time_check": {
                WorldServer w = ctx.world();
                if (w == null) {
                    return false;
                }
                long time = w.getWorldTime();
                if (c.has("period")) {
                    time %= c.get("period").getAsLong();
                }
                return com.exiledradio.backportcore.predicate.ModernPredicates.within(range(c.get("value"), ctx), time);
            }
            default:
                report("condition " + type);
                return false;
        }
    }

    /** {@code entity_scores}: an entity's scoreboard scores, each a number or a range. */
    private static boolean entityScores(JsonObject c, Context ctx) {
        Entity e = ctx.entity(string(c, "entity", "this"));
        WorldServer w = ctx.world();
        if (e == null || w == null || !c.has("scores")) {
            return false;
        }
        net.minecraft.scoreboard.Scoreboard board = w.getScoreboard();
        String name = e instanceof net.minecraft.entity.player.EntityPlayer ? e.getName() : e.getCachedUniqueIdString();
        for (Map.Entry<String, JsonElement> s : c.getAsJsonObject("scores").entrySet()) {
            net.minecraft.scoreboard.ScoreObjective objective = board.getObjective(s.getKey());
            if (objective == null || !board.entityHasObjective(name, objective)) {
                return false;
            }
            int score = board.getOrCreateScore(name, objective).getScorePoints();
            if (!com.exiledradio.backportcore.predicate.ModernPredicates.within(range(s.getValue(), ctx), score)) {
                return false;
            }
        }
        return true;
    }

    private static final String[] PREDICATES = {"predicate", "predicates"};
    private static final String[] ITEM_MODIFIERS = {"item_modifier", "item_modifiers"};

    /**
     * {@code reference}: a data pack's predicate file ({@code data/<ns>/predicate/<path>.json}, 1.15-1.20's
     * {@code predicates/}), one condition or a list that must all hold, read at that file's format. A name no pack
     * has is false. Since 1.9.0.
     */
    private static boolean reference(String id, Context ctx) {
        com.exiledradio.backportcore.datapack.PackFiles.Found f = com.exiledradio.backportcore.datapack.PackFiles.find(PREDICATES, id);
        if (f == null) {
            report("predicate " + id + " (no pack has it)");
            return false;
        }
        if (ctx.depth > 16) {
            return false;
        }
        Context sub = ctx.reading(f.format);
        sub.depth = ctx.depth + 1;
        for (JsonElement e : f.json.isJsonArray() ? f.json.getAsJsonArray() : single(f.json)) {
            if (!holds(e, sub)) {
                return false;
            }
        }
        return true;
    }

    /**
     * {@code reference}: a data pack's item modifier file ({@code data/<ns>/item_modifier/<path>.json}, 1.17-1.20's
     * {@code item_modifiers/}), one function or a list, read at that file's format. A name no pack has leaves the
     * item as it is. Since 1.9.0.
     */
    @Nullable
    private static ItemStack referenceFunction(String id, ItemStack stack, Context ctx) {
        com.exiledradio.backportcore.datapack.PackFiles.Found f = com.exiledradio.backportcore.datapack.PackFiles.find(ITEM_MODIFIERS, id);
        if (f == null) {
            report("item modifier " + id + " (no pack has it)");
            return stack;
        }
        if (ctx.depth > 16) {
            return stack;
        }
        Context sub = ctx.reading(f.format);
        sub.depth = ctx.depth + 1;
        return functions(f.json.isJsonArray() ? f.json.getAsJsonArray() : single(f.json), stack, sub);
    }

    /**
     * Tests a stack against an item predicate of today's game, as a pack of this format writes it (see
     * {@link #matchTool}); for advancements and other mods. Since 1.9.0.
     */
    public static boolean itemMatches(JsonObject predicate, ItemStack stack, @Nullable PackFormat format) {
        Context ctx = new Context(new Random(0), null, format);
        ctx.tool = stack == null ? ItemStack.EMPTY : stack;
        return matchTool(predicate, ctx);
    }

    /** A number or a {@code {min, max}} range (an end left out is open). */
    private static boolean within(JsonElement range, float value) {
        if (range.isJsonPrimitive()) {
            return value == range.getAsFloat();
        }
        JsonObject o = range.getAsJsonObject();
        return (!o.has("min") || value >= o.get("min").getAsFloat()) && (!o.has("max") || value <= o.get("max").getAsFloat());
    }

    /**
     * An item predicate on the tool: {@code items} (an id, a list, or 1.20.5's {@code #tag}), 1.13-1.20's {@code tag},
     * {@code enchantments} and 1.20.5's {@code predicates."minecraft:enchantments"} with {@code levels}. Any other
     * test makes it false.
     */
    private static boolean matchTool(JsonObject p, Context ctx) {
        ItemStack tool = ctx.tool;
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            switch (e.getKey()) {
                case "items": {
                    JsonElement items = e.getValue();
                    if (tool.isEmpty()) {
                        // today's empty stack is air: "items": "minecraft:air" tests for an empty hand
                        boolean air = false;
                        if (!(items.isJsonPrimitive() && items.getAsString().startsWith("#"))) {
                            for (JsonElement i : items.isJsonArray() ? items.getAsJsonArray() : single(items)) {
                                String id = i.getAsString();
                                air |= id.equals("air") || id.equals("minecraft:air");
                            }
                        }
                        if (!air) {
                            return false;
                        }
                        break;
                    }
                    if (items.isJsonPrimitive() && items.getAsString().startsWith("#")) {
                        if (!Tags.item(items.getAsString().substring(1)).contains(tool)) {
                            return false;
                        }
                        break;
                    }
                    boolean any = false;
                    for (JsonElement i : items.isJsonArray() ? items.getAsJsonArray() : single(items)) {
                        ItemStack want = item(i.getAsString(), ctx.format);
                        any |= !want.isEmpty() && want.getItem() == tool.getItem()
                                && (!want.getHasSubtypes() || want.getMetadata() == tool.getMetadata());
                    }
                    if (!any) {
                        return false;
                    }
                    break;
                }
                case "tag":
                    if (tool.isEmpty() || !Tags.item(e.getValue().getAsString()).contains(tool)) {
                        return false;
                    }
                    break;
                case "item": { // 1.13-1.16's single item
                    ItemStack want = tool.isEmpty() ? ItemStack.EMPTY : item(e.getValue().getAsString(), ctx.format);
                    if (want.isEmpty() || want.getItem() != tool.getItem() || want.getHasSubtypes() && want.getMetadata() != tool.getMetadata()) {
                        return false;
                    }
                    break;
                }
                case "count":
                    if (!within(e.getValue(), tool.isEmpty() ? 0 : tool.getCount())) {
                        return false;
                    }
                    break;
                case "durability":
                    if (tool.isEmpty() || !tool.isItemStackDamageable() || !within(e.getValue(), tool.getMaxDamage() - tool.getItemDamage())) {
                        return false;
                    }
                    break;
                case "nbt": {
                    // Through the codec's reader: 1.14's single-quoted strings read too.
                    NBTTagCompound want = Components.nbt(e.getValue());
                    if (want == null) {
                        report("match_tool nbt that does not read");
                        return false;
                    }
                    if (tool.isEmpty() || !oldNbtMatches(want, tool, ctx.format)) {
                        return false;
                    }
                    break;
                }
                case "potion": {
                    ResourceLocation have = tool.isEmpty() ? null : PotionType.REGISTRY.getNameForObject(PotionUtils.getPotionFromItem(tool));
                    if (have == null || !name(e.getValue().getAsString()).equals(name(have.toString()))) {
                        return false;
                    }
                    break;
                }
                case "enchantments":
                    if (!enchantmentTests(e.getValue(), "enchantment", ctx)) {
                        return false;
                    }
                    break;
                case "predicates":
                    // 1.20.5's sub-predicates, through the components codec.
                    if (tool.isEmpty() || !Components.matchesPredicates(tool, e.getValue().getAsJsonObject(), ctx.format)) {
                        return false;
                    }
                    break;
                case "components":
                    if (tool.isEmpty() || !Components.matches(tool, e.getValue().getAsJsonObject(), ctx.format)) {
                        return false;
                    }
                    break;
                default:
                    report("match_tool test " + e.getKey());
                    return false;
            }
        }
        return true;
    }

    /**
     * 1.13-1.20.4's {@code nbt} test: the NBT as 1.12.2 keeps it ({@link Components#applyOldTag}) is part of the
     * stack's, and its {@code Damage}, if any, is the stack's damage.
     */
    private static boolean oldNbtMatches(NBTTagCompound want, ItemStack tool, @Nullable PackFormat format) {
        ItemStack expect = Components.applyOldTag(new ItemStack(tool.getItem(), 1, tool.getMetadata()), want, format);
        if (want.hasKey("Damage", 99) && expect.getItemDamage() != tool.getItemDamage()) {
            return false;
        }
        return net.minecraft.nbt.NBTUtil.areNBTEquals(expect.getTagCompound(), tool.getTagCompound(), true);
    }

    private static JsonArray single(JsonElement e) {
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }

    /** Each test: the tool's level of {@code key}'s enchantment (any, with none named) within {@code levels}. */
    private static boolean enchantmentTests(JsonElement tests, String key, Context ctx) {
        for (JsonElement t : tests.isJsonArray() ? tests.getAsJsonArray() : single(tests)) {
            JsonObject o = t.getAsJsonObject();
            int level;
            if (o.has(key) && o.get(key).isJsonPrimitive()) {
                level = ctx.toolLevel(o.get(key).getAsString());
            } else {
                level = ctx.tool.isEmpty() ? 0 : EnchantmentHelper.getEnchantments(ctx.tool).size() > 0 ? 1 : 0;
            }
            int min = 1;
            int max = Integer.MAX_VALUE;
            if (o.has("levels")) {
                JsonElement l = o.get("levels");
                if (l.isJsonPrimitive()) {
                    min = max = l.getAsInt();
                } else {
                    JsonObject lo = l.getAsJsonObject();
                    min = lo.has("min") ? lo.get("min").getAsInt() : 1;
                    max = lo.has("max") ? lo.get("max").getAsInt() : Integer.MAX_VALUE;
                }
            }
            if (level < min || level > max) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLooting(String id) {
        return "minecraft:looting".equals(id.indexOf(':') < 0 ? "minecraft:" + id : id);
    }

    /** {@code entity_properties}: today's entity predicate ({@link com.exiledradio.backportcore.predicate.ModernPredicates#entity}). */
    private static boolean entityProperties(JsonObject c, Context ctx) {
        Entity entity = ctx.entity(string(c, "entity", "this"));
        net.minecraft.util.math.BlockPos o = ctx.origin();
        return com.exiledradio.backportcore.predicate.ModernPredicates.entity(c.get("predicate"), entity,
                o == null ? null : new net.minecraft.util.math.Vec3d(o.getX() + 0.5, o.getY(), o.getZ() + 0.5), ctx.format);
    }

    /** A range whose ends may be number providers, as numbers. */
    private static JsonElement range(@Nullable JsonElement r, Context ctx) {
        if (r == null || !r.isJsonObject()) {
            return r;
        }
        JsonObject out = new JsonObject();
        if (r.getAsJsonObject().has("min")) {
            out.addProperty("min", floatOf(r.getAsJsonObject().get("min"), ctx, 0.0F));
        }
        if (r.getAsJsonObject().has("max")) {
            out.addProperty("max", floatOf(r.getAsJsonObject().get("max"), ctx, 0.0F));
        }
        return out;
    }

    // ---- functions

    static List<ItemStack> applyFunctions(JsonObject holder, List<ItemStack> made, Context ctx) {
        JsonArray list = list(holder, "functions", "modifier");
        if (list == null || made.isEmpty()) {
            return made;
        }
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack stack : made) {
            ItemStack s = functions(list, stack, ctx);
            if (s != null && !s.isEmpty()) {
                out.add(s);
            }
        }
        return out;
    }

    /**
     * One loot function or item modifier entry of today's game on a stack, its conditions first (villager trades'
     * {@code given_item_modifier}).
     *
     * @return the stack it makes, or null when it discards the item
     * @since 1.9.0
     */
    @Nullable
    public static ItemStack applyFunction(JsonObject fn, ItemStack stack, Context ctx) {
        if (!conditions(fn, ctx)) {
            return stack;
        }
        ItemStack out = function(fn, stack, ctx);
        return out == null || out.isEmpty() ? null : out;
    }

    /**
     * Applies an item modifier as today's {@code /item modify} does: one function or a list, in today's form, about
     * {@code self} (or nothing) at {@code origin}. Since 1.9.0.
     *
     * @return the changed stack, EMPTY when a function removes it
     */
    public static ItemStack modify(JsonElement modifier, ItemStack stack, WorldServer world, @Nullable Entity self,
            @Nullable net.minecraft.util.math.Vec3d origin, @Nullable PackFormat format) {
        Context ctx = new Context(world.rand, null, format);
        if (self != null) {
            ctx.about(self, world, origin);
        } else {
            ctx.blockWorld = world;
            ctx.origin = origin == null ? null : new net.minecraft.util.math.BlockPos(origin);
        }
        ItemStack out = functions(modifier.isJsonArray() ? modifier.getAsJsonArray() : single(modifier), stack.copy(), ctx);
        return out == null ? ItemStack.EMPTY : out;
    }

    /** A data pack's item modifier file by id, or null. Since 1.9.0. */
    @Nullable
    public static com.exiledradio.backportcore.datapack.PackFiles.Found itemModifier(String id) {
        return com.exiledradio.backportcore.datapack.PackFiles.find(ITEM_MODIFIERS, id);
    }

    @Nullable
    static ItemStack functions(JsonArray list, ItemStack stack, Context ctx) {
        for (JsonElement f : list) {
            if (!f.isJsonObject()) {
                // 26.3 writes an item modifier file's id in place of a function
                stack = f.isJsonPrimitive() ? referenceFunction(f.getAsString(), stack, ctx) : stack;
                if (stack == null || stack == ItemStack.EMPTY) {
                    return null;
                }
                continue;
            }
            JsonObject fn = f.getAsJsonObject();
            if (!conditions(fn, ctx)) {
                continue;
            }
            stack = stack.isEmpty() && dresses(fn) ? dressed(fn, stack, ctx) : function(fn, stack, ctx);
            if (stack == null || stack == ItemStack.EMPTY) {
                return null;
            }
        }
        return stack;
    }

    /** Whether a function is about what the item is, not how many: a count of none so far is not the end ("0 to 1, and more with Looting"). */
    private static boolean dresses(JsonObject fn) {
        String n = name(string(fn, "function", string(fn, "type", "")));
        return n.startsWith("set_") && !n.equals("set_count") || n.startsWith("enchant_") || n.startsWith("copy_") || n.equals("furnace_smelt")
                || n.equals("exploration_map") || n.equals("fill_player_head") || n.equals("toggle_tooltips");
    }

    /** 1.12.2 takes a stack of none for air: the function sees one of it, and there are none again after. */
    @Nullable
    private static ItemStack dressed(JsonObject fn, ItemStack stack, Context ctx) {
        stack.setCount(1);
        ItemStack out = function(fn, stack, ctx);
        if (out != null && out != ItemStack.EMPTY) {
            out.setCount(0);
        }
        return out;
    }

    /**
     * {@code set_count}, {@code set_damage}, {@code set_name}, {@code set_lore}, {@code set_enchantments},
     * {@code enchant_randomly} (1.13's {@code enchantments}, 1.20.5's {@code options}), {@code enchant_with_levels},
     * {@code set_potion}, {@code set_nbt}/{@code set_custom_data}, {@code furnace_smelt}, {@code looting_enchant} and
     * 1.21's {@code enchanted_count_increase}, {@code limit_count}, {@code set_item}, {@code sequence},
     * {@code discard}, and the item data ones in {@link ItemFunctions}; those in {@link #KEEP} leave the item as it is.
     */
    @Nullable
    static ItemStack function(JsonObject fn, ItemStack stack, Context ctx) {
        String type = name(string(fn, "function", string(fn, "type", "")));
        if ("set_components".equals(type) && fn.has("components") && fn.get("components").isJsonObject()) {
            // Core's codec first; a mod's own set_components (Tricky Trials' trims before Core 1.9.0) then sees the
            // result, and writing a trim again changes nothing.
            stack = Components.apply(stack, fn.getAsJsonObject("components"), ctx.format);
            if (stack.isEmpty()) {
                return stack;
            }
        }
        List<Function> own = FUNCTIONS.get(type);
        if (own != null) {
            for (Function f : own) {
                ItemStack made = f.apply(fn, stack, ctx);
                if (made != PASS) {
                    return made;
                }
            }
        }
        switch (type) {
            case "reference":
                return referenceFunction(string(fn, "name", string(fn, "id", "")), stack, ctx);
            case "exploration_map":
                return explorationMap(fn, stack, ctx);
            case "set_count": {
                int count = intOf(fn.get("count"), ctx, 1);
                stack.setCount(Math.max(0, fn.has("add") && fn.get("add").getAsBoolean() ? stack.getCount() + count : count));
                return stack;
            }
            case "set_damage": {
                if (stack.isItemStackDamageable()) {
                    float f = floatOf(fn.get("damage"), ctx, 1.0F);
                    if (fn.has("add") && fn.get("add").getAsBoolean()) {
                        f += 1.0F - (float) stack.getItemDamage() / stack.getMaxDamage();
                    }
                    stack.setItemDamage(MathHelper.floor((1.0F - MathHelper.clamp(f, 0.0F, 1.0F)) * stack.getMaxDamage()));
                }
                return stack;
            }
            case "set_name": {
                // 1.20.5's target: custom_name (the default) or item_name. The text reads through the components
                // codec, as a loot function's component JSON (a string is plain text unless it is JSON).
                if (fn.has("name")) {
                    JsonObject c = new JsonObject();
                    c.add("item_name".equals(name(string(fn, "target", "custom_name"))) ? "minecraft:item_name" : "minecraft:custom_name", fn.get("name"));
                    return Components.apply(stack, c, null);
                }
                return stack;
            }
            case "set_lore":
                return setLore(fn, stack);
            case "set_enchantments": {
                List<EnchantmentData> list = new ArrayList<EnchantmentData>();
                if (fn.has("enchantments") && fn.get("enchantments").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e : fn.getAsJsonObject("enchantments").entrySet()) {
                        Enchantment ench = enchantment(e.getKey());
                        int level = intOf(e.getValue(), ctx, 1);
                        if (ench != null && level > 0) {
                            list.add(new EnchantmentData(ench, level));
                        }
                    }
                }
                return enchant(stack, list);
            }
            case "enchant_randomly":
                return enchantRandomly(fn, stack, ctx);
            case "enchant_with_levels": {
                // 1.13-1.20: "treasure", false unless set. 1.21: "options", the enchanting table's
                // when unset; #on_random_loot and #treasure take in treasure enchantments too.
                boolean treasure = fn.has("treasure") ? fn.get("treasure").getAsBoolean()
                        : fn.has("options") && fn.get("options").toString().matches(".*(on_random_loot|treasure).*");
                return EnchantmentHelper.addRandomEnchantment(ctx.random, stack, intOf(fn.get("levels"), ctx, 1), treasure);
            }
            case "set_potion":
                return withPotion(stack, string(fn, "id", "minecraft:empty"));
            case "set_nbt":
                // 1.13-1.20.4 item NBT: enchantments by id, JSON names, Damage in the tag... as 1.12.2 keeps them.
                return withOldTag(stack, fn.get("tag"), ctx);
            case "set_custom_data":
                return withTag(stack, fn.get("tag"));
            case "set_components":
                // Applied above, before a mod's own.
                return stack;
            case "set_custom_model_data":
                return setCustomModelData(fn, stack, ctx);
            case "set_stew_effect":
                return setStewEffect(fn, stack, ctx);
            case "furnace_smelt": {
                ItemStack smelted = FurnaceRecipes.instance().getSmeltingResult(stack);
                if (smelted.isEmpty()) {
                    return stack;
                }
                ItemStack out = smelted.copy();
                out.setCount(stack.getCount());
                return out;
            }
            case "looting_enchant":
                return looting(fn, stack, ctx);
            case "enchanted_count_increase":
                return isLooting(string(fn, "enchantment", "minecraft:looting")) ? looting(fn, stack, ctx) : stack;
            case "limit_count": {
                JsonElement limit = fn.get("limit");
                if (limit != null && limit.isJsonObject()) {
                    JsonObject l = limit.getAsJsonObject();
                    int count = stack.getCount();
                    if (l.has("min")) {
                        count = Math.max(count, intOf(l.get("min"), ctx, count));
                    }
                    if (l.has("max")) {
                        count = Math.min(count, intOf(l.get("max"), ctx, count));
                    }
                    stack.setCount(count);
                } else if (limit != null) {
                    stack.setCount(Math.min(stack.getCount(), intOf(limit, ctx, stack.getCount())));
                }
                return stack;
            }
            case "apply_bonus":
                return applyBonus(fn, stack, ctx);
            case "set_item": {
                ItemStack other = item(string(fn, "item", "minecraft:air"), ctx.format);
                if (other.isEmpty()) {
                    return stack;
                }
                other.setCount(stack.getCount());
                return other;
            }
            case "discard":
                return ItemStack.EMPTY;
            case "set_attributes":
                return ItemFunctions.setAttributes(fn, stack, ctx);
            case "set_book_cover":
                return ItemFunctions.setBookCover(fn, stack);
            case "set_written_book_pages":
                return ItemFunctions.setWrittenPages(fn, stack);
            case "set_writable_book_pages":
                return ItemFunctions.setWritablePages(fn, stack);
            case "set_fireworks":
                return ItemFunctions.setFireworks(fn, stack);
            case "set_firework_explosion":
                return ItemFunctions.setFireworkExplosion(fn, stack);
            case "set_banner_pattern":
                return ItemFunctions.setBannerPattern(fn, stack);
            case "set_loot_table":
                return ItemFunctions.setLootTable(fn, stack);
            case "fill_player_head":
                return ItemFunctions.fillPlayerHead(fn, stack, ctx);
            case "toggle_tooltips":
                return ItemFunctions.toggleTooltips(fn, stack);
            case "set_random_potion":
                return ItemFunctions.setRandomPotion(fn, stack, ctx);
            case "copy_name":
                return BlockEntityFunctions.copyName(fn, stack, ctx);
            case "copy_nbt":
            case "copy_custom_data":
                return BlockEntityFunctions.copyData(fn, stack, ctx);
            case "copy_components":
                return BlockEntityFunctions.copyComponents(fn, stack, ctx);
            case "set_contents":
                return BlockEntityFunctions.setContents(fn, stack, ctx);
            case "modify_contents":
                return BlockEntityFunctions.modifyContents(fn, stack, ctx);
            case "filtered": {
                JsonObject filter = fn.has("item_filter") ? fn.getAsJsonObject("item_filter") : new JsonObject();
                boolean pass = itemMatches(filter, stack, ctx.format);
                JsonArray list = pass && fn.has("modifier") ? list(fn, "modifiers", "modifier") : list(fn, "", pass ? "on_pass" : "on_fail");
                return list != null ? functions(list, stack, ctx) : stack;
            }
            case "sequence":
            {
                JsonArray list = list(fn, "functions", "modifier");
                return list != null ? functions(list, stack, ctx) : stack;
            }
            default:
                if (!KEEP.contains(type)) {
                    report("function " + type);
                }
                return stack;
        }
    }

    /** Fortune's formulas: {@code ore_drops}, {@code uniform_bonus_count}, {@code binomial_with_bonus_count}. */
    private static ItemStack applyBonus(JsonObject fn, ItemStack stack, Context ctx) {
        int level = ctx.toolLevel(string(fn, "enchantment", "minecraft:fortune"));
        JsonObject params = fn.has("parameters") ? fn.getAsJsonObject("parameters") : new JsonObject();
        int count = stack.getCount();
        switch (name(string(fn, "formula", ""))) {
            case "ore_drops":
                if (level > 0) {
                    count *= Math.max(ctx.random.nextInt(level + 2) - 1, 0) + 1;
                }
                break;
            case "uniform_bonus_count":
                count += ctx.random.nextInt(Math.round(params.has("bonusMultiplier") ? params.get("bonusMultiplier").getAsFloat() : 1.0F) * level + 1);
                break;
            case "binomial_with_bonus_count": {
                int n = level + (params.has("extra") ? params.get("extra").getAsInt() : 0);
                float p = params.has("probability") ? params.get("probability").getAsFloat() : 0.5F;
                for (int i = 0; i < n; i++) {
                    if (ctx.random.nextFloat() < p) {
                        count++;
                    }
                }
                break;
            }
            default:
                report("apply_bonus formula " + string(fn, "formula", ""));
                break;
        }
        stack.setCount(count);
        return stack;
    }

    private static ItemStack looting(JsonObject fn, ItemStack stack, Context ctx) {
        int looting = ctx.looting();
        if (looting <= 0 || !ctx.killedByPlayer() && ctx.legacy != null && ctx.legacy.getKiller() == null) {
            return stack;
        }
        float add = floatOf(fn.get("count"), ctx, 0.0F) * looting;
        int count = stack.getCount() + Math.round(add);
        int limit = fn.has("limit") ? fn.get("limit").getAsInt() : 0;
        stack.setCount(limit > 0 ? Math.min(count, limit) : count);
        return stack;
    }

    private static ItemStack enchantRandomly(JsonObject fn, ItemStack stack, Context ctx) {
        boolean book = stack.getItem() == Items.BOOK;
        List<Enchantment> options = new ArrayList<Enchantment>();
        JsonElement listed = fn.has("options") ? fn.get("options") : fn.get("enchantments");
        if (listed != null && listed.isJsonPrimitive() && listed.getAsString().startsWith("#")) {
            // An enchantment tag (1.21's #minecraft:on_random_loot): 1.12.2 has no enchantment tags, so every
            // enchantment, as 1.20's enchant_randomly with no list.
            listed = null;
        }
        if (listed != null) {
            List<String> ids = new ArrayList<String>();
            if (listed.isJsonArray()) {
                for (JsonElement o : listed.getAsJsonArray()) {
                    ids.add(o.getAsString());
                }
            } else {
                ids.add(listed.getAsString());
            }
            for (String id : ids) {
                Enchantment e = enchantment(id);
                if (e != null && (book || e.canApply(stack))) {
                    options.add(e);
                }
            }
        } else {
            for (Enchantment e : Enchantment.REGISTRY) {
                if (book || e.canApply(stack)) {
                    options.add(e);
                }
            }
        }
        if (options.isEmpty()) {
            return stack;
        }
        Enchantment e = options.get(ctx.random.nextInt(options.size()));
        int level = MathHelper.getInt(ctx.random, e.getMinLevel(), e.getMaxLevel());
        return enchant(stack, Collections.singletonList(new EnchantmentData(e, level)));
    }

    private static ItemStack enchant(ItemStack stack, List<EnchantmentData> list) {
        if (list.isEmpty()) {
            return stack;
        }
        ItemStack out = stack;
        if (stack.getItem() == Items.BOOK) {
            out = new ItemStack(Items.ENCHANTED_BOOK, stack.getCount());
        }
        for (EnchantmentData d : list) {
            if (out.getItem() == Items.ENCHANTED_BOOK) {
                ItemEnchantedBook.addEnchantment(out, d);
            } else {
                out.addEnchantment(d.enchantment, d.enchantmentLevel);
            }
        }
        return out;
    }

    /**
     * {@code set_lore}: lines as the components codec reads text. 1.14-1.20.4 append unless {@code replace} is true;
     * 1.20.5 on apply a list operation ({@code mode}, {@code replace_all} when unset).
     */
    private static ItemStack setLore(JsonObject fn, ItemStack stack) {
        if (!fn.has("lore") || !fn.get("lore").isJsonArray()) {
            return stack;
        }
        JsonObject c = new JsonObject();
        c.add("minecraft:lore", fn.get("lore"));
        ItemStack lines = Components.apply(new ItemStack(Items.STICK), c, null);
        List<NBTBase> values = new ArrayList<NBTBase>();
        NBTTagList made = lines.getSubCompound("display") == null ? new NBTTagList()
                : lines.getSubCompound("display").getTagList("Lore", 8);
        for (int i = 0; i < made.tagCount(); i++) {
            values.add(made.get(i));
        }
        List<NBTBase> old = new ArrayList<NBTBase>();
        NBTTagCompound display = stack.getSubCompound("display");
        NBTTagList had = display == null ? new NBTTagList() : display.getTagList("Lore", 8);
        for (int i = 0; i < had.tagCount(); i++) {
            old.add(had.get(i));
        }
        List<NBTBase> result;
        if (fn.has("mode")) {
            result = ItemFunctions.listOperation(fn, old, values);
        } else if (fn.has("replace") && !fn.get("replace").getAsBoolean()) {
            result = new ArrayList<NBTBase>(old);
            result.addAll(values);
        } else {
            result = values;
        }
        NBTTagList lore = new NBTTagList();
        for (NBTBase b : result) {
            lore.appendTag(b);
        }
        stack.getOrCreateSubCompound("display").setTag("Lore", lore);
        return stack;
    }

    /** 1.20.5's {@code value}, or 1.21.4's {@code floats} list's first value: what a 1.14 model reads. */
    private static ItemStack setCustomModelData(JsonObject fn, ItemStack stack, Context ctx) {
        JsonElement value = fn.get("value");
        if (value == null && fn.has("floats") && fn.get("floats").isJsonObject()) {
            JsonArray values = fn.getAsJsonObject("floats").getAsJsonArray("values");
            value = values == null || values.size() == 0 ? null : values.get(0);
        }
        if (value == null) {
            return stack;
        }
        JsonObject c = new JsonObject();
        c.addProperty("minecraft:custom_model_data", Math.round(floatOf(value, ctx, 0.0F)));
        return Components.apply(stack, c, ctx.format);
    }

    /** {@code set_stew_effect}: one of the effects, at random, as today's game picks it. */
    private static ItemStack setStewEffect(JsonObject fn, ItemStack stack, Context ctx) {
        JsonArray effects = fn.has("effects") && fn.get("effects").isJsonArray() ? fn.getAsJsonArray("effects") : new JsonArray();
        if (effects.size() == 0) {
            return stack;
        }
        JsonObject e = effects.get(ctx.random.nextInt(effects.size())).getAsJsonObject();
        JsonObject effect = new JsonObject();
        String id = string(e, "type", "");
        net.minecraft.potion.Potion p = net.minecraft.potion.Potion.getPotionFromResourceLocation(id.indexOf(':') < 0 ? "minecraft:" + id : id);
        // Seconds, made ticks unless the effect is instant (saturation), as SetStewEffectFunction does.
        int seconds = intOf(e.get("duration"), ctx, 8);
        effect.addProperty("id", id);
        effect.addProperty("duration", p != null && p.isInstant() ? seconds : seconds * 20);
        JsonArray list = new JsonArray();
        list.add(effect);
        JsonObject c = new JsonObject();
        c.add("minecraft:suspicious_stew_effects", list);
        return Components.apply(stack, c, ctx.format);
    }

    private static ItemStack withOldTag(ItemStack stack, @Nullable JsonElement tag, Context ctx) {
        if (tag == null) {
            return stack;
        }
        NBTTagCompound nbt = Components.nbt(tag.isJsonPrimitive() ? tag : new com.google.gson.JsonPrimitive(tag.toString()));
        if (nbt == null) {
            report("bad nbt " + tag);
            return stack;
        }
        return Components.applyOldTag(stack, nbt, ctx.format);
    }

    private static ItemStack withTag(ItemStack stack, @Nullable JsonElement tag) {
        if (tag == null) {
            return stack;
        }
        try {
            NBTTagCompound nbt = com.exiledradio.backportcore.mcfunction.nbt.Snbt.ofPack(tag.isJsonPrimitive() ? tag.getAsString() : tag.toString());
            NBTTagCompound mine = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
            mine.merge(nbt);
            stack.setTagCompound(mine);
        } catch (NBTException e) {
            report("bad nbt " + tag);
        }
        return stack;
    }

    // ---- small helpers

    /**
     * A holder's list: up to 26.2 {@code "functions"} and {@code "conditions"}, arrays; from 26.3
     * {@code "modifier"} and {@code "condition"}, one object or an array.
     */
    @Nullable
    public static JsonArray list(JsonObject holder, String plural, String singular) {
        JsonElement e = holder.has(plural) ? holder.get(plural) : holder.get(singular);
        if (e == null || e.isJsonNull()) {
            return null;
        }
        if (e.isJsonArray()) {
            return e.getAsJsonArray();
        }
        JsonArray one = new JsonArray();
        one.add(e);
        return one;
    }

    /** {@code minecraft:item} and {@code item} are {@code item}. */
    public static String name(String id) {
        int colon = id.indexOf(':');
        return (colon < 0 ? id : id.substring(colon + 1)).toLowerCase(Locale.ROOT);
    }

    public static String string(JsonObject o, String key, String fallback) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : fallback;
    }

    // ---- maps

    /**
     * Explorer maps: 1.12.2's own monument and mansion, and every kind a mod finds through Core's
     * {@link com.exiledradio.backportcore.structure.Structures} (buried treasure, ocean ruins, trial chambers...).
     * A destination tag {@code on_<kind>_maps} or {@code on_<kind>_explorer_maps} stands for that kind. With no
     * structure found the item stays as it is, as vanilla leaves it (1.21's tables then filter it out).
     */
    private static ItemStack explorationMap(JsonObject fn, ItemStack stack, Context ctx) {
        String destination = name(string(fn, "destination", "on_treasure_maps").replace("#", ""));
        String kind = explorationKind(destination);
        WorldServer world = ctx.world();
        net.minecraft.util.math.BlockPos origin = ctx.origin();
        if (kind == null || world == null || origin == null) {
            if (kind == null) {
                report("exploration_map to " + destination);
            }
            return stack;
        }
        boolean skip = !fn.has("skip_existing_chunks") || fn.get("skip_existing_chunks").getAsBoolean();
        net.minecraft.util.math.BlockPos target = "Monument".equals(kind) || "Mansion".equals(kind)
                ? world.findNearestStructure(kind, origin, skip)
                : com.exiledradio.backportcore.structure.Structures.nearest(world, kind, origin, intOf(fn.get("search_radius"), ctx, 50));
        if (target == null) {
            return stack;
        }
        net.minecraft.world.storage.MapDecoration.Type type;
        try {
            type = net.minecraft.world.storage.MapDecoration.Type.valueOf(name(string(fn, "decoration", "mansion")).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            type = net.minecraft.world.storage.MapDecoration.Type.TARGET_X;
        }
        ItemStack map = net.minecraft.item.ItemMap.setupNewMap(world, target.getX(), target.getZ(), (byte) intOf(fn.get("zoom"), ctx, 2), true, true);
        net.minecraft.item.ItemMap.renderBiomePreviewMap(world, map);
        net.minecraft.world.storage.MapData.addTargetDecoration(map, target, "+", type);
        map.setTranslatableName("filled_map." + kind.toLowerCase(Locale.ROOT));
        map.setCount(stack.getCount());
        return map;
    }

    /** @return the structure kind of a map destination: "Monument" and "Mansion" for 1.12.2's own, null for none */
    @Nullable
    static String explorationKind(String destination) {
        switch (destination) {
            case "on_ocean_explorer_maps":
            case "monument":
            case "ocean_monument":
                return "Monument";
            case "on_woodland_explorer_maps":
            case "mansion":
            case "woodland_mansion":
                return "Mansion";
            case "on_treasure_maps":
                return com.exiledradio.backportcore.structure.Structures.BURIED_TREASURE;
            default:
                break;
        }
        String kind = destination;
        if (kind.startsWith("on_")) {
            kind = kind.substring(3);
            kind = kind.endsWith("_explorer_maps") ? kind.substring(0, kind.length() - 14)
                    : kind.endsWith("_maps") ? kind.substring(0, kind.length() - 5) : kind;
        }
        return com.exiledradio.backportcore.structure.Structures.has(kind) ? kind : null;
    }

    // ---- potions

    /** @return a potion by today's id: 1.12.2's, else a family member's of the same name; null for neither */
    @Nullable
    public static PotionType potion(String id) {
        String name = id.indexOf(':') < 0 ? "minecraft:" + id : id;
        // The registry gives "empty" for a name it lacks, never null.
        ResourceLocation key = location(name);
        PotionType p = PotionType.REGISTRY.containsKey(key) ? PotionType.REGISTRY.getObject(key) : null;
        if (p == null && name.startsWith("minecraft:")) {
            p = Tags.familyPotion(name);
        }
        return p;
    }

    /** A potion today has and 1.12.2 lacks, as its effects; null when there is none of that name. */
    @Nullable
    private static List<net.minecraft.potion.PotionEffect> effectsOnly(String id) {
        if ("minecraft:strong_slowness".equals(id)) {
            // 1.13's Slowness IV, 20 seconds.
            return Collections.singletonList(new net.minecraft.potion.PotionEffect(net.minecraft.init.MobEffects.SLOWNESS, 400, 3));
        }
        return null;
    }

    /**
     * Today any arrow can hold a potion; 1.12.2 makes that a tipped arrow.
     * @return the potion's stack, or null to drop it when the potion is unknown
     */
    @Nullable
    public static ItemStack withPotion(ItemStack stack, String id) {
        String name = id.indexOf(':') < 0 ? "minecraft:" + id : id;
        PotionType type = potion(name);
        List<net.minecraft.potion.PotionEffect> effects = type == null ? effectsOnly(name) : null;
        if (type == null && effects == null) {
            report("potion " + name);
            return null;
        }
        if (stack.getItem() == Items.ARROW) {
            stack = new ItemStack(Items.TIPPED_ARROW, stack.getCount());
        }
        if (type != null) {
            return PotionUtils.addPotionToItemStack(stack, type);
        }
        PotionUtils.appendEffects(stack, effects);
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null) {
            tag.setInteger("CustomPotionColor", PotionUtils.getPotionColorFromEffectList(effects));
        }
        return stack;
    }

    static void report(String what) {
        if (REPORTED.add(what)) {
            BackportCore.LOGGER.info("Data pack loot: {} is not read on 1.12.2; it is skipped.", what);
        }
    }
}
