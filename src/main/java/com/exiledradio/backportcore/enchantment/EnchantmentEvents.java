package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.attribute.CoreAttributes;
import com.exiledradio.backportcore.loot.ModernLoot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.CombatRules;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerPickupXpEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Where 1.21's enchantment effect components happen on 1.12.2, server side: {@code attributes} (on equip),
 * {@code tick}, {@code location_changed}, {@code post_attack}, {@code damage_immunity}, projectile {@code damage},
 * {@code armor_effectiveness}, {@code knockback}, {@code projectile_spawned}, {@code hit_block},
 * {@code block_experience}, {@code mob_experience} and {@code repair_with_xp}. Each handler returns at once when no
 * loaded enchantment has its component.
 *
 * <p>A projectile remembers the item it was shot from (the bow, crossbow or trident), as today's game does, so the
 * weapon's enchantments count when the projectile hits.
 *
 * @since 1.9.0
 */
public final class EnchantmentEvents {

    private static final String SEEN = "bc_ench_shot";
    private static final ThreadLocal<EntityLivingBase> VICTIM = new ThreadLocal<EntityLivingBase>();
    private static final Map<Entity, ItemStack> WEAPONS = Collections.synchronizedMap(new WeakHashMap<Entity, ItemStack>());
    private static final Map<Entity, BlockPos> LAST_POS = Collections.synchronizedMap(new WeakHashMap<Entity, BlockPos>());
    /** Attribute modifiers Core put on an entity, by slot (attributes) and for location effects. */
    private static final Map<EntityLivingBase, Map<String, Map<UUID, IAttributeInstance>>> APPLIED =
            Collections.synchronizedMap(new WeakHashMap<EntityLivingBase, Map<String, Map<UUID, IAttributeInstance>>>());

    /** Called after a load. */
    static void reloaded() {
        FunctionRunner.get().reload();
    }

    /** @return the entity whose damage 1.12.2 is reducing on this thread (for {@code damage_protection}), or null */
    @Nullable
    static EntityLivingBase currentVictim() {
        return VICTIM.get();
    }

    /** @return the weapon a projectile was shot from, or EMPTY */
    public static ItemStack weapon(@Nullable Entity projectile) {
        if (projectile == null) {
            return ItemStack.EMPTY;
        }
        synchronized (WEAPONS) {
            ItemStack s = WEAPONS.get(projectile);
            return s == null ? ItemStack.EMPTY : s;
        }
    }

    // ---- attacks

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onHurt(LivingHurtEvent event) {
        EntityLivingBase victim = event.getEntityLiving();
        if (victim.world.isRemote) {
            return;
        }
        DamageSource source = event.getSource();
        Entity direct = source.getImmediateSource();
        Entity attacker = source.getTrueSource();
        // A projectile's weapon: its damage effects (melee goes through calcDamageByCreature, P152).
        ItemStack weapon = weapon(direct);
        float amount = event.getAmount();
        if (!weapon.isEmpty() && ModernEnchantments.hasComponent("damage")) {
            final float[] add = {0.0F};
            EnchantmentEffects.forEach(weapon, null, "damage", (e, level, stack, slot, fx) -> {
                EffectContext ctx = context(victim, level, stack, null, attacker).damage(source).self(victim);
                add[0] += EnchantmentEffects.values(fx, ctx, 0.0F);
            });
            amount += add[0];
        }
        if (ModernEnchantments.hasComponent("armor_effectiveness") && !source.isUnblockable()) {
            ItemStack w = !weapon.isEmpty() ? weapon : attacker instanceof EntityLivingBase && direct == attacker
                    ? ((EntityLivingBase) attacker).getHeldItemMainhand() : ItemStack.EMPTY;
            final float[] eff = {1.0F};
            EnchantmentEffects.forEach(w, null, "armor_effectiveness", (e, level, stack, slot, fx) -> {
                EffectContext ctx = context(victim, level, stack, null, attacker).damage(source).self(victim);
                eff[0] = EnchantmentEffects.values(fx, ctx, eff[0]);
            });
            if (eff[0] != 1.0F && amount > 0.0F) {
                float armor = victim.getTotalArmorValue();
                float tough = (float) victim.getEntityAttribute(SharedMonsterAttributes.ARMOR_TOUGHNESS).getAttributeValue();
                float now = CombatRules.getDamageAfterAbsorb(amount, armor, tough);
                float wanted = CombatRules.getDamageAfterAbsorb(amount, Math.max(0.0F, armor * eff[0]), tough);
                if (now > 0.0F) {
                    amount = amount * wanted / now;
                }
            }
        }
        if (amount != event.getAmount()) {
            event.setAmount(Math.max(0.0F, amount));
        }
    }

    /** The victim for {@code damage_protection}: 1.12.2 reduces damage after this event, before LivingDamageEvent. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onHurtLast(LivingHurtEvent event) {
        if (!event.isCanceled() && ModernEnchantments.hasComponent("damage_protection")) {
            VICTIM.set(event.getEntityLiving());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onDamageFirst(LivingDamageEvent event) {
        VICTIM.remove();
    }

    /** {@code post_attack}: after damage, the attacker's (or its projectile's weapon's) and the victim's enchantments. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onDamage(LivingDamageEvent event) {
        EntityLivingBase victim = event.getEntityLiving();
        if (event.isCanceled() || victim.world.isRemote || !ModernEnchantments.hasComponent("post_attack")) {
            return;
        }
        DamageSource source = event.getSource();
        Entity attacker = source.getTrueSource();
        Entity direct = source.getImmediateSource();
        ItemStack weapon = weapon(direct);
        if (!weapon.isEmpty()) {
            EnchantmentEffects.forEach(weapon, null, "post_attack",
                    (e, level, stack, slot, fx) -> postAttack(fx, "attacker", level, stack, null, attacker, victim, source));
        } else if (attacker instanceof EntityLivingBase) {
            EntityLivingBase a = (EntityLivingBase) attacker;
            EnchantmentEffects.forEach(a, "post_attack",
                    (e, level, stack, slot, fx) -> postAttack(fx, "attacker", level, stack, slot, a, victim, source));
        }
        EnchantmentEffects.forEach(victim, "post_attack",
                (e, level, stack, slot, fx) -> postAttack(fx, "victim", level, stack, slot, victim, victim, source));
    }

    private static void postAttack(JsonElement fx, String enchanted, int level, ItemStack stack, @Nullable EntityEquipmentSlot slot,
                                   @Nullable Entity owner, EntityLivingBase victim, DamageSource source) {
        for (JsonElement entry : EnchantmentDef.list(fx)) {
            if (!entry.isJsonObject()) {
                continue;
            }
            JsonObject o = entry.getAsJsonObject();
            if (!enchanted.equals(ModernLoot.string(o, "enchanted", "attacker"))) {
                continue;
            }
            EffectContext ctx = context(victim, level, stack, slot, owner).damage(source).self(victim);
            if (!EffectConditions.test(o.get("requirements"), ctx)) {
                continue;
            }
            String affected = ModernLoot.string(o, "affected", "victim");
            Entity target = "attacker".equals(affected) ? source.getTrueSource()
                    : "damaging_entity".equals(affected) ? source.getImmediateSource() : victim;
            if (target != null) {
                EnchantmentEffects.run(o.get("effect"), ctx, target, target.getPositionVector());
            }
        }
    }

    /** {@code damage_immunity}: the victim's enchantments cancel the damage. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onAttack(LivingAttackEvent event) {
        EntityLivingBase victim = event.getEntityLiving();
        if (victim.world.isRemote || !ModernEnchantments.hasComponent("damage_immunity")) {
            return;
        }
        final boolean[] immune = {false};
        EnchantmentEffects.forEach(victim, "damage_immunity", (e, level, stack, slot, fx) -> {
            for (JsonElement entry : EnchantmentDef.list(fx)) {
                if (immune[0] || !entry.isJsonObject()) {
                    continue;
                }
                EffectContext ctx = context(victim, level, stack, slot, victim).damage(event.getSource()).self(victim);
                if (EffectConditions.test(entry.getAsJsonObject().get("requirements"), ctx)) {
                    immune[0] = true;
                }
            }
        });
        if (immune[0]) {
            event.setCanceled(true);
        }
    }

    /** {@code knockback}: the attacker's weapon adds to the knockback (half a block of strength a level, as 1.12.2's). */
    @SubscribeEvent
    public void onKnockback(LivingKnockBackEvent event) {
        if (event.getEntityLiving().world.isRemote || !ModernEnchantments.hasComponent("knockback")) {
            return;
        }
        Entity source = event.getOriginalAttacker();
        ItemStack weapon = weapon(source);
        EntityLivingBase holder = null;
        if (weapon.isEmpty() && source instanceof EntityLivingBase) {
            holder = (EntityLivingBase) source;
            weapon = holder.getHeldItemMainhand();
        }
        final float[] add = {0.0F};
        final EntityLivingBase owner = holder;
        EnchantmentEffects.forEach(weapon, null, "knockback", (e, level, stack, slot, fx) -> {
            EffectContext ctx = context(event.getEntityLiving(), level, stack, null, owner).self(event.getEntityLiving());
            ctx.attacker = source;
            add[0] += EnchantmentEffects.values(fx, ctx, 0.0F);
        });
        if (add[0] != 0.0F) {
            event.setStrength(Math.max(0.0F, event.getStrength() + add[0] * 0.5F));
        }
    }

    // ---- equipment, ticks and moving

    /** {@code attributes}: the enchantments of an item put on add their modifiers; those of the item taken off go. */
    @SubscribeEvent
    public void onEquip(LivingEquipmentChangeEvent event) {
        EntityLivingBase entity = event.getEntityLiving();
        if (entity.world.isRemote) {
            return;
        }
        EntityEquipmentSlot slot = event.getSlot();
        if (ModernEnchantments.hasComponent("attributes") || has(entity, "slot:" + slot.getName())) {
            Map<UUID, IAttributeInstance> want = new HashMap<UUID, IAttributeInstance>();
            Map<UUID, AttributeModifier> mods = new HashMap<UUID, AttributeModifier>();
            EnchantmentEffects.forEach(event.getTo(), slot, "attributes", (e, level, stack, s, fx) -> {
                for (JsonElement a : EnchantmentDef.list(fx)) {
                    attribute(entity, e, a, level, slot, want, mods);
                }
            });
            sync(entity, "slot:" + slot.getName(), want, mods);
        }
        if (ModernEnchantments.hasComponent("location_changed")) {
            locationChanged(entity, true);
        }
    }

    @SubscribeEvent
    public void onTick(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase entity = event.getEntityLiving();
        if (entity.world.isRemote) {
            return;
        }
        if (ModernEnchantments.hasComponent("tick")) {
            EnchantmentEffects.forEach(entity, "tick", (e, level, stack, slot, fx) ->
                    EnchantmentEffects.entityEffects(fx, context(entity, level, stack, slot, entity).self(entity)));
        }
        if (ModernEnchantments.hasComponent("location_changed")) {
            BlockPos now = new BlockPos(entity);
            BlockPos was;
            synchronized (LAST_POS) {
                was = LAST_POS.put(entity, now);
            }
            if (!now.equals(was)) {
                locationChanged(entity, true);
            }
        }
    }

    /** {@code location_changed}: entity effects run; attribute effects stay while their requirements hold. */
    private static void locationChanged(EntityLivingBase entity, boolean moved) {
        Map<UUID, IAttributeInstance> want = new HashMap<UUID, IAttributeInstance>();
        Map<UUID, AttributeModifier> mods = new HashMap<UUID, AttributeModifier>();
        EnchantmentEffects.forEach(entity, "location_changed", (e, level, stack, slot, fx) -> {
            for (JsonElement entry : EnchantmentDef.list(fx)) {
                if (!entry.isJsonObject()) {
                    continue;
                }
                JsonObject o = entry.getAsJsonObject();
                EffectContext ctx = context(entity, level, stack, slot, entity).self(entity);
                if (!EffectConditions.test(o.get("requirements"), ctx)) {
                    continue;
                }
                JsonElement effect = o.get("effect");
                collectAttributes(entity, e, effect, level, slot, want, mods);
                if (moved) {
                    EnchantmentEffects.run(effect, ctx, entity, entity.getPositionVector());
                }
            }
        });
        sync(entity, "location", want, mods);
    }

    private static void collectAttributes(EntityLivingBase entity, Enchantment e, @Nullable JsonElement effect, int level,
                                          @Nullable EntityEquipmentSlot slot, Map<UUID, IAttributeInstance> want, Map<UUID, AttributeModifier> mods) {
        if (effect == null || !effect.isJsonObject()) {
            return;
        }
        JsonObject o = effect.getAsJsonObject();
        String type = ModernLoot.name(ModernLoot.string(o, "type", ""));
        if ("attribute".equals(type)) {
            attribute(entity, e, o, level, slot, want, mods);
        } else if ("all_of".equals(type)) {
            for (JsonElement x : EnchantmentDef.list(o.get("effects"))) {
                collectAttributes(entity, e, x, level, slot, want, mods);
            }
        }
    }

    /** One attribute effect ({@code id}, {@code attribute}, {@code amount}, {@code operation}) in a slot. */
    private static void attribute(EntityLivingBase entity, Enchantment e, JsonElement a, int level, @Nullable EntityEquipmentSlot slot,
                                  Map<UUID, IAttributeInstance> want, Map<UUID, AttributeModifier> mods) {
        if (!a.isJsonObject()) {
            return;
        }
        JsonObject o = a.getAsJsonObject();
        String name = CoreAttributes.legacyName(ModernLoot.string(o, "attribute", ""));
        IAttributeInstance inst = name.isEmpty() ? null : entity.getAttributeMap().getAttributeInstanceByName(name);
        if (inst == null) {
            if (!name.isEmpty() && !"generic.attackDamage".equals(name)) {
                EnchantmentEffects.once("attribute " + ModernLoot.string(o, "attribute", "") + " on " + entity.getClass().getSimpleName());
            }
            return;
        }
        String id = ModernLoot.string(o, "id", String.valueOf(e.getRegistryName()));
        String key = id + "/" + (slot == null ? "any" : slot.getName());
        UUID uuid = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
        double amount = LevelBased.value(o.get("amount"), level, 0.0F);
        int op;
        switch (ModernLoot.string(o, "operation", "add_value").toLowerCase(Locale.ROOT)) {
            case "add_multiplied_base":
                op = 1;
                break;
            case "add_multiplied_total":
                op = 2;
                break;
            default:
                op = 0;
        }
        AttributeModifier mod = new AttributeModifier(uuid, key, amount, op).setSaved(false);
        want.put(uuid, inst);
        mods.put(uuid, mod);
    }

    private static boolean has(EntityLivingBase entity, String group) {
        synchronized (APPLIED) {
            Map<String, Map<UUID, IAttributeInstance>> m = APPLIED.get(entity);
            return m != null && m.containsKey(group);
        }
    }

    /** Leaves exactly the wanted modifiers of a group on the entity. */
    private static void sync(EntityLivingBase entity, String group, Map<UUID, IAttributeInstance> want, Map<UUID, AttributeModifier> mods) {
        synchronized (APPLIED) {
            Map<String, Map<UUID, IAttributeInstance>> byGroup = APPLIED.get(entity);
            Map<UUID, IAttributeInstance> had = byGroup == null ? null : byGroup.get(group);
            if (had != null) {
                for (Iterator<Map.Entry<UUID, IAttributeInstance>> it = had.entrySet().iterator(); it.hasNext(); ) {
                    Map.Entry<UUID, IAttributeInstance> h = it.next();
                    AttributeModifier now = mods.get(h.getKey());
                    AttributeModifier on = h.getValue().getModifier(h.getKey());
                    if (now == null || on == null || on.getAmount() != now.getAmount() || on.getOperation() != now.getOperation()) {
                        h.getValue().removeModifier(h.getKey());
                        it.remove();
                    }
                }
            }
            for (Map.Entry<UUID, IAttributeInstance> w : want.entrySet()) {
                if (w.getValue().getModifier(w.getKey()) == null) {
                    w.getValue().applyModifier(mods.get(w.getKey()));
                }
            }
            if (want.isEmpty()) {
                if (byGroup != null) {
                    byGroup.remove(group);
                }
                return;
            }
            if (byGroup == null) {
                byGroup = new HashMap<String, Map<UUID, IAttributeInstance>>();
                APPLIED.put(entity, byGroup);
            }
            byGroup.put(group, new HashMap<UUID, IAttributeInstance>(want));
        }
    }

    // ---- projectiles

    /** A projectile shot now remembers its weapon; {@code projectile_spawned} runs on it. */
    @SubscribeEvent
    public void onJoin(EntityJoinWorldEvent event) {
        Entity e = event.getEntity();
        if (event.getWorld().isRemote || !(e instanceof EntityArrow || e instanceof EntityThrowable || e instanceof EntityFireball)) {
            return;
        }
        if (e.getEntityData().getBoolean(SEEN)) {
            return;
        }
        Entity shooter = e instanceof EntityArrow ? ((EntityArrow) e).shootingEntity
                : e instanceof EntityThrowable ? ((EntityThrowable) e).getThrower() : ((EntityFireball) e).shootingEntity;
        if (!(shooter instanceof EntityLivingBase)) {
            return;
        }
        e.getEntityData().setBoolean(SEEN, true);
        EntityLivingBase owner = (EntityLivingBase) shooter;
        ItemStack weapon = owner.isHandActive() && !owner.getActiveItemStack().isEmpty() ? owner.getActiveItemStack()
                : !owner.getHeldItemMainhand().isEmpty() ? owner.getHeldItemMainhand() : owner.getHeldItemOffhand();
        if (weapon.isEmpty() || !weapon.isItemEnchanted()) {
            return;
        }
        ItemStack copy = weapon.copy();
        synchronized (WEAPONS) {
            WEAPONS.put(e, copy);
        }
        EnchantmentEffects.forEach(copy, null, "projectile_spawned", (en, level, stack, slot, fx) ->
                EnchantmentEffects.entityEffects(fx, context(owner, level, weapon, null, owner).self(e)));
    }

    /** {@code hit_block}: a projectile with an enchanted weapon hits a block. */
    @SubscribeEvent
    public void onImpact(ProjectileImpactEvent event) {
        Entity projectile = event.getEntity();
        RayTraceResult hit = event.getRayTraceResult();
        if (projectile.world.isRemote || hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK
                || !ModernEnchantments.hasComponent("hit_block")) {
            return;
        }
        ItemStack weapon = weapon(projectile);
        Vec3d at = hit.hitVec;
        EntityLivingBase owner = projectile instanceof EntityArrow && ((EntityArrow) projectile).shootingEntity instanceof EntityLivingBase
                ? (EntityLivingBase) ((EntityArrow) projectile).shootingEntity
                : projectile instanceof EntityThrowable ? ((EntityThrowable) projectile).getThrower() : null;
        EnchantmentEffects.forEach(weapon, null, "hit_block", (e, level, stack, slot, fx) ->
                EnchantmentEffects.entityEffects(fx, context(projectile, level, stack, null, owner).self(projectile).at(at)));
    }

    // ---- experience and repair

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onBreak(BlockEvent.BreakEvent event) {
        EntityPlayer player = event.getPlayer();
        if (player == null || player.world.isRemote || !ModernEnchantments.hasComponent("block_experience")) {
            return;
        }
        final float[] xp = {event.getExpToDrop()};
        Vec3d at = new Vec3d(event.getPos()).add(0.5D, 0.5D, 0.5D);
        EnchantmentEffects.forEach(player.getHeldItemMainhand(), EntityEquipmentSlot.MAINHAND, "block_experience", (e, level, stack, slot, fx) ->
                xp[0] = EnchantmentEffects.values(fx, context(player, level, stack, slot, player).self(player).at(at), xp[0]));
        event.setExpToDrop(Math.max(0, Math.round(xp[0])));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onMobXp(LivingExperienceDropEvent event) {
        EntityPlayer player = event.getAttackingPlayer();
        if (player == null || player.world.isRemote || !ModernEnchantments.hasComponent("mob_experience")) {
            return;
        }
        final float[] xp = {event.getDroppedExperience()};
        EnchantmentEffects.forEach(player, "mob_experience", (e, level, stack, slot, fx) -> {
            EffectContext ctx = context(player, level, stack, slot, player).self(event.getEntityLiving());
            ctx.attacker = player;
            ctx.directAttacker = player;
            xp[0] = EnchantmentEffects.values(fx, ctx, xp[0]);
        });
        event.setDroppedExperience(Math.max(0, Math.round(xp[0])));
    }

    /** {@code repair_with_xp}: an experience orb repairs a damaged item first, as Mending does. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onXp(PlayerPickupXpEvent event) {
        EntityPlayer player = event.getEntityPlayer();
        if (player.world.isRemote || !ModernEnchantments.hasComponent("repair_with_xp")) {
            return;
        }
        EntityXPOrb orb = event.getOrb();
        EnchantmentEffects.forEach(player, "repair_with_xp", (e, level, stack, slot, fx) -> {
            if (orb.xpValue <= 0 || !stack.isItemDamaged()) {
                return;
            }
            EffectContext ctx = context(player, level, stack, slot, player).self(player);
            float perXp = EnchantmentEffects.values(fx, ctx, 1.0F);
            if (perXp <= 0.0F) {
                return;
            }
            int repair = Math.min(Math.round(orb.xpValue * perXp), stack.getItemDamage());
            stack.setItemDamage(stack.getItemDamage() - repair);
            orb.xpValue -= Math.max(1, Math.round(repair / perXp));
            orb.xpValue = Math.max(0, orb.xpValue);
        });
    }

    // ---- helpers

    static EffectContext context(Entity where, int level, ItemStack stack, @Nullable EntityEquipmentSlot slot, @Nullable Entity owner) {
        EffectContext ctx = new EffectContext(where.world, level, where.world.rand);
        ctx.item(stack, slot, owner instanceof EntityLivingBase ? (EntityLivingBase) owner : null);
        return ctx;
    }
}
