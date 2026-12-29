package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.ModernItems;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSyntaxException;

import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.JsonUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraft.world.storage.loot.conditions.LootConditionManager;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/**
 * Loot conditions newer than 1.12.2, registered with 1.12.2's {@link LootConditionManager}, so they work in loot
 * modifiers and in any 1.12.2 loot table:
 *
 * <ul>
 * <li>{@code minecraft:match_tool} {@code {"predicate": ...}}: the tool ({@link LootModifierContext#tool()}; in a
 * plain 1.12.2 table, the player's main hand item) matches 1.12.2's item predicate ({@code item}, {@code data},
 * {@code count}, {@code durability}, {@code enchantments}, {@code potion}, {@code nbt}), plus today's {@code items}
 * (a name or list of names, today's or 1.12.2's) and {@code predicates."minecraft:enchantments"}.</li>
 * <li>{@code backportcore:table_id} {@code {"table_id": "minecraft:chests/simple_dungeon"}}, also as Forge's
 * {@code forge:loot_table_id} and NeoForge's {@code neoforge:loot_table_id} (key {@code loot_table_id}). An id ending
 * in {@code *} matches every id it begins.</li>
 * <li>{@code minecraft:inverted} {@code {"term": ...}}, {@code minecraft:any_of} (and 1.15's
 * {@code minecraft:alternative}) and {@code minecraft:all_of} {@code {"terms": [...]}}.</li>
 * <li>{@code minecraft:block_state_property} {@code {"block": "minecraft:wheat", "properties": {"age": "7"}}}: the
 * broken block (block drops only).</li>
 * </ul>
 *
 * A name another mod registered first is left to it (logged).
 *
 * @since 1.6.0
 */
public final class ModernConditions {

    private ModernConditions() {
    }

    static void register() {
        add(new Simple<MatchTool>("minecraft:match_tool", MatchTool.class, MatchTool::read, (j, c) -> j.add("predicate", c.json)));
        add(new Simple<TableId>(BackportCore.MOD_ID + ":table_id", TableId.class, (j, x) -> new TableId(tableId(j, "table_id")),
                (j, c) -> j.addProperty("table_id", c.id)));
        add(new Simple<ForgeTableId>("forge:loot_table_id", ForgeTableId.class, (j, x) -> new ForgeTableId(tableId(j, "loot_table_id")),
                (j, c) -> j.addProperty("loot_table_id", c.id)));
        add(new Simple<NeoForgeTableId>("neoforge:loot_table_id", NeoForgeTableId.class,
                (j, x) -> new NeoForgeTableId(tableId(j, "loot_table_id")), (j, c) -> j.addProperty("loot_table_id", c.id)));
        add(new Simple<Inverted>("minecraft:inverted", Inverted.class,
                (j, x) -> new Inverted(x.<LootCondition>deserialize(j.get("term"), LootCondition.class)),
                (j, c) -> j.add("term", LootModifiers.GSON.toJsonTree(c.term, LootCondition.class))));
        add(new Simple<AnyOf>("minecraft:any_of", AnyOf.class, (j, x) -> new AnyOf(terms(j, x)), Composite::write));
        add(new Simple<Alternative>("minecraft:alternative", Alternative.class, (j, x) -> new Alternative(terms(j, x)), Composite::write));
        add(new Simple<AllOf>("minecraft:all_of", AllOf.class, (j, x) -> new AllOf(terms(j, x)), Composite::write));
        add(new Simple<BlockStateProperty>("minecraft:block_state_property", BlockStateProperty.class, BlockStateProperty::read,
                (j, c) -> {
                    j.addProperty("block", c.block.toString());
                    JsonObject p = new JsonObject();
                    for (Map.Entry<String, String> e : c.properties.entrySet()) {
                        p.addProperty(e.getKey(), e.getValue());
                    }
                    j.add("properties", p);
                }));
    }

    private static void add(LootCondition.Serializer<?> serializer) {
        try {
            LootConditionManager.registerCondition(serializer);
        } catch (IllegalArgumentException e) {
            BackportCore.LOGGER.info("Loot condition {} is already registered by another mod; Core leaves it to that mod.",
                    serializer.getLootTableLocation());
        }
    }

    private static String tableId(JsonObject json, String key) {
        String v = json.has(key) ? JsonUtils.getString(json, key) : JsonUtils.getString(json, key.equals("table_id") ? "loot_table_id" : "table_id");
        return v.endsWith("*") ? v : new ResourceLocation(v).toString();
    }

    private static LootCondition[] terms(JsonObject json, JsonDeserializationContext ctx) {
        return ctx.deserialize(JsonUtils.getJsonArray(json, "terms"), LootCondition[].class);
    }

    /** A serializer from two lambdas. */
    private static final class Simple<T extends LootCondition> extends LootCondition.Serializer<T> {
        private final BiFunction<JsonObject, JsonDeserializationContext, T> read;
        private final BiConsumer<JsonObject, T> write;

        Simple(String name, Class<T> type, BiFunction<JsonObject, JsonDeserializationContext, T> read,
                BiConsumer<JsonObject, T> write) {
            super(new ResourceLocation(name), type);
            this.read = read;
            this.write = write;
        }

        @Override
        public void serialize(JsonObject json, T value, JsonSerializationContext context) {
            this.write.accept(json, value);
        }

        @Override
        public T deserialize(JsonObject json, JsonDeserializationContext context) {
            return this.read.apply(json, context);
        }
    }

    // ---------------------------------------------------------------------------------------------

    /** {@code minecraft:match_tool}. */
    public static final class MatchTool implements LootCondition {
        final JsonElement json;
        private final ItemPredicate[] anyOf;

        MatchTool(JsonElement json, ItemPredicate[] anyOf) {
            this.json = json;
            this.anyOf = anyOf;
        }

        static MatchTool read(JsonObject json, JsonDeserializationContext ctx) {
            JsonElement predicate = json.has("predicate") ? json.get("predicate") : new JsonObject();
            return new MatchTool(predicate, predicates(predicate));
        }

        /** 1.12.2's item predicate, one per name in today's {@code items}. */
        static ItemPredicate[] predicates(JsonElement predicate) {
            JsonObject o = JsonUtils.getJsonObject(predicate, "predicate");
            JsonObject base = new JsonObject();
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                if (!e.getKey().equals("items") && !e.getKey().equals("predicates")) {
                    base.add(e.getKey(), e.getValue());
                }
            }
            if (o.has("predicates")) {
                JsonObject sub = JsonUtils.getJsonObject(o, "predicates");
                if (sub.has("minecraft:enchantments")) {
                    base.add("enchantments", sub.get("minecraft:enchantments"));
                }
            }
            if (!o.has("items")) {
                return new ItemPredicate[] {ItemPredicate.deserialize(base)};
            }
            JsonElement items = o.get("items");
            JsonArray names = items.isJsonArray() ? items.getAsJsonArray() : new JsonArray();
            if (!items.isJsonArray()) {
                names.add(items);
            }
            ItemPredicate[] out = new ItemPredicate[names.size()];
            for (int i = 0; i < out.length; i++) {
                String name = JsonUtils.getString(names.get(i), "items");
                if (name.startsWith("#")) {
                    throw new JsonSyntaxException("Item tags (" + name + ") are not supported in match_tool; list the items");
                }
                JsonObject one = new JsonObject();
                for (Map.Entry<String, JsonElement> e : base.entrySet()) {
                    one.add(e.getKey(), e.getValue());
                }
                Item legacy = Item.REGISTRY.getObject(new ResourceLocation(name));
                if (legacy != null) {
                    one.addProperty("item", name);
                } else {
                    ItemStack modern = ModernItems.stack(name);
                    if (modern.isEmpty()) {
                        throw new JsonSyntaxException("Unknown item '" + name + "'");
                    }
                    one.addProperty("item", String.valueOf(modern.getItem().getRegistryName()));
                    if (modern.getItem() == Items.SPAWN_EGG && !one.has("nbt")) {
                        one.addProperty("nbt", String.valueOf(modern.getTagCompound()));
                    }
                    if (modern.getHasSubtypes() && !one.has("data")) {
                        one.add("data", new JsonPrimitive(modern.getMetadata()));
                    }
                }
                out[i] = ItemPredicate.deserialize(one);
            }
            return out;
        }

        @Override
        public boolean testCondition(Random rand, LootContext context) {
            ItemStack tool = tool(context);
            for (ItemPredicate p : this.anyOf) {
                if (p.test(tool)) {
                    return true;
                }
            }
            return false;
        }

        private static ItemStack tool(LootContext context) {
            LootModifierContext c = LootModifiers.current();
            if (c != null) {
                return c.tool();
            }
            Entity p = context.getKillerPlayer();
            return p instanceof EntityPlayer ? ((EntityPlayer) p).getHeldItemMainhand() : ItemStack.EMPTY;
        }
    }

    /** {@code backportcore:table_id}: the loot's table (or, for drops without one, today's table name). */
    public static class TableId implements LootCondition {
        final String id;

        public TableId(String id) {
            this.id = id;
        }

        @Override
        public boolean testCondition(Random rand, LootContext context) {
            LootModifierContext c = LootModifiers.current();
            if (c == null) {
                return false;
            }
            String table = c.tableId().toString();
            return this.id.endsWith("*") ? table.startsWith(this.id.substring(0, this.id.length() - 1)) : table.equals(this.id);
        }
    }

    /** Forge's {@code forge:loot_table_id}. */
    public static final class ForgeTableId extends TableId {
        ForgeTableId(String id) {
            super(id);
        }
    }

    /** NeoForge's {@code neoforge:loot_table_id}. */
    public static final class NeoForgeTableId extends TableId {
        NeoForgeTableId(String id) {
            super(id);
        }
    }

    /** {@code minecraft:inverted}. */
    public static final class Inverted implements LootCondition {
        final LootCondition term;

        public Inverted(LootCondition term) {
            this.term = term;
        }

        @Override
        public boolean testCondition(Random rand, LootContext context) {
            return !this.term.testCondition(rand, context);
        }
    }

    abstract static class Composite implements LootCondition {
        final LootCondition[] terms;

        Composite(LootCondition[] terms) {
            this.terms = terms;
        }

        static void write(JsonObject json, Composite c) {
            json.add("terms", LootModifiers.GSON.toJsonTree(c.terms, LootCondition[].class));
        }
    }

    /** {@code minecraft:any_of}: one term passes. */
    public static class AnyOf extends Composite {
        public AnyOf(LootCondition[] terms) {
            super(terms);
        }

        @Override
        public boolean testCondition(Random rand, LootContext context) {
            for (LootCondition t : this.terms) {
                if (t.testCondition(rand, context)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** 1.15's name for {@code any_of}. */
    public static final class Alternative extends AnyOf {
        public Alternative(LootCondition[] terms) {
            super(terms);
        }
    }

    /** {@code minecraft:all_of}: every term passes. */
    public static final class AllOf extends Composite {
        public AllOf(LootCondition[] terms) {
            super(terms);
        }

        @Override
        public boolean testCondition(Random rand, LootContext context) {
            return LootConditionManager.testAllConditions(this.terms, rand, context);
        }
    }

    /** {@code minecraft:block_state_property}. */
    public static final class BlockStateProperty implements LootCondition {
        final ResourceLocation block;
        final Map<String, String> properties;

        BlockStateProperty(ResourceLocation block, Map<String, String> properties) {
            this.block = block;
            this.properties = properties;
        }

        static BlockStateProperty read(JsonObject json, JsonDeserializationContext ctx) {
            ResourceLocation block = new ResourceLocation(JsonUtils.getString(json, "block"));
            if (!Block.REGISTRY.containsKey(block)) {
                throw new JsonSyntaxException("Unknown block '" + block + "'");
            }
            Map<String, String> props = new LinkedHashMap<String, String>();
            if (json.has("properties")) {
                for (Map.Entry<String, JsonElement> e : JsonUtils.getJsonObject(json, "properties").entrySet()) {
                    props.put(e.getKey(), JsonUtils.getString(e.getValue(), e.getKey()));
                }
            }
            return new BlockStateProperty(block, props);
        }

        @Override
        public boolean testCondition(Random rand, LootContext context) {
            LootModifierContext c = LootModifiers.current();
            IBlockState state = c == null ? null : c.blockState();
            if (state == null || !this.block.equals(state.getBlock().getRegistryName())) {
                return false;
            }
            for (Map.Entry<String, String> want : this.properties.entrySet()) {
                if (!want.getValue().equals(value(state, want.getKey()))) {
                    return false;
                }
            }
            return true;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static String value(IBlockState state, String name) {
            for (IProperty p : state.getPropertyKeys()) {
                if (p.getName().equals(name)) {
                    return p.getName(state.getValue(p));
                }
            }
            return null;
        }
    }
}
