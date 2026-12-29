package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.structure.DataPacks;

import com.exiledradio.backportcore.structure.WorldFiles;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonObject;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.EntityDamageSourceIndirect;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Today's damage types ({@code data/<ns>/damage_type/}, 1.19.4+) over 1.12.2's {@link DamageSource}.
 *
 * <p>1.12.2 names a source by a string ({@code inFire}, {@code mob}); today's game by a registry id
 * ({@code minecraft:in_fire}, {@code minecraft:mob_attack}). {@link #of(DamageSource)} gives a source's id: 1.12.2's
 * own are mapped here, and a backport maps its own with {@link #map} ({@code "sonic_boom"} to
 * {@code minecraft:sonic_boom}). Core ships 26.3's files and tags as the base layer.
 *
 * <p>A data pack's damage type file or {@code tags/damage_type/} file changes what 1.12.2 can change:
 * <ul>
 *   <li>{@code exhaustion}: the hunger a player loses from a hit of that type;</li>
 *   <li>the tags 1.12.2 has a flag for: {@code bypasses_armor}, {@code bypasses_invulnerability},
 *       {@code bypasses_effects}, {@code is_fire}, {@code is_projectile}, {@code is_explosion} and
 *       {@code witch_resistant_to}, for the types a pack put in or took out of them;</li>
 *   <li>predicates' {@code tags} tests read every damage type tag.</li>
 * </ul>
 * {@code message_id}, {@code scaling}, {@code effects} and {@code death_message_type} stay 1.12.2's for its own
 * sources; {@link #source} makes a source of any type (commands, loot) with its {@code message_id}.
 * Without packs nothing changes.
 *
 * @since 1.9.0
 */
public final class DamageTypes {

    /** One damage type, as its file has it. */
    public static final class DamageType {
        public final String messageId;
        public final float exhaustion;
        /** {@code never}, {@code always} or {@code when_caused_by_living_non_player}. */
        public final String scaling;
        /** {@code hurt}, {@code thorns}, {@code drowning}, {@code burning}, {@code poking}, {@code freezing}. */
        public final String effects;
        /** {@code default}, {@code fall_variants}, {@code intentional_game_design}. */
        public final String deathMessageType;

        public DamageType(String messageId, float exhaustion, String scaling, String effects, String deathMessageType) {
            this.messageId = messageId;
            this.exhaustion = exhaustion;
            this.scaling = scaling;
            this.effects = effects;
            this.deathMessageType = deathMessageType;
        }

        static DamageType read(JsonObject o) {
            return new DamageType(o.get("message_id").getAsString(), o.get("exhaustion").getAsFloat(),
                    o.get("scaling").getAsString(), o.has("effects") ? o.get("effects").getAsString() : "hurt",
                    o.has("death_message_type") ? o.get("death_message_type").getAsString() : "default");
        }
    }

    public static final DataRegistry<DamageType> REGISTRY = new DataRegistry<DamageType>("damage_type", true,
            DamageTypes::read, "damage_type");

    /** 1.12.2's {@code damageType} string to today's id. */
    private static final Map<String, String> LEGACY = new HashMap<String, String>();

    /** The tags 1.12.2 has a flag for, and the flag's field. */
    private static final Map<String, String> FLAG_FIELDS = new LinkedHashMap<String, String>();

    /** For each flag tag a pack changed: the types it holds now. Null entries: no pack changed it. */
    private static volatile Map<String, Set<String>> packFlags = new HashMap<String, Set<String>>();

    static {
        String[] pairs = {
                "inFire", "in_fire", "lightningBolt", "lightning_bolt", "onFire", "on_fire", "lava", "lava",
                "hotFloor", "hot_floor", "inWall", "in_wall", "cramming", "cramming", "drown", "drown",
                "starve", "starve", "cactus", "cactus", "fall", "fall", "flyIntoWall", "fly_into_wall",
                "outOfWorld", "out_of_world", "generic", "generic", "magic", "magic", "indirectMagic", "indirect_magic",
                "wither", "wither", "anvil", "falling_anvil", "fallingBlock", "falling_block",
                "dragonBreath", "dragon_breath", "fireworks", "fireworks", "mob", "mob_attack",
                "player", "player_attack", "arrow", "arrow", "thrown", "thrown", "thorns", "thorns",
                "explosion", "explosion", "explosion.player", "player_explosion", "fireball", "fireball",
                "witherSkull", "wither_skull", "trident", "trident", "sting", "sting", "sweetBerryBush", "sweet_berry_bush",
                "freeze", "freeze", "stalagmite", "stalagmite", "fallingStalactite", "falling_stalactite",
                "sonic_boom", "sonic_boom", "sonicBoom", "sonic_boom", "dryout", "dry_out", "badRespawnPoint",
                "bad_respawn_point", "genericKill", "generic_kill", "outsideBorder", "outside_border",
                "mace_smash", "mace_smash", "windCharge", "wind_charge", "campfire", "campfire"};
        for (int i = 0; i < pairs.length; i += 2) {
            LEGACY.put(pairs[i], "minecraft:" + pairs[i + 1]);
        }
        FLAG_FIELDS.put("minecraft:bypasses_armor", "field_76374_o");
        FLAG_FIELDS.put("minecraft:bypasses_invulnerability", "field_76385_p");
        FLAG_FIELDS.put("minecraft:bypasses_effects", "field_151520_r");
        FLAG_FIELDS.put("minecraft:is_fire", "field_76383_r");
        FLAG_FIELDS.put("minecraft:is_projectile", "field_76382_s");
        FLAG_FIELDS.put("minecraft:is_explosion", "field_76378_k");
        FLAG_FIELDS.put("minecraft:witch_resistant_to", "field_82730_x");
        DataRegistries.afterLoad(DamageTypes::applied);
    }

    private DamageTypes() {
    }

    static void init() {
    }

    private static DamageType read(ResourceLocation id, JsonObject json, @Nullable PackFormat format,
                                   @Nullable DamageType existing, DataRegistry.Notes notes) {
        if (!json.has("message_id") || !json.has("exhaustion") || !json.has("scaling")) {
            notes.skip("needs message_id, exhaustion and scaling");
            return null;
        }
        DamageType t = DamageType.read(json);
        if (format != null && !"hurt".equals(t.effects)) {
            notes.note("effects " + t.effects + " plays 1.12.2's hurt sound");
        }
        return t;
    }

    // ---- mapping

    /**
     * A backport's own source: its 1.12.2 {@code damageType} string is today's id. Call in pre-init or init.
     *
     * @param legacy  the source's {@link DamageSource#getDamageType()}
     * @param modernId {@code minecraft:sonic_boom}
     */
    public static synchronized void map(String legacy, String modernId) {
        LEGACY.put(legacy, DataRegistry.normalize(modernId));
    }

    /** @return the source's damage type id ({@code minecraft:mob_attack}); an unmapped source is {@code <ns>:<its name>} */
    public static String of(DamageSource source) {
        String type = source.getDamageType();
        if ("mob".equals(type) && source instanceof EntityDamageSourceIndirect) {
            return "minecraft:mob_projectile";
        }
        if ("fireball".equals(type) && source.getTrueSource() == null) {
            return "minecraft:unattributed_fireball";
        }
        if ("magic".equals(type) && source instanceof EntityDamageSourceIndirect) {
            return "minecraft:indirect_magic";
        }
        String id;
        synchronized (DamageTypes.class) {
            id = LEGACY.get(type);
        }
        if (id != null) {
            return id;
        }
        return DataRegistry.normalize(type.toLowerCase(Locale.ROOT));
    }

    /** @return the type a source is, or null when no file or code names it */
    @Nullable
    public static DamageType typeOf(DamageSource source) {
        return REGISTRY.get(of(source));
    }

    /** @return whether a damage type tag ({@code minecraft:is_fire}) has this source's type */
    public static boolean is(DamageSource source, String tag) {
        return RegistryTags.contains("damage_type", tag, of(source), true);
    }

    /**
     * @return a source of this type, for commands and loot: named by its {@code message_id}, with the flags of the
     * tags that hold it; null for an unknown type
     */
    @Nullable
    public static DamageSource source(String id, @Nullable Entity attacker) {
        String key = DataRegistry.normalize(id);
        DamageType t = REGISTRY.get(key);
        if (t == null) {
            return null;
        }
        DamageSource s = attacker == null ? new DamageSource(t.messageId)
                : new EntityDamageSource(t.messageId, attacker);
        for (Map.Entry<String, String> f : FLAG_FIELDS.entrySet()) {
            if (RegistryTags.contains("damage_type", f.getKey(), key, true)) {
                set(s, f.getValue(), true);
            }
        }
        ObfuscationReflectionHelper.setPrivateValue(DamageSource.class, s, t.exhaustion, "field_76384_q");
        synchronized (DamageTypes.class) {
            if (!LEGACY.containsKey(t.messageId)) {
                LEGACY.put(t.messageId, key);
            }
        }
        return s;
    }

    // ---- applying packs

    /** After a load: which flag tags a pack changed, and the types each holds. */
    private static void applied() {
        Map<String, Set<String>> flags = new HashMap<String, Set<String>>();
        for (String tag : FLAG_FIELDS.keySet()) {
            if (packTouched(tag)) {
                flags.put(tag, RegistryTags.members("damage_type", tag, true));
            }
        }
        packFlags = flags;
        listen();
    }

    /** @return true when a data pack (not a jar) has a file of this damage type tag */
    private static boolean packTouched(String tag) {
        ResourceLocation rl = ResourceIds.of(tag);
        String path = "data/" + rl.getNamespace() + "/tags/damage_type/" + rl.getPath() + ".json";
        for (DataPacks.Sourced c : DataPacks.jsonAllSourced(path)) {
            if (c.format != null) {
                return true;
            }
        }
        return WorldFiles.dataSourced("tags/damage_type", rl, ".json") != null;
    }

    private static boolean listening;

    private static synchronized void listen() {
        if (!listening && (!packFlags.isEmpty() || !REGISTRY.packIds().isEmpty())) {
            listening = true;
            MinecraftForge.EVENT_BUS.register(new Events());
        }
    }

    private static void set(DamageSource s, String field, boolean value) {
        try {
            ObfuscationReflectionHelper.setPrivateValue(DamageSource.class, s, value, field);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.debug("Could not set {} on damage source {}: {}", field, s.getDamageType(), e.toString());
        }
    }

    private static boolean get(DamageSource s, String field) {
        Boolean b = ObfuscationReflectionHelper.getPrivateValue(DamageSource.class, s, field);
        return b != null && b;
    }

    /** The flags of a source whose type's tags a pack changed: set as the tags now say, before the hit counts. */
    static void applyFlags(DamageSource source) {
        Map<String, Set<String>> flags = packFlags;
        if (flags.isEmpty()) {
            return;
        }
        String id = of(source);
        for (Map.Entry<String, Set<String>> e : flags.entrySet()) {
            String field = FLAG_FIELDS.get(e.getKey());
            boolean want = e.getValue().contains(id);
            if (get(source, field) != want) {
                set(source, field, want);
            }
        }
    }

    public static final class Events {

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void attack(LivingAttackEvent event) {
            applyFlags(event.getSource());
        }

        /**
         * A player's hunger from a hit: 1.12.2 adds the source's own exhaustion after this event; a pack's type
         * adds the difference.
         */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void damage(LivingDamageEvent event) {
            if (!(event.getEntityLiving() instanceof EntityPlayer) || event.getAmount() <= 0.0F) {
                return;
            }
            String id = of(event.getSource());
            if (!REGISTRY.fromPack(id)) {
                return;
            }
            DamageType t = REGISTRY.get(id);
            if (t != null) {
                float delta = t.exhaustion - event.getSource().getHungerDamage();
                if (delta != 0.0F) {
                    ((EntityPlayer) event.getEntityLiving()).getFoodStats().addExhaustion(delta);
                }
            }
        }
    }

    /** @return every mapping of 1.12.2's and the backports' source names, for dumps */
    public static synchronized List<String> mappings() {
        List<String> out = new ArrayList<String>();
        for (Map.Entry<String, String> e : LEGACY.entrySet()) {
            out.add(e.getKey() + " = " + e.getValue());
        }
        Collections.sort(out);
        return out;
    }
}
