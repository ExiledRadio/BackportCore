package com.exiledradio.backportcore.advancement;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.predicate.ModernPredicates;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.ICriterionTrigger;
import net.minecraft.advancements.PlayerAdvancements;
import net.minecraft.advancements.critereon.AbstractCriterionInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * {@code backportcore:modern}: a criterion of today's game that 1.12.2's own triggers cannot test (a biome tag, a
 * player predicate, a trigger 1.12.2 lacks), tested by Core with {@link ModernPredicates}. Its conditions are
 * {@code {"trigger": today's trigger, "conditions": today's conditions, "format": [major, minor]}};
 * {@link PackAdvancements} writes them. Triggers:
 *
 * <ul>
 *     <li>{@code location}, {@code tick}: once a second;</li>
 *     <li>{@code slept_in_bed}: on waking;</li>
 *     <li>{@code player_interacted_with_entity}: {@code item}, {@code entity};</li>
 *     <li>{@code item_used_on_block}, {@code any_block_use}, {@code default_block_use}: {@code location} (1.20's loot
 *     conditions at the block, with the held item as the tool; 1.19's {@code location} and {@code item});</li>
 *     <li>{@code started_riding};</li>
 *     <li>{@code fishing_rod_hooked}: {@code rod}, {@code item};</li>
 *     <li>{@code recipe_crafted}: {@code recipe_id}, {@code ingredients}.</li>
 * </ul>
 * Each also tests {@code player}. A condition it does not know is false.
 *
 * @since 1.9.0
 */
public final class ModernTrigger implements ICriterionTrigger<ModernTrigger.Instance> {

    public static final ResourceLocation ID = new ResourceLocation(BackportCore.MOD_ID, "modern");
    public static final ModernTrigger INSTANCE = new ModernTrigger();

    /** Today's triggers this one tests. */
    public static final Set<String> HANDLED = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "minecraft:location", "minecraft:tick", "minecraft:slept_in_bed", "minecraft:player_interacted_with_entity",
            "minecraft:item_used_on_block", "minecraft:any_block_use", "minecraft:default_block_use",
            "minecraft:started_riding", "minecraft:fishing_rod_hooked", "minecraft:recipe_crafted")));

    private final Map<PlayerAdvancements, Set<Listener<Instance>>> listeners = new HashMap<PlayerAdvancements, Set<Listener<Instance>>>();

    private ModernTrigger() {
    }

    /** Pre-init: into vanilla's trigger list ({@code CriteriaTriggers.register} is private) and onto the event bus. */
    public static void register() {
        try {
            Method m = ObfuscationReflectionHelper.findMethod(CriteriaTriggers.class, "func_192118_a", ICriterionTrigger.class,
                    ICriterionTrigger.class);
            m.invoke(null, INSTANCE);
            MinecraftForge.EVENT_BUS.register(new Events());
        } catch (Exception e) {
            BackportCore.LOGGER.error("Could not register the backportcore:modern trigger; data pack criteria it tests cannot be earned.", e);
        }
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public synchronized void addListener(PlayerAdvancements advancements, Listener<Instance> listener) {
        this.listeners.computeIfAbsent(advancements, k -> new HashSet<Listener<Instance>>()).add(listener);
    }

    @Override
    public synchronized void removeListener(PlayerAdvancements advancements, Listener<Instance> listener) {
        Set<Listener<Instance>> set = this.listeners.get(advancements);
        if (set != null) {
            set.remove(listener);
            if (set.isEmpty()) {
                this.listeners.remove(advancements);
            }
        }
    }

    @Override
    public synchronized void removeAllListeners(PlayerAdvancements advancements) {
        this.listeners.remove(advancements);
    }

    @Override
    public Instance deserializeInstance(JsonObject json, JsonDeserializationContext context) {
        String trigger = ModernLoot.string(json, "trigger", "");
        JsonObject conditions = json.has("conditions") && json.get("conditions").isJsonObject() ? json.getAsJsonObject("conditions") : new JsonObject();
        PackFormat format = null;
        if (json.has("format")) {
            try {
                format = PackFormat.CODEC.decode(json.get("format"), "format");
            } catch (RuntimeException | com.exiledradio.backportcore.datapack.codec.DecodeException e) {
                format = null;
            }
        }
        return new Instance(trigger.indexOf(':') < 0 ? "minecraft:" + trigger : trigger, conditions, format);
    }

    /** Grants every criterion of this trigger whose test holds. */
    void fire(EntityPlayerMP player, String trigger, Predicate<Instance> test) {
        List<Listener<Instance>> hit = new ArrayList<Listener<Instance>>();
        synchronized (this) {
            Set<Listener<Instance>> set = this.listeners.get(player.getAdvancements());
            if (set == null) {
                return;
            }
            for (Listener<Instance> l : set) {
                Instance i = l.getCriterionInstance();
                if (i.trigger.equals(trigger) && i.player(player) && test.test(i)) {
                    hit.add(l);
                }
            }
        }
        for (Listener<Instance> l : hit) {
            l.grantCriterion(player.getAdvancements());
        }
    }

    /** @return true if some player has a criterion of this trigger waiting */
    synchronized boolean waiting(EntityPlayerMP player, String trigger) {
        Set<Listener<Instance>> set = this.listeners.get(player.getAdvancements());
        if (set != null) {
            for (Listener<Instance> l : set) {
                if (l.getCriterionInstance().trigger.equals(trigger)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** One criterion: today's trigger and its conditions. */
    public static final class Instance extends AbstractCriterionInstance {
        public final String trigger;
        public final JsonObject conditions;
        @Nullable
        public final PackFormat format;

        Instance(String trigger, JsonObject conditions, @Nullable PackFormat format) {
            super(ID);
            this.trigger = trigger;
            this.conditions = conditions;
            this.format = format;
        }

        public boolean player(EntityPlayerMP player) {
            return ModernPredicates.entity(this.conditions.get("player"), player, new net.minecraft.util.math.Vec3d(player.posX, player.posY, player.posZ), this.format);
        }

        /** @return true when every key but {@code player} is one of these (an unknown one makes the criterion false) */
        public boolean only(String... keys) {
            Set<String> known = new HashSet<String>(Arrays.asList(keys));
            known.add("player");
            for (Map.Entry<String, JsonElement> k : this.conditions.entrySet()) {
                if (!known.contains(k.getKey())) {
                    return false;
                }
            }
            return true;
        }

        /** 1.13-1.15's location criteria: the conditions besides {@code player} are where the player is. */
        public boolean where(EntityPlayerMP player) {
            JsonObject at = new JsonObject();
            for (Map.Entry<String, JsonElement> e : this.conditions.entrySet()) {
                if ("location".equals(e.getKey()) && e.getValue().isJsonObject()) {
                    for (Map.Entry<String, JsonElement> l : e.getValue().getAsJsonObject().entrySet()) {
                        at.add(l.getKey(), l.getValue());
                    }
                } else if (!"player".equals(e.getKey())) {
                    at.add(e.getKey(), e.getValue());
                }
            }
            return ModernPredicates.location(at, player.world, new BlockPos(player), this.format);
        }

        public boolean item(String key, ItemStack stack) {
            JsonElement p = this.conditions.get(key);
            return p == null || p.isJsonObject() && ModernLoot.itemMatches(p.getAsJsonObject(), stack, this.format);
        }

        public boolean entity(String key, @Nullable Entity entity, EntityPlayerMP player) {
            return ModernPredicates.entity(this.conditions.get(key), entity, new net.minecraft.util.math.Vec3d(player.posX, player.posY, player.posZ), this.format);
        }
    }

    /** The events that fire it. */
    public static final class Events {

        @SubscribeEvent
        public void onTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP) || event.player.ticksExisted % 20 != 0) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            INSTANCE.fire(player, "minecraft:location", i -> i.where(player));
            INSTANCE.fire(player, "minecraft:tick", i -> i.only());
        }

        @SubscribeEvent
        public void onWake(PlayerWakeUpEvent event) {
            if (event.getEntityPlayer() instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
                INSTANCE.fire(player, "minecraft:slept_in_bed", i -> i.where(player));
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onInteract(PlayerInteractEvent.EntityInteract event) {
            if (event.getEntityPlayer() instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
                ItemStack held = event.getItemStack();
                INSTANCE.fire(player, "minecraft:player_interacted_with_entity", i -> i.only("item", "entity")
                        && i.item("item", held) && i.entity("entity", event.getTarget(), player));
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
            if (!(event.getEntityPlayer() instanceof EntityPlayerMP) || !(event.getWorld() instanceof WorldServer)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
            WorldServer world = (WorldServer) event.getWorld();
            BlockPos pos = event.getPos();
            ItemStack held = event.getItemStack();
            Predicate<Instance> test = i -> i.only("location", "item") && blockUse(i, player, world, pos, held);
            INSTANCE.fire(player, "minecraft:any_block_use", test);
            INSTANCE.fire(player, "minecraft:default_block_use", test);
            if (!held.isEmpty()) {
                INSTANCE.fire(player, "minecraft:item_used_on_block", test);
            }
        }

        private static boolean blockUse(Instance i, EntityPlayerMP player, WorldServer world, BlockPos pos, ItemStack held) {
            JsonElement location = i.conditions.get("location");
            if (location != null && location.isJsonArray()) {
                ModernLoot.Context ctx = new ModernLoot.Context(world.rand, null, i.format).forBlock(world, held)
                        .about(player, world, new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
                if (!ModernLoot.test(location, ctx)) {
                    return false;
                }
            } else if (location != null && !ModernPredicates.location(location.getAsJsonObject(), world, pos, i.format)) {
                return false;
            }
            return i.item("item", held);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onMount(EntityMountEvent event) {
            if (event.isMounting() && event.getEntityMounting() instanceof EntityPlayerMP) {
                INSTANCE.fire((EntityPlayerMP) event.getEntityMounting(), "minecraft:started_riding", i -> i.only());
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onFished(ItemFishedEvent event) {
            if (event.getEntityPlayer() instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) event.getEntityPlayer();
                ItemStack rod = player.getHeldItemMainhand().getItem() instanceof net.minecraft.item.ItemFishingRod
                        ? player.getHeldItemMainhand() : player.getHeldItemOffhand();
                INSTANCE.fire(player, "minecraft:fishing_rod_hooked", i -> {
                    if (!i.only("rod", "item") || !i.item("rod", rod)) {
                        return false;
                    }
                    if (!i.conditions.has("item")) {
                        return true;
                    }
                    for (ItemStack drop : event.getDrops()) {
                        if (i.item("item", drop)) {
                            return true;
                        }
                    }
                    return false;
                });
            }
        }

        @SubscribeEvent
        public void onCrafted(PlayerEvent.ItemCraftedEvent event) {
            if (!(event.player instanceof EntityPlayerMP) || !INSTANCE.waiting((EntityPlayerMP) event.player, "minecraft:recipe_crafted")) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            IInventory grid = event.craftMatrix;
            IRecipe recipe = grid instanceof InventoryCrafting ? CraftingManager.findMatchingRecipe((InventoryCrafting) grid, player.world) : null;
            String id = recipe == null || recipe.getRegistryName() == null ? "" : recipe.getRegistryName().toString();
            List<ItemStack> inputs = new ArrayList<ItemStack>();
            for (int s = 0; s < grid.getSizeInventory(); s++) {
                if (!grid.getStackInSlot(s).isEmpty()) {
                    inputs.add(grid.getStackInSlot(s));
                }
            }
            INSTANCE.fire(player, "minecraft:recipe_crafted", i -> {
                if (!i.only("recipe_id", "ingredients")) {
                    return false;
                }
                if (i.conditions.has("recipe_id")) {
                    String want = i.conditions.get("recipe_id").getAsString();
                    if (!id.equals(want.indexOf(':') < 0 ? "minecraft:" + want : want)) {
                        return false;
                    }
                }
                if (i.conditions.has("ingredients")) {
                    List<ItemStack> left = new ArrayList<ItemStack>(inputs);
                    JsonArray wanted = i.conditions.getAsJsonArray("ingredients");
                    for (JsonElement w : wanted) {
                        boolean found = false;
                        for (int k = 0; k < left.size() && !found; k++) {
                            if (ModernLoot.itemMatches(w.getAsJsonObject(), left.get(k), i.format)) {
                                left.remove(k);
                                found = true;
                            }
                        }
                        if (!found) {
                            return false;
                        }
                    }
                }
                return true;
            });
        }
    }
}
