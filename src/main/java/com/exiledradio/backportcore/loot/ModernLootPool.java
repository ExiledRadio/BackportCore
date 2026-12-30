package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.item.ItemStack;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootEntry;
import net.minecraft.world.storage.loot.LootPool;
import net.minecraft.world.storage.loot.RandomValueRange;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraft.world.storage.loot.conditions.LootConditionManager;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;

/**
 * One pool of a data pack's loot table, as a 1.12.2 pool: it rolls the pack's pool ({@link ModernLoot}), and the
 * 1.12.2 entries a backport adds to it later ({@code getPool("main").addEntry(...)}) take part in its weighted pick,
 * as they would in vanilla's pool of that name. The table's own functions apply to what it makes.
 *
 * @since 1.8.0
 */
final class ModernLootPool extends LootPool {

    private final JsonObject pool;
    @Nullable
    private final JsonArray tableFunctions;
    @Nullable
    private final PackFormat format;

    @Nullable
    private static Field entriesField;
    @Nullable
    private static Field conditionsField;
    private static boolean reflectionFailed;

    ModernLootPool(String name, JsonObject pool, @Nullable JsonArray tableFunctions, @Nullable PackFormat format) {
        super(new LootEntry[0], new LootCondition[0], new RandomValueRange(0.0F), new RandomValueRange(0.0F), name);
        this.pool = pool;
        this.tableFunctions = tableFunctions;
        this.format = format;
    }

    @Override
    public void generateLoot(Collection<ItemStack> stacks, Random rand, LootContext context) {
        ModernLoot.Context ctx = new ModernLoot.Context(rand, context, this.format);
        List<ItemStack> made = new ArrayList<ItemStack>();
        ModernLoot.rollPool(this.pool, ctx, made, legacyCandidates(context));
        if (this.tableFunctions != null) {
            JsonObject holder = new JsonObject();
            holder.add("functions", this.tableFunctions);
            made = PackLootFunctions.applyFunctions(holder, made, ctx);
        }
        for (ItemStack stack : made) {
            // A count past the stack size would sit in one slot.
            while (stack.getCount() > stack.getMaxStackSize()) {
                stacks.add(stack.splitStack(stack.getMaxStackSize()));
            }
            if (!stack.isEmpty()) {
                stacks.add(stack);
            }
        }
    }

    /** @return the 1.12.2 entries code added to this pool, as candidates of the pick */
    private List<ModernLoot.Candidate> legacyCandidates(LootContext context) {
        List<ModernLoot.Candidate> out = new ArrayList<ModernLoot.Candidate>();
        List<LootEntry> entries = entries(this);
        if (entries == null || entries.isEmpty()) {
            return out;
        }
        for (LootEntry e : entries) {
            LootCondition[] conditions = conditions(e);
            out.add(new ModernLoot.Candidate() {
                @Override
                public int weight() {
                    return e.getEffectiveWeight(context.getLuck());
                }

                @Override
                public void add(List<ItemStack> list, ModernLoot.Context ctx) {
                    if (conditions == null || LootConditionManager.testAllConditions(conditions, ctx.random, context)) {
                        e.addLoot(list, ctx.random, context);
                    }
                }
            });
        }
        return out;
    }

    /** Drops the 1.12.2 entries code added (the family additions setting off). */
    void clearAdded() {
        List<LootEntry> entries = entries(this);
        if (entries != null) {
            entries.clear();
        }
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private static List<LootEntry> entries(LootPool pool) {
        reflect();
        if (entriesField == null) {
            return null;
        }
        try {
            return (List<LootEntry>) entriesField.get(pool);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    @Nullable
    private static LootCondition[] conditions(LootEntry entry) {
        reflect();
        if (conditionsField == null) {
            return null;
        }
        try {
            return (LootCondition[]) conditionsField.get(entry);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private static synchronized void reflect() {
        if (entriesField != null || reflectionFailed) {
            return;
        }
        try {
            entriesField = ReflectionHelper.findField(LootPool.class, "lootEntries", "field_186453_a");
            conditionsField = ReflectionHelper.findField(LootEntry.class, "conditions", "field_186366_e");
        } catch (RuntimeException e) {
            reflectionFailed = true;
            entriesField = null;
            BackportCore.LOGGER.error("Data pack loot tables cannot reach 1.12.2's pool entries; backports' additions to them are left out.", e);
        }
    }
}
