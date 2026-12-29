package com.exiledradio.backportcore.advancement;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.codec.DecodeException;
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
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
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
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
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
 *     <li>{@code recipe_crafted}: {@code recipe_id}, {@code ingredients};</li>
 *     <li>{@code using_item}: {@code item}, each tick of use;</li>
 *     <li>{@code thrown_item_picked_up_by_player}: {@code item}, {@code entity} (the player who threw it);</li>
 *     <li>{@code fall_from_height}: {@code start_position}, {@code distance}, on landing;</li>
 *     <li>{@code player_sheared_equipment}: {@code item}, {@code entity};</li>
 *     <li>{@code killed_by_arrow}: {@code victims}, {@code unique_entity_types}; {@code fired_from_weapon} is false
 *     (1.12.2's arrows do not know their bow).</li>
 * </ul>
 * Each also tests {@code player}. A condition it does not know is false. A backport that fires one of today's
 * triggers itself declares it with {@link #handles} in pre-init and calls {@link #fire}, so pack criteria of that
 * trigger come here with their full conditions instead of being impossible.
 *
 * @since 1.9.0
 */
public final class ModernTrigger implements ICriterionTrigger<ModernTrigger.Instance> {

    public static final ResourceLocation ID = new ResourceLocation(BackportCore.MOD_ID, "modern");
    public static final ModernTrigger INSTANCE = new ModernTrigger();

    private static final Set<String> HANDLES = Collections.synchronizedSet(new LinkedHashSet<String>(Arrays.asList(
            "minecraft:location", "minecraft:tick", "minecraft:slept_in_bed", "minecraft:player_interacted_with_entity",
            "minecraft:item_used_on_block", "minecraft:any_block_use", "minecraft:default_block_use",
            "minecraft:started_riding", "minecraft:fishing_rod_hooked", "minecraft:recipe_crafted", "minecraft:using_item",
            "minecraft:thrown_item_picked_up_by_player", "minecraft:fall_from_height", "minecraft:killed_by_arrow",
            "minecraft:player_sheared_equipment")));

    /** Today's triggers this one tests: Core's and those backports declared ({@link #handles}). */
    public static final Set<String> HANDLED = Collections.unmodifiableSet(HANDLES);

    /**
     * Declares today's triggers a mod fires through {@link #fire} ({@code minecraft:shot_crossbow}), in pre-init or
     * init, before advancements load. Since 1.9.0.
     */
    public static void handles(String... triggers) {
        for (String t : triggers) {
            HANDLES.add(t.indexOf(':') < 0 ? "minecraft:" + t : t);
        }
    }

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
            } catch (RuntimeException | DecodeException e) {
                format = null;
            }
        }
        return new Instance(trigger.indexOf(':') < 0 ? "minecraft:" + trigger : trigger, conditions, format);
    }

    /**
     * Grants every criterion of today's trigger ({@code minecraft:shot_crossbow}) whose {@code player} holds and whose
     * test holds. The test should be false for a condition it does not read ({@link Instance#only}).
     */
    public void fire(EntityPlayerMP player, String trigger, Predicate<Instance> test) {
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

    /** @return true if this player has a criterion of this trigger waiting */
    public synchronized boolean waiting(EntityPlayerMP player, String trigger) {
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
            return ModernPredicates.entity(this.conditions.get("player"), player, new Vec3d(player.posX, player.posY, player.posZ), this.format);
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

        /** One of today's item predicates on a stack. Since 1.9.0. */
        public boolean itemIs(JsonElement p, ItemStack stack) {
            return p.isJsonObject() && ModernLoot.itemMatches(p.getAsJsonObject(), stack, this.format);
        }

        public boolean entity(String key, @Nullable Entity entity, EntityPlayerMP player) {
            return ModernPredicates.entity(this.conditions.get(key), entity, new Vec3d(player.posX, player.posY, player.posZ), this.format);
        }

        /** A list of entity tests ({@code victims}): each one holds for some entity. Since 1.9.0. */
        public boolean entities(String key, Collection<? extends Entity> entities, EntityPlayerMP player) {
            JsonElement p = this.conditions.get(key);
            if (p == null) {
                return true;
            }
            if (!p.isJsonArray()) {
                return false;
            }
            for (JsonElement want : p.getAsJsonArray()) {
                boolean found = false;
                for (Entity e : entities) {
                    if (ModernPredicates.entity(want, e, new Vec3d(player.posX, player.posY, player.posZ), this.format)) {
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

        /** A number or range ({@code bees_inside}). Since 1.9.0. */
        public boolean ints(String key, int value) {
            return ModernPredicates.within(this.conditions.get(key), value);
        }

        /** A location: today's predicate object, or 1.20's list of loot conditions at the position. Since 1.9.0. */
        public boolean location(String key, EntityPlayerMP player, World world, BlockPos pos, ItemStack tool) {
            JsonElement location = this.conditions.get(key);
            if (location == null) {
                return true;
            }
            if (location.isJsonArray()) {
                if (!(world instanceof WorldServer)) {
                    return false;
                }
                ModernLoot.Context ctx = new ModernLoot.Context(world.rand, null, this.format).forBlock((WorldServer) world, tool).withState(world.getBlockState(pos))
                        .about(player, (WorldServer) world, new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
                return ModernLoot.test(location, ctx);
            }
            return location.isJsonObject() && ModernPredicates.location(location.getAsJsonObject(), world, pos, this.format);
        }

        /** A block id ({@code block}) and its {@code state} properties. Since 1.9.0. */
        public boolean block(String key, IBlockState state) {
            JsonElement b = this.conditions.get(key);
            if (b != null && (!b.isJsonPrimitive() || !ModernPredicates.isBlock(b.getAsString(), state, this.format))) {
                return false;
            }
            JsonElement s = this.conditions.get("state");
            return s == null || s.isJsonObject() && ModernPredicates.state(s.getAsJsonObject(), state);
        }

        /** A damage source predicate ({@code killing_blow}). Since 1.9.0. */
        public boolean damage(String key, DamageSource source, EntityPlayerMP player) {
            JsonElement d = this.conditions.get(key);
            return d == null || d.isJsonObject() && ModernPredicates.damageSource(d.getAsJsonObject(), source,
                    new Vec3d(player.posX, player.posY, player.posZ), this.format);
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
            return i.location("location", player, world, pos, held) && i.item("item", held);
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
                ItemStack rod = player.getHeldItemMainhand().getItem() instanceof ItemFishingRod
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

        /** Where each player last stood before falling. */
        private final Map<EntityPlayerMP, Vec3d> fallStart = new WeakHashMap<EntityPlayerMP, Vec3d>();

        @SubscribeEvent
        public void onFallTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            Vec3d here = new Vec3d(player.posX, player.posY, player.posZ);
            if (player.fallDistance <= 0.0F) {
                Vec3d start = player.onGround ? this.fallStart.remove(player) : null;
                if (start != null && !player.isInWater() && !player.capabilities.isFlying) {
                    INSTANCE.fire(player, "minecraft:fall_from_height", i -> i.only("start_position", "distance")
                            && (!i.conditions.has("start_position") || ModernPredicates.location(i.conditions.getAsJsonObject("start_position"),
                                    player.world, new BlockPos(start), i.format))
                            && (!i.conditions.has("distance") || ModernPredicates.distance(i.conditions.getAsJsonObject("distance"), start, here)));
                }
                if (!player.onGround) {
                    this.fallStart.put(player, here);
                } else {
                    this.fallStart.remove(player);
                }
            } else if (!this.fallStart.containsKey(player)) {
                this.fallStart.put(player, here);
            }
        }

        @SubscribeEvent
        public void onUsing(LivingEntityUseItemEvent.Tick event) {
            if (event.getEntityLiving() instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
                ItemStack stack = event.getItem();
                INSTANCE.fire(player, "minecraft:using_item", i -> i.only("item") && i.item("item", stack));
            }
        }

        @SubscribeEvent
        public void onPickup(PlayerEvent.ItemPickupEvent event) {
            if (!(event.player instanceof EntityPlayerMP) || event.getOriginalEntity() == null) {
                return;
            }
            String thrower = event.getOriginalEntity().getThrower();
            if (thrower == null) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            EntityPlayerMP by = player.getServer() == null ? null : player.getServer().getPlayerList().getPlayerByUsername(thrower);
            ItemStack stack = event.getStack();
            INSTANCE.fire(player, "minecraft:thrown_item_picked_up_by_player", i -> i.only("item", "entity")
                    && i.item("item", stack) && (!i.conditions.has("entity") || i.entity("entity", by, player)));
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onArrowKill(LivingDeathEvent event) {
            DamageSource source = event.getSource();
            if (!(source.getImmediateSource() instanceof EntityArrow)
                    || !(source.getTrueSource() instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) source.getTrueSource();
            Entity victim = event.getEntityLiving();
            INSTANCE.fire(player, "minecraft:killed_by_arrow", i -> {
                if (!i.only("victims", "unique_entity_types") || i.conditions.has("fired_from_weapon")) {
                    return false;
                }
                if (i.conditions.has("unique_entity_types") && !ModernPredicates.within(i.conditions.get("unique_entity_types"), 1.0F)) {
                    return false;
                }
                JsonElement victims = i.conditions.get("victims");
                if (victims == null) {
                    return true;
                }
                JsonArray list = victims.isJsonArray() ? victims.getAsJsonArray() : new JsonArray();
                // One arrow kills one entity on 1.12.2: at most one victim test, and it must hold.
                return list.size() == 0 || list.size() == 1 && ModernPredicates.entity(list.get(0), victim,
                        new Vec3d(player.posX, player.posY, player.posZ), i.format);
            });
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
            INSTANCE.fire(player, "minecraft:recipe_crafted", i -> crafted(i, id, inputs));
        }

        /** {@code recipe_crafted}'s test: the recipe id and each ingredient test held by a different input. */
        static boolean crafted(Instance i, String id, List<ItemStack> inputs) {
            {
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
            }
        }
    }
}
