package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootPool;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Random;

/**
 * A loaded loot table that runs the loot modifiers over what it generates. It is the table it wraps: both share the
 * one pool list, so pools another mod adds or removes later (through either object) are in it.
 *
 * <p>Only the outermost generation is modified: a table rolled from inside another (a {@code loot_table} entry, an
 * {@code add_table} modifier) gives its loot unchanged.
 *
 * @since 1.6.0
 */
final class ModifiedLootTable extends LootTable {

    /** Not saved by a reflective serializer. */
    private final transient ResourceLocation id;

    private static final ThreadLocal<boolean[]> FILLING = ThreadLocal.withInitial(() -> new boolean[1]);
    @Nullable
    private static Field pools;
    private static boolean poolsFailed;

    private ModifiedLootTable(ResourceLocation id) {
        super(new LootPool[0]);
        this.id = id;
    }

    /** @return the wrapped table, or null when 1.12.2's pool field cannot be reached (logged once) */
    @Nullable
    static ModifiedLootTable wrap(ResourceLocation id, LootTable table) {
        Field f = poolsField();
        if (f == null) {
            return null;
        }
        ModifiedLootTable out = new ModifiedLootTable(id);
        try {
            f.set(out, f.get(table));
        } catch (IllegalAccessException e) {
            return null;
        }
        return out;
    }

    @Nullable
    private static synchronized Field poolsField() {
        if (pools == null && !poolsFailed) {
            try {
                pools = ReflectionHelper.findField(LootTable.class, "pools", "field_186466_c");
            } catch (RuntimeException e) {
                poolsFailed = true;
                BackportCore.LOGGER.error("Loot modifiers cannot reach loot tables' pools; only block and mob drops are modified.", e);
            }
        }
        return pools;
    }

    ResourceLocation id() {
        return this.id;
    }

    @Override
    public List<ItemStack> generateLootForPools(Random rand, LootContext context) {
        if (LootModifiers.depth() > 0) {
            return super.generateLootForPools(rand, context);
        }
        LootModifierContext ctx = LootHooks.tableContext(this.id, rand, context, FILLING.get()[0]);
        List<ItemStack> list;
        LootModifiers.enter(ctx);
        try {
            list = super.generateLootForPools(rand, context);
        } finally {
            LootModifiers.exit();
        }
        LootHooks.tableRan(context);
        return LootModifiers.apply(list, ctx);
    }

    @Override
    public void fillInventory(IInventory inventory, Random rand, LootContext context) {
        boolean[] filling = FILLING.get();
        boolean was = filling[0];
        filling[0] = true;
        try {
            super.fillInventory(inventory, rand, context);
        } finally {
            filling[0] = was;
        }
    }
}
