package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.ModernExport;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.structure.WorldFiles;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootPool;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Data packs' loot tables ({@code data/<ns>/loot_table/<path>.json}, 1.13-1.20's {@code loot_tables/}) in place of
 * 1.12.2's table of the same id, or of the id 1.12.2 names differently ({@code entities/zombified_piglin} is
 * 1.12.2's {@code entities/zombie_pigman}, through {@link ModernPalette#lootTable}). The table is replaced at the
 * highest priority; the backports' additions are taken off again unless config {@code dataPacks.keepFamilyLootAdditions} is on,
 * and loot modifiers still apply.
 *
 * <p>Read from the data packs only (not mod jars), the topmost pack's copy; a table 1.12.2 has no id for is still
 * rolled by a pack's {@code loot_table} entry that names it.
 *
 * @since 1.8.0
 */
public final class PackLootTables {

    /** A pack's table: its JSON and the format it is written for. */
    public static final class Found {
        public final JsonObject json;
        @Nullable
        public final PackFormat format;
        public final String path;

        Found(JsonObject json, @Nullable PackFormat format, String path) {
            this.json = json;
            this.format = format;
            this.path = path;
        }
    }

    private static final Map<String, Object> CACHE = new ConcurrentHashMap<String, Object>();
    private static final Object NONE = new Object();
    private static volatile int cacheGeneration = -1;
    @Nullable
    private static volatile File cacheWorld;
    /** Tables this class made, until the lowest-priority hook has seen them. */
    private static final Set<LootTable> MADE = Collections.newSetFromMap(new WeakHashMap<LootTable, Boolean>());

    PackLootTables() {
    }

    /** The packs changed: every table is read again. Since 1.9.0. */
    public static void forget() {
        CACHE.clear();
    }

    /** @return the topmost data pack's table of that id (today's or a release's name), or null */
    @Nullable
    public static Found find(String id) {
        if (!PackRepository.active()) {
            return null;
        }
        int generation = Tags.generation();
        File world = world();
        if (generation != cacheGeneration || !Objects.equals(world, cacheWorld)) {
            CACHE.clear();
            cacheGeneration = generation;
            cacheWorld = world;
        }
        String key = ResourceIds.full(id);
        Object hit = CACHE.get(key);
        if (hit == null) {
            hit = read(key);
            CACHE.put(key, hit == null ? NONE : hit);
        }
        return hit instanceof Found ? (Found) hit : null;
    }

    @Nullable
    private static Found read(String id) {
        int colon = id.indexOf(':');
        String ns = id.substring(0, colon);
        String path = id.substring(colon + 1);
        // The world's own packs first: they are above the global ones.
        for (String folder : new String[] {"loot_table", "loot_tables"}) {
            WorldFiles.Sourced w = WorldFiles.dataSourced(folder, new ResourceLocation(ns, path), ".json");
            if (w != null) {
                try (Reader r = new InputStreamReader(PackFolders.open(w.file), StandardCharsets.UTF_8)) {
                    JsonElement json = new JsonParser().parse(r);
                    if (json.isJsonObject()) {
                        return new Found(json.getAsJsonObject(), w.format, w.file.getPath());
                    }
                    BackportCore.LOGGER.error("Data pack loot table {} is not a JSON object; it is left out.", w.file);
                } catch (IOException | RuntimeException e) {
                    BackportCore.LOGGER.error("Could not read data pack loot table {}.", w.file, e);
                }
            }
        }
        for (String folder : new String[] {"loot_table", "loot_tables"}) {
            String file = "data/" + ns + "/" + folder + "/" + path + ".json";
            List<DataPacks.Sourced> copies = DataPacks.jsonAllSourced(file);
            for (int i = copies.size() - 1; i >= 0; i--) {
                DataPacks.Sourced c = copies.get(i);
                if (c.format == null) {
                    continue; // a mod jar's file: not a data pack's
                }
                if (!c.json.isJsonObject()) {
                    BackportCore.LOGGER.error("Data pack loot table {} is not a JSON object; 1.12.2's table is kept.", file);
                    return null;
                }
                return new Found(c.json.getAsJsonObject(), c.format, file);
            }
        }
        return null;
    }

    @Nullable
    private static File world() {
        try {
            return PackRepository.worldRoot();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** @return the pack's table for 1.12.2's id: under that id, or under today's name for it */
    @Nullable
    static Found forLegacy(ResourceLocation id) {
        Found f = find(id.toString());
        if (f == null) {
            String modern = ModernPalette.modernLootTable(id.toString());
            if (!modern.equals(id.toString())) {
                f = find(modern);
            }
        }
        if (f == null && id.getPath().startsWith("entities/") && !"minecraft".equals(id.getNamespace())
                && Family.get(id.getNamespace()) != null) {
            // A family backport's mob: its table is today's minecraft one.
            f = find("minecraft:" + id.getPath());
        }
        return f;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onTableLoad(LootTableLoadEvent event) {
        synchronized (MADE) {
            if (MADE.contains(event.getTable())) {
                return; // made by orPack for an id 1.12.2 has no file for
            }
        }
        Found found = forLegacy(event.getName());
        if (found == null) {
            return;
        }
        LootTable made = build(found, poolNames(event.getTable()));
        synchronized (MADE) {
            MADE.add(made);
        }
        event.setTable(made);
        BackportCore.LOGGER.debug("Loot table {} from data pack file {}.", event.getName(), found.path);
    }

    /**
     * The table a pack has for a family backport's mob that drops without one ({@code dropFewItems}): the warden's, the
     * ravager's. Null for any other mob, and with no pack's table. Since 1.9.0.
     */
    @Nullable
    public static ResourceLocation forTableless(Entity mob) {
        ResourceLocation id = EntityList.getKey(mob);
        if (id == null || "minecraft".equals(id.getNamespace()) || Family.get(id.getNamespace()) == null) {
            return null;
        }
        ResourceLocation today = new ResourceLocation("minecraft", "entities/" + id.getPath());
        return find(today.toString()) == null ? null : today;
    }

    /** {@link #forTableless} in place of what such a mob dropped itself; what it wore or held stays. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onMobDrops(LivingDropsEvent event) {
        EntityLivingBase mob = event.getEntityLiving();
        if (!(mob instanceof EntityLiving) || !(mob.world instanceof WorldServer) || mob.isChild()
                || !PackRepository.active()) {
            return;
        }
        ResourceLocation id = forTableless(mob);
        if (id == null || MobTables.of((EntityLiving) mob) != null) {
            return;
        }
        List<ItemStack> drops;
        try {
            drops = PlayerLoot.roll(mob, id, event.getSource());
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("The data pack loot table {} could not be rolled; the mob's own drops are kept.", id, e);
            return;
        }
        event.getDrops().removeIf(item -> {
            for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
                if (mob.getItemStackFromSlot(slot) == item.getItem()) {
                    return false;
                }
            }
            return true;
        });
        for (ItemStack stack : drops) {
            EntityItem item = new EntityItem(mob.world, mob.posX, mob.posY, mob.posZ, stack);
            item.setDefaultPickupDelay();
            event.getDrops().add(item);
        }
    }

    /** The block entity of the last block a player broke, saved before 1.12.2 removed it (copy functions read it). */
    private static WeakReference<World> brokenWorld = new WeakReference<World>(null);
    @Nullable
    private static BlockPos brokenPos;
    @Nullable
    private static NBTTagCompound brokenEntity;

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
    public void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getWorld() instanceof WorldServer) || !PackRepository.active()) {
            return;
        }
        TileEntity te = event.getWorld().getTileEntity(event.getPos());
        brokenWorld = new WeakReference<World>(event.getWorld());
        brokenPos = event.getPos().toImmutable();
        brokenEntity = te == null ? null : te.writeToNBT(new NBTTagCompound());
    }

    /** @return the block entity at a broken block as NBT: still in the world (explosions), or saved as a player broke it */
    @Nullable
    private static NBTTagCompound blockEntity(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (te != null && !te.isInvalid()) {
            return te.writeToNBT(new NBTTagCompound());
        }
        if (world == brokenWorld.get() && pos.equals(brokenPos)) {
            NBTTagCompound nbt = brokenEntity;
            brokenWorld.clear();
            brokenPos = null;
            brokenEntity = null;
            return nbt;
        }
        return null;
    }

    /**
     * A block whose drops a data pack's table names ({@code minecraft:blocks/<today's id>}): its drops are that table's,
     * rolled with the tool that broke it (silk touch, fortune, shears). Before the backports' own handlers, which may
     * still add to them; blocks no pack names drop as before.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onHarvestDrops(BlockEvent.HarvestDropsEvent event) {
        if (!(event.getWorld() instanceof WorldServer) || !PackRepository.active() || event.getState() == null) {
            return;
        }
        String modern;
        try {
            modern = ModernExport.modernName(event.getState());
        } catch (RuntimeException e) {
            return;
        }
        int colon = modern.indexOf(':');
        Found found = find(modern.substring(0, colon) + ":blocks/" + modern.substring(colon + 1));
        if (found == null) {
            return;
        }
        ItemStack tool = event.getHarvester() == null ? ItemStack.EMPTY
                : event.getHarvester().getHeldItemMainhand();
        ModernLoot.Context ctx = new ModernLoot.Context(event.getWorld().rand, null, found.format)
                .forBlock((WorldServer) event.getWorld(), tool).at(event.getPos())
                .withBlockEntity(blockEntity(event.getWorld(), event.getPos())).withState(event.getState()).by(event.getHarvester());
        List<ItemStack> drops = ModernLoot.roll(found.json, ctx);
        event.getDrops().clear();
        for (ItemStack stack : drops) {
            while (stack.getCount() > stack.getMaxStackSize()) {
                event.getDrops().add(stack.splitStack(stack.getMaxStackSize()));
            }
            if (!stack.isEmpty()) {
                event.getDrops().add(stack);
            }
        }
        event.setDropChance(1.0F);
    }

    /**
     * Today's {@code minecraft:} table that no file here has, but a backport ships under its own name
     * ({@code minecraft:chests/shipwreck_supply}, Update Aquatic's {@code updateaquaticbackport:chests/shipwreck_supply}):
     * a pack's structure names the first. A mapping ({@link ModernPalette#lootTable}) wins over a table of that path.
     */
    private static LootTable family(LootTable table, ResourceLocation id) {
        if (!"minecraft".equals(id.getNamespace())) {
            return table;
        }
        ResourceLocation own = familyTable(id);
        World world = own == null ? null : DimensionManager.getWorld(0);
        if (world == null || world.getLootTableManager() == null) {
            return table;
        }
        return world.getLootTableManager().getLootTableFromLocation(own);
    }

    /** @return the installed backport's table for today's {@code minecraft:} id, or null. Since 1.9.0. */
    @Nullable
    public static ResourceLocation familyTable(ResourceLocation id) {
        String mapped = ModernPalette.lootTable(id.toString());
        if (!mapped.equals(id.toString())) {
            return new ResourceLocation(mapped);
        }
        List<Family.Member> members = Family.MEMBERS;
        for (int i = members.size() - 1; i >= 0; i--) {
            String modid = members.get(i).modid;
            if (Loader.isModLoaded(modid)
                    && PackLootTables.class.getResource("/assets/" + modid + "/loot_tables/" + id.getPath() + ".json") != null) {
                return new ResourceLocation(modid, id.getPath());
            }
        }
        return null;
    }

    /**
     * Patch P142: what 1.12.2's loot table loader returns passes through here. The empty table, for an id 1.12.2 has no
     * file for, becomes a data pack's table of that id, with the load event posted as for a file (so the backports and
     * loot modifiers reach it).
     */
    public static LootTable orPack(LootTable table, ResourceLocation id) {
        if (table != LootTable.EMPTY_LOOT_TABLE || id == null) {
            return table;
        }
        Found found;
        try {
            found = find(id.toString());
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Could not look for a data pack loot table {}.", id, e);
            return table;
        }
        if (found == null) {
            return family(table, id);
        }
        LootTable made = build(found, Collections.<String>emptyList());
        synchronized (MADE) {
            MADE.add(made);
        }
        LootTableLoadEvent event = new LootTableLoadEvent(id, made, null);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return LootTable.EMPTY_LOOT_TABLE;
        }
        LootTable out = event.getTable();
        if (out == null) {
            return LootTable.EMPTY_LOOT_TABLE;
        }
        out.freeze();
        BackportCore.LOGGER.debug("Loot table {} from data pack file {} (no 1.12.2 file).", id, found.path);
        return out;
    }

    /**
     * Patch P142 too: 1.12.2's warning for an id it has no file for, left out when {@link #orPack} is about to give the
     * table. Since 1.9.5.
     */
    public static void warnMissing(Logger log, String message, Object id) {
        if (id instanceof ResourceLocation) {
            ResourceLocation table = (ResourceLocation) id;
            try {
                if (find(table.toString()) != null || "minecraft".equals(table.getNamespace()) && familyTable(table) != null) {
                    return;
                }
            } catch (RuntimeException e) {
                BackportCore.LOGGER.debug("Could not look for loot table {}.", id, e);
            }
        }
        log.warn(message, id);
    }

    /** One {@link ModernLootPool} per pack pool, named as 1.12.2's pool at that place, so a backport finds it. */
    static LootTable build(Found found, List<String> legacyNames) {
        JsonArray functions = ModernLoot.list(found.json, "functions", "modifier");
        List<LootPool> pools = new ArrayList<LootPool>();
        JsonArray list = found.json.has("pools") ? found.json.getAsJsonArray("pools") : new JsonArray();
        int i = 0;
        for (JsonElement p : list) {
            if (!p.isJsonObject()) {
                continue;
            }
            String name = i < legacyNames.size() ? legacyNames.get(i) : (i == 0 ? "main" : "pool" + i);
            pools.add(new ModernLootPool(name, p.getAsJsonObject(), functions, found.format));
            i++;
        }
        if (pools.isEmpty() && functions == null) {
            return new LootTable(new LootPool[0]);
        }
        return new LootTable(pools.toArray(new LootPool[0]));
    }

    /**
     * Called by the lowest-priority hook before loot modifiers wrap the table: with
     * {@code dataPacks.keepFamilyLootAdditions} off, a pack's table loses what the backports added to it.
     */
    static void afterAdditions(LootTable table) {
        boolean ours;
        synchronized (MADE) {
            ours = MADE.remove(table);
        }
        if (!ours || CoreConfig.dataPacks.keepFamilyLootAdditions) {
            return;
        }
        List<LootPool> pools = pools(table);
        if (pools == null) {
            return;
        }
        pools.removeIf(p -> !(p instanceof ModernLootPool));
        for (LootPool p : pools) {
            ((ModernLootPool) p).clearAdded();
        }
    }

    private static List<String> poolNames(@Nullable LootTable table) {
        List<String> out = new ArrayList<String>();
        List<LootPool> pools = table == null ? null : pools(table);
        if (pools != null) {
            for (LootPool p : pools) {
                out.add(p.getName());
            }
        }
        return out;
    }

    @Nullable
    private static Field poolsField;
    private static boolean poolsFailed;

    @Nullable
    @SuppressWarnings("unchecked")
    static List<LootPool> pools(LootTable table) {
        synchronized (PackLootTables.class) {
            if (poolsField == null && !poolsFailed) {
                try {
                    poolsField = ReflectionHelper.findField(LootTable.class, "pools", "field_186466_c");
                } catch (RuntimeException e) {
                    poolsFailed = true;
                }
            }
        }
        if (poolsField == null) {
            return null;
        }
        try {
            return (List<LootPool>) poolsField.get(table);
        } catch (IllegalAccessException e) {
            return null;
        }
    }
}
