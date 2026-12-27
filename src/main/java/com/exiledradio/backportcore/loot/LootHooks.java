package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Where 1.12.2 generates loot, and how each reaches the modifiers. All at the lowest priority, so modifiers see what
 * every other mod's handler made.
 *
 * <ul>
 * <li>{@link LootTableLoadEvent}: each table loaded from a jar becomes a {@link ModifiedLootTable}. That covers chests
 * and other containers ({@code fillInventory}), mob deaths ({@code EntityLiving.dropLoot}), fishing
 * ({@code EntityFishHook}) and every mod that rolls a table through the loot table manager.</li>
 * <li>{@link BlockEvent.HarvestDropsEvent}: block drops, which 1.12.2 makes in code ({@code Block.getDrops}).</li>
 * <li>{@link LivingDropsEvent}: a mob's drops when no wrapped table made them (it drops in code, or its table is
 * missing or another mod's own class).</li>
 * </ul>
 *
 * @since 1.6.0
 */
final class LootHooks {

    /** Mobs whose death loot a wrapped table already modified, until their drop event. */
    private static final Set<Entity> TABLE_RAN = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<Entity, Boolean>()));
    private static boolean loggedOwnClass;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onTableLoad(LootTableLoadEvent event) {
        LootTable table = event.getTable();
        if (table != null) {
            PackLootTables.afterAdditions(table);
        }
        if (table == null || table == LootTable.EMPTY_LOOT_TABLE || table instanceof ModifiedLootTable) {
            return;
        }
        if (table.getClass() != LootTable.class) {
            if (!loggedOwnClass) {
                loggedOwnClass = true;
                BackportCore.LOGGER.info("Loot table {} is another mod's own class ({}); loot modifiers do not reach it "
                        + "(mob drops still do, through the drop event).", event.getName(), table.getClass().getName());
            }
            return;
        }
        ModifiedLootTable wrapped = ModifiedLootTable.wrap(event.getName(), table);
        if (wrapped != null) {
            event.setTable(wrapped);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onHarvestDrops(BlockEvent.HarvestDropsEvent event) {
        if (!(event.getWorld() instanceof WorldServer) || !LootModifiers.hasAny()) {
            return;
        }
        ResourceLocation block = event.getState().getBlock().getRegistryName();
        if (block == null) {
            return;
        }
        WorldServer world = (WorldServer) event.getWorld();
        EntityPlayer player = event.getHarvester();
        LootContext.Builder b = new LootContext.Builder(world);
        if (player != null) {
            b.withPlayer(player).withLuck(player.getLuck());
        }
        LootModifierContext ctx = new LootModifierContext(LootModifierContext.Source.BLOCK,
                new ResourceLocation(block.getNamespace(), "blocks/" + block.getPath()), b.build(), world.rand, event.getPos(),
                event.getState(), player == null ? ItemStack.EMPTY : player.getHeldItemMainhand(), event.getFortuneLevel(),
                event.isSilkTouching());
        List<ItemStack> drops = event.getDrops();
        List<ItemStack> out = LootModifiers.apply(new ArrayList<ItemStack>(drops), ctx);
        drops.clear();
        drops.addAll(out);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onLivingDrops(LivingDropsEvent event) {
        EntityLivingBase mob = event.getEntityLiving();
        boolean ran;
        synchronized (TABLE_RAN) {
            ran = TABLE_RAN.remove(mob);
        }
        if (ran || mob instanceof EntityPlayer || !(mob.world instanceof WorldServer) || !LootModifiers.hasAny()) {
            return;
        }
        ResourceLocation key = EntityList.getKey(mob);
        if (key == null) {
            return;
        }
        DamageSource source = event.getSource();
        Entity killer = source == null ? null : source.getTrueSource();
        EntityPlayer player = killer instanceof EntityPlayer ? (EntityPlayer) killer : null;
        LootContext.Builder b = new LootContext.Builder((WorldServer) mob.world).withLootedEntity(mob);
        if (source != null) {
            b.withDamageSource(source);
        }
        if (player != null) {
            b.withPlayer(player).withLuck(player.getLuck());
        }
        LootModifierContext ctx = new LootModifierContext(LootModifierContext.Source.ENTITY,
                new ResourceLocation(key.getNamespace(), "entities/" + key.getPath()), b.build(), mob.getRNG(), null, null,
                player == null ? ItemStack.EMPTY : player.getHeldItemMainhand(), 0, false);

        List<EntityItem> items = event.getDrops();
        List<ItemStack> stacks = new ArrayList<ItemStack>(items.size());
        Map<ItemStack, EntityItem> byStack = new IdentityHashMap<ItemStack, EntityItem>();
        for (EntityItem item : items) {
            stacks.add(item.getItem());
            byStack.put(item.getItem(), item);
        }
        List<ItemStack> out = LootModifiers.apply(new ArrayList<ItemStack>(stacks), ctx);
        if (sameObjects(out, stacks)) {
            return;
        }
        items.clear();
        for (ItemStack s : out) {
            EntityItem kept = byStack.remove(s);
            if (kept != null) {
                items.add(kept);
            } else {
                // As EntityLivingBase.entityDropItem places a drop.
                EntityItem e = new EntityItem(mob.world, mob.posX, mob.posY, mob.posZ, s);
                e.setDefaultPickupDelay();
                items.add(e);
            }
        }
    }

    private static boolean sameObjects(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i) != b.get(i)) {
                return false;
            }
        }
        return true;
    }

    /** A wrapped table's context, its source told by how it was called. */
    static LootModifierContext tableContext(ResourceLocation id, Random rand, LootContext context, boolean filling) {
        Entity looted = context.getLootedEntity();
        Entity p = context.getKillerPlayer();
        EntityPlayer player = p instanceof EntityPlayer ? (EntityPlayer) p : null;
        LootModifierContext.Source source;
        ItemStack tool = ItemStack.EMPTY;
        String path = id.getPath();
        if (filling) {
            source = LootModifierContext.Source.CHEST;
        } else if (looted instanceof EntityFishHook || looted == null && path.startsWith("gameplay/fishing")) {
            source = LootModifierContext.Source.FISHING;
            tool = LootModifierContext.rod(player);
        } else if (looted != null) {
            source = LootModifierContext.Source.ENTITY;
            tool = player == null ? ItemStack.EMPTY : player.getHeldItemMainhand();
        } else if (path.startsWith("chests/")) {
            source = LootModifierContext.Source.CHEST;
        } else {
            source = LootModifierContext.Source.OTHER;
        }
        return new LootModifierContext(source, id, context, rand, null, null, tool, 0, false);
    }

    /** A wrapped table generated a mob's loot: its drop event leaves the drops alone. */
    static void tableRan(LootContext context) {
        Entity looted = context.getLootedEntity();
        if (looted instanceof EntityLivingBase) {
            synchronized (TABLE_RAN) {
                TABLE_RAN.add(looted);
            }
        }
    }
}
