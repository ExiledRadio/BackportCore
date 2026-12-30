package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.catalog.Catalog;
import com.exiledradio.backportcore.catalog.Entry;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionEffect;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Rolls a loot table file of today's game (any release from 1.13 to 26.x) on 1.12.2. Ids are read at roll time, as
 * the pack's release names them ({@link Catalog#at}), so an item no installed mod has is left out of its pool and the
 * other entries keep their weights.
 *
 * <p>Entries: {@code item}, {@code tag}, {@code loot_table} (by id or inline), {@code empty}, {@code dynamic} (gives
 * nothing), {@code alternatives}, {@code group}, {@code sequence}. Numbers: plain, {@code constant}, {@code uniform},
 * {@code binomial}, {@code sum}, 1.13-1.16's {@code {min, max}}; {@code score}, {@code storage} and
 * {@code enchantment_level} are 0. Conditions and functions: see {@link PackLootConditions#condition} and {@link PackLootFunctions#function}; one this
 * reader lacks is logged once (a condition counts as false, a function leaves the item as it is). Conditions and
 * functions are read under {@code condition}/{@code function} and 26.3's {@code type}.
 *
 * @since 1.8.0
 */
public final class ModernLoot {

    private static final Set<String> REPORTED = Collections.synchronizedSet(new HashSet<String>());
    /** What a {@link Function} returns for a function it leaves to the next one (another mod's, then Core's). */
    public static final ItemStack PASS = new ItemStack(Items.AIR);
    /** Where tables no pack has come from (a mod's own modern tables), in the order they were added. */
    private static final List<TableSource> SOURCES = new CopyOnWriteArrayList<TableSource>();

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
        PackLootFunctions.FUNCTIONS.computeIfAbsent(name(name), k -> new CopyOnWriteArrayList<Function>()).add(0, function);
    }

    /** A loot condition a mod adds or reads its own way. */
    public interface Condition {
        boolean test(JsonObject condition, Context ctx);
    }

    /** Reads a condition the way a mod needs; replaces Core's own reading of that name. */
    public static void registerCondition(String name, Condition condition) {
        PackLootConditions.CONDITIONS.put(name(name), condition);
    }

    /** Adds tables to look in after the data packs, for an id and for a {@code loot_table} entry. */
    public static void registerTableSource(TableSource source) {
        SOURCES.add(source);
    }

    /** @return true when a function of this name is read (Core's own, a mod's, or one kept as a no-op) */
    public static boolean readsFunction(String name) {
        String n = name(name);
        return PackLootFunctions.FUNCTIONS.containsKey(n) || PackLootFunctions.KEEP.contains(n) || PackLootFunctions.BUILT_IN.contains(n);
    }

    /**
     * Rolls a table by its modern id: a data pack's first, then a mod's own source, then 1.12.2's
     * table of that name. Stacks come split to their item's size.
     */
    public static List<ItemStack> roll(WorldServer world, String id, Random random, float luck) {
        return roll(id, random, new LootContext.Builder(world).withLuck(luck).build(), null);
    }

    /** {@link #roll(WorldServer, String, Random, float)} inside a 1.12.2 roll, at an origin (a container's block) or null. */
    public static List<ItemStack> roll(String id, Random random, LootContext legacy, @Nullable BlockPos origin) {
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
        ItemStack tool = ItemStack.EMPTY;
        int depth;
        @Nullable
        private BlockPos origin;
        /** The broken block's block entity as NBT, or null. Since 1.9.0. */
        @Nullable
        private NBTTagCompound blockEntity;
        /** The entity a predicate is about ({@code this}), when there is no 1.12.2 loot context. Since 1.9.0. */
        @Nullable
        private Entity self;
        /** The broken block, or null. Since 1.9.0. */
        @Nullable
        IBlockState state;

        /** The block a roll or a predicate is about ({@code block_state_property}, {@code match_block}). Since 1.9.0. */
        public Context withState(@Nullable IBlockState state) {
            this.state = state;
            return this;
        }

        /**
         * A predicate about an entity (an advancement's player, an entity test's list of loot conditions): {@code this}
         * is the entity (null for none, with an origin), the origin is where distances count from (the entity itself
         * with none). Since 1.9.0.
         */
        public Context about(@Nullable Entity entity, WorldServer world, @Nullable Vec3d origin) {
            this.self = entity;
            this.blockWorld = world;
            this.origin = origin == null ? new BlockPos(entity) : new BlockPos(origin);
            return this;
        }

        /** {@code this} of a block's drops: who broke it, or null. Since 1.9.0. */
        public Context by(@Nullable Entity entity) {
            this.self = entity;
            return this;
        }

        /** The broken block's block entity, saved as NBT (null for none), for the copy functions. Since 1.9.0. */
        public Context withBlockEntity(@Nullable NBTTagCompound nbt) {
            this.blockEntity = nbt;
            return this;
        }

        @Nullable
        NBTTagCompound blockEntity() {
            return this.blockEntity;
        }

        /** The roll's origin (a container's or a block's position). */
        public Context at(@Nullable BlockPos origin) {
            this.origin = origin;
            return this;
        }

        /** @return the origin; else the looted entity's or the player's block; null with none */
        @Nullable
        public BlockPos origin() {
            if (this.origin != null) {
                return this.origin;
            }
            Entity e = this.legacy == null ? null : this.legacy.getLootedEntity() != null ? this.legacy.getLootedEntity() : this.legacy.getKillerPlayer();
            return e == null ? null : new BlockPos(e);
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
        DamageSource damageSource() {
            if (this.legacy == null) {
                return null;
            }
            try {
                return ObfuscationReflectionHelper.getPrivateValue(LootContext.class, this.legacy, "field_186503_f");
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
        return PackLootFunctions.applyFunctions(table, out, ctx);
    }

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
        if (!PackLootConditions.conditions(pool, ctx)) {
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
        out.addAll(PackLootFunctions.applyFunctions(pool, made, ctx));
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
        if (!PackLootConditions.conditions(e, ctx)) {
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
                    if (one.getMetadata() == OreDictionary.WILDCARD_VALUE) {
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
                out.addAll(PackLootFunctions.applyFunctions(e, made, c));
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

    /** @return 1.12.2's stack for an item id as a pack of this format names it (count 1), or EMPTY */
    public static ItemStack item(String id, @Nullable PackFormat format) {
        String name = ResourceIds.full(id);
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
        String name = ResourceIds.full(id);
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

    /** Tests one loot condition or a list that must all hold (a predicate file's shape). Since 1.9.0. */
    public static boolean test(JsonElement conditions, Context ctx) {
        for (JsonElement c : conditions.isJsonArray() ? conditions.getAsJsonArray() : single(conditions)) {
            if (!PackLootConditions.holds(c, ctx)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Tests a stack against an item predicate of today's game, as a pack of this format writes it (see
     * {@link ItemPredicate#matchTool}); for advancements and other mods. Since 1.9.0.
     */
    public static boolean itemMatches(JsonObject predicate, ItemStack stack, @Nullable PackFormat format) {
        Context ctx = new Context(new Random(0), null, format);
        ctx.tool = stack == null ? ItemStack.EMPTY : stack;
        return ItemPredicate.matchTool(predicate, ctx);
    }

    static JsonArray single(JsonElement e) {
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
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
        if (!PackLootConditions.conditions(fn, ctx)) {
            return stack;
        }
        ItemStack out = PackLootFunctions.function(fn, stack, ctx);
        return out == null || out.isEmpty() ? null : out;
    }

    /**
     * Applies an item modifier as today's {@code /item modify} does: one function or a list, in today's form, about
     * {@code self} (or nothing) at {@code origin}. Since 1.9.0.
     *
     * @return the changed stack, EMPTY when a function removes it
     */
    public static ItemStack modify(JsonElement modifier, ItemStack stack, WorldServer world, @Nullable Entity self,
            @Nullable Vec3d origin, @Nullable PackFormat format) {
        Context ctx = new Context(world.rand, null, format);
        if (self != null) {
            ctx.about(self, world, origin);
        } else {
            ctx.blockWorld = world;
            ctx.origin = origin == null ? null : new BlockPos(origin);
        }
        ItemStack out = PackLootFunctions.functions(modifier.isJsonArray() ? modifier.getAsJsonArray() : single(modifier), stack.copy(), ctx);
        return out == null ? ItemStack.EMPTY : out;
    }

    /** A data pack's item modifier file by id, or null. Since 1.9.0. */
    @Nullable
    public static PackFiles.Found itemModifier(String id) {
        return PackFiles.find(PackLootFunctions.ITEM_MODIFIERS, id);
    }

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

    /** @return a potion by today's id: 1.12.2's, else a family member's of the same name; null for neither */
    @Nullable
    public static PotionType potion(String id) {
        String name = ResourceIds.full(id);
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
    private static List<PotionEffect> effectsOnly(String id) {
        if ("minecraft:strong_slowness".equals(id)) {
            // 1.13's Slowness IV, 20 seconds.
            return Collections.singletonList(new PotionEffect(MobEffects.SLOWNESS, 400, 3));
        }
        return null;
    }

    /**
     * Today any arrow can hold a potion; 1.12.2 makes that a tipped arrow.
     * @return the potion's stack, or null to drop it when the potion is unknown
     */
    @Nullable
    public static ItemStack withPotion(ItemStack stack, String id) {
        String name = ResourceIds.full(id);
        PotionType type = potion(name);
        List<PotionEffect> effects = type == null ? effectsOnly(name) : null;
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
