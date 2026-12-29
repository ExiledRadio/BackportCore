package com.exiledradio.backportcore.attribute;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AbstractAttributeMap;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Today's entity attributes on 1.12.2 (1.20.5 to 1.21.2), as real {@link IAttribute}s under today's {@code minecraft:}
 * ids, with today's defaults and ranges (minecraft.wiki's "Attribute"). Every living entity has the generic ones and
 * every player the player ones, from the moment it is built ({@code EntityConstructing}), so modifiers on items,
 * potions, NBT ({@code Attributes}) and {@code /attribute} all reach them like 1.12.2's own.
 *
 * <p>At its default an attribute changes nothing: each hook gives 1.12.2's own number back. Most of them are read
 * where today's game reads them (patches PA1-PA10 in {@code docs/PATCHES.md}, Forge events for the rest).
 */
public final class CoreAttributes {

    // -- every living entity --------------------------------------------------------------------------------------

    /** Resizes the box, the eyes and the drawn model; synced to clients. 1.20.5. */
    public static final IAttribute SCALE = ranged("minecraft:scale", 1.0D, 0.0625D, 16.0D, true);
    /** How high the entity steps up without jumping (1.12.2's {@code stepHeight}). 1.20.5. */
    public static final IAttribute STEP_HEIGHT = ranged("minecraft:step_height", 0.6D, 0.0D, 10.0D, true);
    /** Downward pull per tick, blocks per tick squared; water and lava pull a quarter of it. 1.20.5. */
    public static final IAttribute GRAVITY = ranged("minecraft:gravity", 0.08D, -1.0D, 1.0D, true);
    /** The upward speed of a jump. On horses it is their own jump strength ({@code horse.jumpStrength}). 1.20.5. */
    public static final IAttribute JUMP_STRENGTH = ranged("minecraft:jump_strength", 0.42D, 0.0D, 32.0D, true);
    /** Fall distance taken without damage. 1.20.5. */
    public static final IAttribute SAFE_FALL_DISTANCE = ranged("minecraft:safe_fall_distance", 3.0D, -1024.0D, 1024.0D, false);
    /** Multiplies fall damage. 1.20.5. */
    public static final IAttribute FALL_DAMAGE_MULTIPLIER = ranged("minecraft:fall_damage_multiplier", 1.0D, 0.0D, 100.0D, false);
    /** Multiplies how long the entity stays on fire once lit. 1.21. */
    public static final IAttribute BURNING_TIME = ranged("minecraft:burning_time", 1.0D, 0.0D, 1024.0D, false);
    /** How much of soul sand's slowdown is ignored, 0 to 1. 1.21. */
    public static final IAttribute MOVEMENT_EFFICIENCY = ranged("minecraft:movement_efficiency", 0.0D, 0.0D, 1.0D, true);
    /** How much of water's drag is ignored, 0 to 1 (Depth Strider III is 1). 1.21. */
    public static final IAttribute WATER_MOVEMENT_EFFICIENCY = ranged("minecraft:water_movement_efficiency", 0.0D, 0.0D, 1.0D, true);
    /** Air lasts longer: a tick under water uses air with chance 1 / (1 + bonus) (Respiration adds its level). 1.21. */
    public static final IAttribute OXYGEN_BONUS = ranged("minecraft:oxygen_bonus", 0.0D, 0.0D, 1024.0D, false);

    // -- players --------------------------------------------------------------------------------------------------

    /** How far a player reaches blocks; creative adds 0.5. Server-checked. 1.20.5. */
    public static final IAttribute BLOCK_INTERACTION_RANGE = ranged("minecraft:block_interaction_range", 4.5D, 0.0D, 64.0D, true);
    /** How far a player reaches entities; creative adds 2. Server-checked. 1.20.5. */
    public static final IAttribute ENTITY_INTERACTION_RANGE = ranged("minecraft:entity_interaction_range", 3.0D, 0.0D, 64.0D, true);
    /** Movement while sneaking or crawling, as a share of walking. 1.21. */
    public static final IAttribute SNEAKING_SPEED = ranged("minecraft:sneaking_speed", 0.3D, 0.0D, 1.0D, true);
    /** Added to a tool's mining speed when it is the right tool (Efficiency gives level squared plus one). 1.21. */
    public static final IAttribute MINING_EFFICIENCY = ranged("minecraft:mining_efficiency", 0.0D, 0.0D, 1024.0D, true);
    /** Mining speed with the eyes under water (Aqua Affinity makes it 1). 1.21. */
    public static final IAttribute SUBMERGED_MINING_SPEED = ranged("minecraft:submerged_mining_speed", 0.2D, 0.0D, 20.0D, true);
    /** Multiplies mining speed. 1.20.5. */
    public static final IAttribute BLOCK_BREAK_SPEED = ranged("minecraft:block_break_speed", 1.0D, 0.0D, 1024.0D, true);

    /** Every living entity's attributes, in registration order. */
    public static final List<IAttribute> LIVING = Collections.unmodifiableList(Arrays.asList(SCALE, STEP_HEIGHT,
            GRAVITY, JUMP_STRENGTH, SAFE_FALL_DISTANCE, FALL_DAMAGE_MULTIPLIER, BURNING_TIME, MOVEMENT_EFFICIENCY,
            WATER_MOVEMENT_EFFICIENCY, OXYGEN_BONUS));

    /** Players' own, on top of {@link #LIVING}. */
    public static final List<IAttribute> PLAYER = Collections.unmodifiableList(Arrays.asList(
            BLOCK_INTERACTION_RANGE, ENTITY_INTERACTION_RANGE, SNEAKING_SPEED, MINING_EFFICIENCY,
            SUBMERGED_MINING_SPEED, BLOCK_BREAK_SPEED));

    /** Today's id (path only) to 1.12.2's own attribute names, for {@code /attribute} and {@link #byName}. */
    private static final Map<String, String> VANILLA_NAMES = new LinkedHashMap<String, String>();

    static {
        VANILLA_NAMES.put("max_health", SharedMonsterAttributes.MAX_HEALTH.getName());
        VANILLA_NAMES.put("follow_range", SharedMonsterAttributes.FOLLOW_RANGE.getName());
        VANILLA_NAMES.put("knockback_resistance", SharedMonsterAttributes.KNOCKBACK_RESISTANCE.getName());
        VANILLA_NAMES.put("movement_speed", SharedMonsterAttributes.MOVEMENT_SPEED.getName());
        VANILLA_NAMES.put("flying_speed", SharedMonsterAttributes.FLYING_SPEED.getName());
        VANILLA_NAMES.put("attack_damage", SharedMonsterAttributes.ATTACK_DAMAGE.getName());
        VANILLA_NAMES.put("attack_speed", SharedMonsterAttributes.ATTACK_SPEED.getName());
        VANILLA_NAMES.put("armor", SharedMonsterAttributes.ARMOR.getName());
        VANILLA_NAMES.put("armor_toughness", SharedMonsterAttributes.ARMOR_TOUGHNESS.getName());
        VANILLA_NAMES.put("luck", SharedMonsterAttributes.LUCK.getName());
        VANILLA_NAMES.put("spawn_reinforcements", "zombie.spawnReinforcements");
    }

    private static boolean registered;

    private CoreAttributes() {
    }

    private static IAttribute ranged(String name, double def, double min, double max, boolean watch) {
        return new RangedAttribute(null, name, def, min, max).setShouldWatch(watch);
    }

    /** Pre-init, from Backport Core itself: puts the attributes on every living entity built from now on. */
    public static void preInit() {
        if (registered) {
            return;
        }
        registered = true;
        MinecraftForge.EVENT_BUS.register(new AttributeEvents());
    }

    /** Adds the attributes to one entity's map (from {@code EntityConstructing}); safe to call twice. */
    static void addTo(EntityLivingBase entity) {
        AbstractAttributeMap map = entity.getAttributeMap();
        for (IAttribute a : LIVING) {
            if (a == JUMP_STRENGTH && entity instanceof AbstractHorse) {
                continue; // horses keep their own (horse.jumpStrength), which instance() hands out under this id
            }
            if (map.getAttributeInstance(a) == null) {
                map.registerAttribute(a);
            }
        }
        if (entity instanceof AbstractHorse) {
            // 1.12.2's horses already take falls like today's (half damage, from 6 blocks) and step a block when
            // ridden: their bases say so, and AttributeHooks measures each change from these.
            map.getAttributeInstance(SAFE_FALL_DISTANCE).setBaseValue(6.0D);
            map.getAttributeInstance(FALL_DAMAGE_MULTIPLIER).setBaseValue(0.5D);
            map.getAttributeInstance(STEP_HEIGHT).setBaseValue(1.0D);
        }
        if (entity instanceof EntityPlayer) {
            for (IAttribute a : PLAYER) {
                if (map.getAttributeInstance(a) == null) {
                    map.registerAttribute(a);
                }
            }
        }
    }

    /**
     * The entity's instance of an attribute, today's way: {@link #JUMP_STRENGTH} on a horse is the horse's own jump
     * strength. Null when the entity does not have it (a player attribute on a mob).
     */
    @Nullable
    public static IAttributeInstance instance(EntityLivingBase entity, IAttribute attribute) {
        if (attribute == JUMP_STRENGTH && entity instanceof AbstractHorse) {
            return entity.getAttributeMap().getAttributeInstanceByName("horse.jumpStrength");
        }
        return entity.getAttributeMap().getAttributeInstance(attribute);
    }

    /** @return the attribute's value on this entity, or its default when the entity does not have it */
    public static double value(EntityLivingBase entity, IAttribute attribute) {
        IAttributeInstance i = instance(entity, attribute);
        return i == null ? attribute.getDefaultValue() : i.getAttributeValue();
    }

    /** @return the entity's {@link #SCALE} as its box and model use it now (1 before its first tick at a new scale) */
    public static float scale(Entity entity) {
        return AttributeHooks.appliedScale(entity);
    }

    /** Resizes the entity to its {@link #SCALE} now instead of on its next tick (both sides; the box stays centered). */
    public static void refreshSize(EntityLivingBase entity) {
        AttributeHooks.refreshScale(entity);
    }

    /** @return the sneaking speed of this player (0.3 when it has none) */
    public static float sneakingSpeed(EntityPlayer player) {
        return (float) value(player, SNEAKING_SPEED);
    }

    /**
     * Finds an attribute an entity has by any of its names: today's id ({@code minecraft:scale}, {@code scale},
     * {@code minecraft:max_health}, {@code jump_strength} on a horse) or 1.12.2's ({@code generic.maxHealth}).
     */
    @Nullable
    public static IAttributeInstance byName(EntityLivingBase entity, String name) {
        AbstractAttributeMap map = entity.getAttributeMap();
        IAttributeInstance i = map.getAttributeInstanceByName(name);
        if (i != null) {
            return i;
        }
        String path = name.toLowerCase(Locale.ROOT);
        if (path.startsWith("minecraft:")) {
            path = path.substring("minecraft:".length());
        }
        for (String prefix : new String[] {"generic.", "player.", "zombie.", "horse."}) {
            if (path.startsWith(prefix)) {
                path = path.substring(prefix.length());
            }
        }
        if ("jump_strength".equals(path)) {
            return instance(entity, JUMP_STRENGTH);
        }
        i = map.getAttributeInstanceByName("minecraft:" + path);
        if (i != null) {
            return i;
        }
        String vanilla = VANILLA_NAMES.get(path);
        return vanilla == null ? null : map.getAttributeInstanceByName(vanilla);
    }

    /**
     * @return the name 1.12.2 saves an attribute under for today's id ({@code generic.attackDamage} for
     *         {@code minecraft:attack_damage} or 1.16's {@code generic.attack_damage}); Core's own keep theirs. Since 1.9.0.
     */
    public static String legacyName(String id) {
        String path = id.toLowerCase(Locale.ROOT);
        if (path.startsWith("minecraft:")) {
            path = path.substring("minecraft:".length());
        }
        for (String prefix : new String[] {"generic.", "player.", "zombie.", "horse."}) {
            if (path.startsWith(prefix)) {
                path = path.substring(prefix.length());
            }
        }
        if (path.isEmpty()) {
            return "";
        }
        if ("jump_strength".equals(path)) {
            return JUMP_STRENGTH.getName();
        }
        String vanilla = VANILLA_NAMES.get(path);
        return vanilla != null ? vanilla : "minecraft:" + path;
    }

    /**
     * @return whether a saved attribute's name is today's ({@code minecraft:max_health}) or 1.16's
     *         ({@code generic.max_health}), not one of 1.12.2's or another mod's ({@code generic.maxHealth}). Since 1.9.0.
     */
    public static boolean isModern(String name) {
        if (!name.equals(name.toLowerCase(Locale.ROOT))) {
            return false;
        }
        for (String prefix : new String[] {"minecraft:", "generic.", "player.", "zombie.", "horse."}) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /** @return today's id for an attribute ({@code minecraft:max_health} for 1.12.2's {@code generic.maxHealth}) */
    public static String modernId(IAttribute attribute) {
        String name = attribute.getName();
        if (name.startsWith("minecraft:")) {
            return name;
        }
        if ("horse.jumpStrength".equals(name)) {
            return JUMP_STRENGTH.getName();
        }
        for (Map.Entry<String, String> e : VANILLA_NAMES.entrySet()) {
            if (e.getValue().equals(name)) {
                return "minecraft:" + e.getKey();
            }
        }
        return name;
    }

    /** @return every name {@code /attribute} completes: today's ids for 1.12.2's and these */
    public static List<String> knownIds() {
        List<String> ids = new ArrayList<String>();
        for (String path : VANILLA_NAMES.keySet()) {
            ids.add("minecraft:" + path);
        }
        for (IAttribute a : LIVING) {
            ids.add(a.getName());
        }
        for (IAttribute a : PLAYER) {
            ids.add(a.getName());
        }
        Collections.sort(ids);
        return ids;
    }
}
