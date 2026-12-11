package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.datapack.PackFormat;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * What an enchantment effect is about, as 1.21's enchantment loot contexts have it: the enchantment's level, the
 * entity it is about ({@code this}), the attacker, the direct attacker and the damage of an attack, where it happens,
 * the enchanted item and its slot. Built by {@link EnchantmentEvents} and the hooks for each effect component.
 *
 * @since 1.9.0
 */
public final class EffectContext {

    /** The world; null where 1.12.2 gives no entity (a protection or item damage hook with nobody around). */
    @Nullable
    public final World world;
    public final int level;
    public final Random random;
    /** The entity the effect is about ({@code this}): the wearer, the victim, or a projectile. */
    @Nullable
    public Entity self;
    @Nullable
    public Entity attacker;
    @Nullable
    public Entity directAttacker;
    @Nullable
    public DamageSource damage;
    /** Where it happens (the entity's position unless set). */
    @Nullable
    public Vec3d origin;
    /** The enchanted item, and the slot it is in (null for a projectile's weapon or a block's tool). */
    public ItemStack item = ItemStack.EMPTY;
    @Nullable
    public EntityEquipmentSlot slot;
    /** The entity holding the enchanted item (the owner of a projectile's weapon). */
    @Nullable
    public EntityLivingBase owner;
    /** {@code enchantment_active_check}: true unless the effect is being switched off (location_changed). */
    public boolean active = true;
    /** The pack's format, for ids in conditions. */
    @Nullable
    public PackFormat format;

    public EffectContext(@Nullable World world, int level, Random random) {
        this.world = world;
        this.level = level;
        this.random = random;
    }

    public EffectContext self(@Nullable Entity e) {
        this.self = e;
        return this;
    }

    public EffectContext damage(@Nullable DamageSource source) {
        this.damage = source;
        if (source != null) {
            this.attacker = source.getTrueSource();
            this.directAttacker = source.getImmediateSource();
        }
        return this;
    }

    public EffectContext item(ItemStack stack, @Nullable EntityEquipmentSlot slot, @Nullable EntityLivingBase owner) {
        this.item = stack == null ? ItemStack.EMPTY : stack;
        this.slot = slot;
        this.owner = owner;
        return this;
    }

    public EffectContext at(@Nullable Vec3d pos) {
        this.origin = pos;
        return this;
    }

    /** @return the origin, else {@code this} entity's position; null with neither */
    @Nullable
    public Vec3d origin() {
        return this.origin != null ? this.origin : this.self != null ? this.self.getPositionVector() : null;
    }

    /** An entity of a condition or an effect target: {@code this}, {@code attacker}, {@code direct_attacker}, ... */
    @Nullable
    public Entity entity(String which) {
        switch (which) {
            case "attacker":
            case "killer":
            case "attacking_player":
            case "killer_player":
                return this.attacker;
            case "direct_attacker":
            case "direct_killer":
            case "damaging_entity":
                return this.directAttacker;
            default:
                return this.self;
        }
    }

    /** The same context about another entity, for an effect that targets it. */
    public EffectContext copy() {
        EffectContext c = new EffectContext(this.world, this.level, this.random);
        c.self = this.self;
        c.attacker = this.attacker;
        c.directAttacker = this.directAttacker;
        c.damage = this.damage;
        c.origin = this.origin;
        c.item = this.item;
        c.slot = this.slot;
        c.owner = this.owner;
        c.active = this.active;
        c.format = this.format;
        return c;
    }
}
