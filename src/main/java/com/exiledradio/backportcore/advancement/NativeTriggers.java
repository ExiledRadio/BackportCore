package com.exiledradio.backportcore.advancement;

import com.exiledradio.backportcore.predicate.ModernPredicates;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.SlotCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionType;
import net.minecraft.util.DamageSource;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.DimensionType;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.BabyEntitySpawnEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.PotionEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Triggers 1.12.2 has, for criteria whose conditions its own trigger cannot test (a {@code player} test, an entity
 * tag, a 1.20 condition list): {@code backportcore:modern} fires them from the same moments, testing today's
 * conditions. Criteria 1.12.2 can express keep 1.12.2's trigger.
 *
 * @since 1.9.0
 */
public final class NativeTriggers {

    private static final ModernTrigger T = ModernTrigger.INSTANCE;

    private NativeTriggers() {
    }

    static void register() {
        ModernTrigger.handles("player_killed_entity", "entity_killed_player", "player_hurt_entity", "entity_hurt_player",
                "inventory_changed", "consume_item", "placed_block", "bred_animals", "tame_animal", "changed_dimension",
                "effects_changed", "villager_trade", "cured_zombie_villager", "summoned_entity", "brewed_potion", "enter_block",
                "item_durability_changed");
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    // ---- patch P170: 1.12.2's own triggers, for criteria only Core can test (asm.NativeTriggersTransformer)

    public static void villagerTrade(EntityPlayerMP player, EntityVillager villager, ItemStack stack) {
        T.fire(player, "minecraft:villager_trade", i -> i.only("villager", "item") && i.entity("villager", villager, player) && i.item("item", stack));
    }

    public static void curedZombieVillager(EntityPlayerMP player, EntityZombie zombie, EntityVillager villager) {
        T.fire(player, "minecraft:cured_zombie_villager", i -> i.only("zombie", "villager") && i.entity("zombie", zombie, player)
                && i.entity("villager", villager, player));
    }

    public static void summonedEntity(EntityPlayerMP player, Entity entity) {
        T.fire(player, "minecraft:summoned_entity", i -> i.only("entity") && i.entity("entity", entity, player));
    }

    public static void brewedPotion(EntityPlayerMP player, PotionType potion) {
        T.fire(player, "minecraft:brewed_potion", i -> i.only("potion") && potionIs(i.conditions.get("potion"), potion));
    }

    public static void enterBlock(EntityPlayerMP player, IBlockState state) {
        T.fire(player, "minecraft:enter_block", i -> i.only("block", "blocks", "state") && i.block("block", state) && blocksAre(i, state));
    }

    public static void itemDurabilityChanged(EntityPlayerMP player, ItemStack stack, int damage) {
        T.fire(player, "minecraft:item_durability_changed", i -> i.only("item", "durability", "delta") && i.item("item", stack)
                && i.ints("durability", stack.getMaxDamage() - damage) && i.ints("delta", stack.getItemDamage() - damage));
    }

    /** A potion id, a list of them, or {"potions": either}. */
    public static boolean potionIs(JsonElement want, PotionType potion) {
        if (want == null) {
            return true;
        }
        if (want.isJsonObject()) {
            return !want.getAsJsonObject().has("potions") || potionIs(want.getAsJsonObject().get("potions"), potion);
        }
        if (want.isJsonArray()) {
            for (JsonElement e : want.getAsJsonArray()) {
                if (potionIs(e, potion)) {
                    return true;
                }
            }
            return false;
        }
        try {
            return potion.getRegistryName() != null && PackAdvancements.potion(want.getAsString()).equals(potion.getRegistryName().toString());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** {@code blocks}: an id or a list of them. */
    static boolean blocksAre(ModernTrigger.Instance i, IBlockState state) {
        JsonElement b = i.conditions.get("blocks");
        if (b == null) {
            return true;
        }
        for (JsonElement e : b.isJsonArray() ? b.getAsJsonArray() : single(b)) {
            if (e.isJsonPrimitive() && ModernPredicates.isBlock(e.getAsString(), state, i.format)) {
                return true;
            }
        }
        return false;
    }

    private static JsonArray single(JsonElement e) {
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }

    /** Today's damage predicate: {@code dealt}, {@code taken}, {@code source_entity}, {@code blocked}, {@code type}. */
    static boolean damage(ModernTrigger.Instance i, String key, float dealt, float taken, DamageSource source, EntityPlayerMP player) {
        JsonElement d = i.conditions.get(key);
        if (d == null) {
            return true;
        }
        if (!d.isJsonObject()) {
            return false;
        }
        JsonObject o = d.getAsJsonObject();
        Vec3d at = new Vec3d(player.posX, player.posY, player.posZ);
        return ModernPredicates.within(o.get("dealt"), dealt) && ModernPredicates.within(o.get("taken"), taken)
                && (!o.has("source_entity") || ModernPredicates.entity(o.get("source_entity"), source.getTrueSource(), at, i.format))
                // Core fires for hits that landed: a test for a blocked one is false.
                && (!o.has("blocked") || !o.get("blocked").getAsBoolean())
                && (!o.has("type") || o.get("type").isJsonObject() && ModernPredicates.damageSource(o.getAsJsonObject("type"), source, at, i.format));
    }

    public static final class Events {

        /** What each hit dealt before armor, until 1.12.2 says what it took. */
        private final Map<EntityLivingBase, Float> dealt = Collections.synchronizedMap(new WeakHashMap<EntityLivingBase, Float>());
        private final Map<EntityPlayerMP, Listener> listening = Collections.synchronizedMap(new WeakHashMap<EntityPlayerMP, Listener>());

        // -- kills and hurts

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onDeath(LivingDeathEvent event) {
            DamageSource source = event.getSource();
            EntityLivingBase dead = event.getEntityLiving();
            if (source.getTrueSource() instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) source.getTrueSource();
                T.fire(player, "minecraft:player_killed_entity", i -> i.only("entity", "killing_blow")
                        && i.entity("entity", dead, player) && i.damage("killing_blow", source, player));
            }
            if (dead instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) dead;
                Entity killer = source.getTrueSource();
                T.fire(player, "minecraft:entity_killed_player", i -> i.only("entity", "killing_blow")
                        && i.entity("entity", killer, player) && i.damage("killing_blow", source, player));
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onHurt(LivingHurtEvent event) {
            this.dealt.put(event.getEntityLiving(), event.getAmount());
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onDamage(LivingDamageEvent event) {
            EntityLivingBase hurt = event.getEntityLiving();
            DamageSource source = event.getSource();
            Float before = this.dealt.remove(hurt);
            float dealt = before == null ? event.getAmount() : before;
            float taken = event.getAmount();
            if (source.getTrueSource() instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) source.getTrueSource();
                T.fire(player, "minecraft:player_hurt_entity", i -> i.only("entity", "damage")
                        && i.entity("entity", hurt, player) && damage(i, "damage", dealt, taken, source, player));
            }
            if (hurt instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) hurt;
                T.fire(player, "minecraft:entity_hurt_player", i -> i.only("damage") && damage(i, "damage", dealt, taken, source, player));
            }
        }

        // -- items and blocks

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onEaten(LivingEntityUseItemEvent.Finish event) {
            if (event.getEntityLiving() instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) event.getEntityLiving();
                ItemStack used = event.getItem();
                T.fire(player, "minecraft:consume_item", i -> i.only("item") && i.item("item", used));
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onPlace(BlockEvent.PlaceEvent event) {
            if (!(event.getPlayer() instanceof EntityPlayerMP)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.getPlayer();
            ItemStack held = player.getHeldItem(event.getHand());
            T.fire(player, "minecraft:placed_block", i -> i.only("block", "state", "location", "item")
                    && i.block("block", event.getPlacedBlock()) && i.location("location", player, event.getWorld(), event.getPos(), held)
                    && i.item("item", held));
        }

        // -- animals

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onBred(BabyEntitySpawnEvent event) {
            if (event.getCausedByPlayer() instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) event.getCausedByPlayer();
                Entity a = event.getParentA();
                Entity b = event.getParentB();
                Entity child = event.getChild();
                T.fire(player, "minecraft:bred_animals", i -> i.only("parent", "partner", "child")
                        && i.entity("child", child, player)
                        && (i.entity("parent", a, player) && i.entity("partner", b, player)
                        || i.entity("parent", b, player) && i.entity("partner", a, player)));
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
        public void onTamed(AnimalTameEvent event) {
            if (event.getTamer() instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) event.getTamer();
                Entity animal = event.getAnimal();
                T.fire(player, "minecraft:tame_animal", i -> i.only("entity") && i.entity("entity", animal, player));
            }
        }

        // -- the player

        @SubscribeEvent
        public void onTravel(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.player instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) event.player;
                String from = dimension(event.fromDim);
                String to = dimension(event.toDim);
                T.fire(player, "minecraft:changed_dimension", i -> i.only("from", "to")
                        && (!i.conditions.has("from") || from.equals(full(i.conditions.get("from").getAsString())))
                        && (!i.conditions.has("to") || to.equals(full(i.conditions.get("to").getAsString()))));
            }
        }

        /** Players whose effects changed: tested once the change is done, at the end of their tick. */
        private final Set<EntityPlayerMP> effectsChanged = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<EntityPlayerMP, Boolean>()));

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onEffectAdded(PotionEvent.PotionAddedEvent event) {
            changed(event.getEntityLiving());
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onEffectRemoved(PotionEvent.PotionRemoveEvent event) {
            changed(event.getEntityLiving());
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onEffectExpired(PotionEvent.PotionExpiryEvent event) {
            changed(event.getEntityLiving());
        }

        private void changed(EntityLivingBase living) {
            if (living instanceof EntityPlayerMP && T.waiting((EntityPlayerMP) living, "minecraft:effects_changed")) {
                this.effectsChanged.add((EntityPlayerMP) living);
            }
        }

        /** Today's effects_changed: the player's effects after the change; what caused it ({@code source}) is not known. */
        @SubscribeEvent
        public void onPlayerTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP)
                    || !this.effectsChanged.remove(event.player)) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            T.fire(player, "minecraft:effects_changed", i -> {
                if (!i.only("effects", "source") || i.conditions.has("source")) {
                    return false;
                }
                JsonElement e = i.conditions.get("effects");
                if (e == null) {
                    return true;
                }
                JsonObject p = new JsonObject();
                p.add("effects", e);
                return ModernPredicates.entity(p, player, null, i.format);
            });
        }

        // -- inventory_changed: a listener on each player's own inventory, as 1.12.2's player is

        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            listen(event.player);
        }

        @SubscribeEvent
        public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
            listen(event.player);
        }

        private void listen(EntityPlayer p) {
            if (p instanceof EntityPlayerMP && !(p instanceof FakePlayer)) {
                EntityPlayerMP player = (EntityPlayerMP) p;
                Listener l = new Listener(player);
                this.listening.put(player, l);
                player.inventoryContainer.addListener(l);
            }
        }
    }

    /** 1.12.2's player is told of each slot of its own inventory; this one fires today's inventory_changed. */
    private static final class Listener implements IContainerListener {
        private final WeakReference<EntityPlayerMP> player;
        private boolean ready;

        Listener(EntityPlayerMP player) {
            this.player = new WeakReference<EntityPlayerMP>(player);
        }

        @Override
        public void sendAllContents(Container container, NonNullList<ItemStack> items) {
            // addListener sends everything once: not a change.
            this.ready = true;
        }

        @Override
        public void sendSlotContents(Container container, int slot, ItemStack stack) {
            EntityPlayerMP p = this.player.get();
            if (!this.ready || p == null || container != p.inventoryContainer || container.getSlot(slot) instanceof SlotCrafting
                    || !T.waiting(p, "minecraft:inventory_changed")) {
                return;
            }
            inventoryChanged(p, p.inventory, stack);
        }

        @Override
        public void sendWindowProperty(Container container, int id, int value) {
        }

        @Override
        public void sendAllWindowProperties(Container container, IInventory inventory) {
        }
    }

    /** Today's InventoryChangeTrigger: the slots' counts, and the item tests against the changed stack or the inventory. */
    static void inventoryChanged(EntityPlayerMP player, IInventory inv, ItemStack changed) {
        int full = 0;
        int empty = 0;
        int occupied = 0;
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        for (int s = 0; s < inv.getSizeInventory(); s++) {
            ItemStack st = inv.getStackInSlot(s);
            if (st.isEmpty()) {
                empty++;
            } else {
                occupied++;
                stacks.add(st);
                if (st.getCount() >= st.getMaxStackSize()) {
                    full++;
                }
            }
        }
        int fFull = full;
        int fEmpty = empty;
        int fOccupied = occupied;
        T.fire(player, "minecraft:inventory_changed", i -> {
            if (!i.only("slots", "items")) {
                return false;
            }
            JsonElement slots = i.conditions.get("slots");
            if (slots != null) {
                JsonObject s = slots.getAsJsonObject();
                if (!ModernPredicates.within(s.get("full"), fFull) || !ModernPredicates.within(s.get("empty"), fEmpty)
                        || !ModernPredicates.within(s.get("occupied"), fOccupied)) {
                    return false;
                }
            }
            JsonElement items = i.conditions.get("items");
            if (items == null) {
                return true;
            }
            JsonArray list = items.getAsJsonArray();
            if (list.size() == 0) {
                return true;
            }
            if (list.size() == 1) {
                return !changed.isEmpty() && i.itemIs(list.get(0), changed);
            }
            List<JsonElement> left = new ArrayList<JsonElement>();
            for (JsonElement e : list) {
                left.add(e);
            }
            for (ItemStack st : stacks) {
                left.removeIf(e -> i.itemIs(e, st));
                if (left.isEmpty()) {
                    return true;
                }
            }
            return left.isEmpty();
        });
    }

    private static String dimension(int id) {
        switch (id) {
            case -1:
                return "minecraft:the_nether";
            case 0:
                return "minecraft:overworld";
            case 1:
                return "minecraft:the_end";
            default:
                DimensionType type = DimensionManager.isDimensionRegistered(id)
                        ? DimensionManager.getProviderType(id) : null;
                return type == null ? "dim" + id : full(type.getName());
        }
    }

    private static String full(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }
}
