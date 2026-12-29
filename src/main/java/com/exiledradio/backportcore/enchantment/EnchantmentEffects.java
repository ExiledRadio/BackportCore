package com.exiledradio.backportcore.enchantment;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.advancement.AllEffects;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1.21's enchantment effects on 1.12.2.
 *
 * <p>Value effects ({@code add}, {@code multiply}, {@code set}, {@code remove_binomial}, {@code all_of}) change a
 * number: damage, protection, item damage, experience, knockback, armor effectiveness, repair. Entity effects
 * ({@code all_of}, {@code apply_mob_effect}, {@code damage_entity}, {@code ignite}, {@code explode},
 * {@code play_sound}, {@code spawn_particles}, {@code summon_entity}, {@code change_item_damage},
 * {@code replace_block}, {@code replace_disk}, {@code run_function}, {@code apply_impulse},
 * {@code apply_exhaustion}) act on an entity and a place; location-based effects add {@code attribute}. An effect
 * type 1.12.2 cannot do is noted once in the log.
 *
 * @since 1.9.0
 */
public final class EnchantmentEffects {

    private static final Random RANDOM = new Random();
    private static final Set<String> REPORTED = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private EnchantmentEffects() {
    }

    // ---- what an entity wears

    /** One enchantment on one equipped item. */
    public interface Visitor {
        void visit(Enchantment e, int level, ItemStack stack, @Nullable EntityEquipmentSlot slot, JsonElement effects);
    }

    /**
     * Calls the visitor for each enchantment of an entity's equipment that has this component, in a slot the
     * enchantment works in.
     */
    public static void forEach(EntityLivingBase entity, String component, Visitor visitor) {
        if (!ModernEnchantments.hasComponent(component)) {
            return;
        }
        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            ItemStack stack = entity.getItemStackFromSlot(slot);
            if (!stack.isEmpty()) {
                forEach(stack, slot, component, visitor);
            }
        }
    }

    /** {@link #forEach(EntityLivingBase, String, Visitor)} for one stack (null slot: a projectile's weapon, any slot). */
    public static void forEach(ItemStack stack, @Nullable EntityEquipmentSlot slot, String component, Visitor visitor) {
        if (stack.isEmpty() || !ModernEnchantments.hasComponent(component)) {
            return;
        }
        NBTTagList list = stack.getEnchantmentTagList();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            Enchantment e = Enchantment.getEnchantmentByID(t.getShort("id"));
            int level = t.getShort("lvl");
            if (e == null || level <= 0) {
                continue;
            }
            JsonElement fx = ModernEnchantments.engine(e, component);
            if (fx == null) {
                continue;
            }
            if (slot != null) {
                EnchantmentDef def = ModernEnchantments.definition(e);
                if (def != null && !def.slots().isEmpty() && !def.slots().contains(slot)) {
                    continue;
                }
            }
            visitor.visit(e, level, stack, slot, fx);
        }
    }

    // ---- value effects

    /** Runs a value component's list: each entry whose requirements hold changes the value. */
    public static float values(@Nullable JsonElement component, EffectContext ctx, float value) {
        for (JsonElement entry : EnchantmentDef.list(component)) {
            if (!entry.isJsonObject()) {
                continue;
            }
            JsonObject o = entry.getAsJsonObject();
            if (o.has("effect")) {
                if (EffectConditions.test(o.get("requirements"), ctx)) {
                    value = apply(o.get("effect"), ctx, value);
                }
            } else {
                value = apply(o, ctx, value);
            }
        }
        return value;
    }

    /** One value effect. */
    static float apply(@Nullable JsonElement effect, EffectContext ctx, float value) {
        if (effect == null || !effect.isJsonObject()) {
            return value;
        }
        JsonObject o = effect.getAsJsonObject();
        String type = ModernLoot.name(ModernLoot.string(o, "type", ""));
        switch (type) {
            case "add":
                return value + LevelBased.value(o.get("value"), ctx.level, 0.0F);
            case "multiply":
                return value * LevelBased.value(o.get("factor"), ctx.level, 1.0F);
            case "set":
                return LevelBased.value(o.get("value"), ctx.level, value);
            case "remove_binomial": {
                float chance = LevelBased.value(o.get("chance"), ctx.level, 0.0F);
                int n = (int) value;
                int removed = 0;
                for (int i = 0; i < n; i++) {
                    if (ctx.random.nextFloat() < chance) {
                        removed++;
                    }
                }
                return value - removed;
            }
            case "all_of":
                for (JsonElement e : EnchantmentDef.list(o.get("effects"))) {
                    value = apply(e, ctx, value);
                }
                return value;
            default:
                once("value effect " + type);
                return value;
        }
    }

    /** {@code damage_protection} of one enchantment at a level, for 1.12.2's protection sum (rounded). */
    static int protection(JsonElement fx, Enchantment e, int level, DamageSource source) {
        EntityLivingBase victim = EnchantmentEvents.currentVictim();
        World world = victim != null ? victim.world : source.getTrueSource() != null ? source.getTrueSource().world : null;
        EffectContext ctx = new EffectContext(world, level, random(world)).self(victim).damage(source);
        return Math.round(values(fx, ctx, 0.0F));
    }

    /** {@code damage} of one enchantment at a level in a melee attack (the attacker and target from P152). */
    static float meleeDamage(JsonElement fx, Enchantment e, int level) {
        Entity[] attack = EnchantmentHooks.attack();
        EntityLivingBase attacker = attack == null ? null : (EntityLivingBase) attack[0];
        Entity target = attack == null ? null : attack[1];
        World world = attacker == null ? null : attacker.world;
        EffectContext ctx = new EffectContext(world, level, random(world)).self(target);
        if (attacker != null) {
            ctx.damage(attacker instanceof EntityPlayer ? DamageSource.causePlayerDamage((EntityPlayer) attacker)
                    : DamageSource.causeMobDamage(attacker));
            ctx.item(attacker.getHeldItemMainhand(), EntityEquipmentSlot.MAINHAND, attacker);
        }
        return values(fx, ctx, 0.0F);
    }

    /** {@code item_damage}: the amount after every enchantment of the stack that has it. */
    static int itemDamage(ItemStack stack, int amount, Random random) {
        final float[] value = {amount};
        forEach(stack, null, "item_damage", new Visitor() {
            @Override
            public void visit(Enchantment e, int level, ItemStack s, @Nullable EntityEquipmentSlot slot, JsonElement fx) {
                EffectContext ctx = new EffectContext(null, level, random).item(s, null, null);
                value[0] = values(fx, ctx, value[0]);
            }
        });
        return Math.max(0, Math.round(value[0]));
    }

    // ---- entity effects

    /**
     * Runs an entity-effect component's list ({@code tick}, {@code hit_block}, {@code projectile_spawned}): each entry
     * whose requirements hold acts on {@code ctx.self} at the context's place.
     */
    public static void entityEffects(@Nullable JsonElement component, EffectContext ctx) {
        for (JsonElement entry : EnchantmentDef.list(component)) {
            if (!entry.isJsonObject()) {
                continue;
            }
            JsonObject o = entry.getAsJsonObject();
            if (EffectConditions.test(o.get("requirements"), ctx)) {
                run(o.get("effect"), ctx, ctx.self, ctx.origin());
            }
        }
    }

    /** One entity effect on a target at a place. */
    public static void run(@Nullable JsonElement effect, EffectContext ctx, @Nullable Entity target, @Nullable Vec3d pos) {
        if (effect == null || !effect.isJsonObject() || ctx.world == null || ctx.world.isRemote) {
            return;
        }
        JsonObject o = effect.getAsJsonObject();
        String type = ModernLoot.name(ModernLoot.string(o, "type", ""));
        Vec3d at = pos != null ? pos : target != null ? target.getPositionVector() : null;
        try {
            switch (type) {
                case "all_of":
                    for (JsonElement e : EnchantmentDef.list(o.get("effects"))) {
                        run(e, ctx, target, pos);
                    }
                    return;
                case "apply_mob_effect":
                    mobEffect(o, ctx, target);
                    return;
                case "damage_entity":
                    if (target != null) {
                        float min = LevelBased.value(o.get("min_damage"), ctx.level, 0.0F);
                        float max = LevelBased.value(o.get("max_damage"), ctx.level, min);
                        float amount = max <= min ? min : min + ctx.random.nextFloat() * (max - min);
                        target.attackEntityFrom(damageSource(ModernLoot.string(o, "damage_type", "minecraft:generic"), ctx), amount);
                    }
                    return;
                case "ignite":
                    if (target != null) {
                        target.setFire(Math.max(0, Math.round(LevelBased.value(o.get("duration"), ctx.level, 0.0F))));
                    }
                    return;
                case "explode":
                    explode(o, ctx, at);
                    return;
                case "play_sound":
                    sound(o, ctx, at);
                    return;
                case "spawn_particles":
                    particles(o, ctx, target, at);
                    return;
                case "summon_entity":
                    summon(o, ctx, at);
                    return;
                case "change_item_damage":
                    if (!ctx.item.isEmpty() && ctx.item.isItemStackDamageable()) {
                        int amount = Math.round(LevelBased.value(o.get("amount"), ctx.level, 0.0F));
                        if (ctx.owner != null) {
                            ctx.item.damageItem(amount, ctx.owner);
                        } else if (ctx.item.attemptDamageItem(amount, ctx.random, null)) {
                            ctx.item.shrink(1);
                        }
                    }
                    return;
                case "replace_block":
                    replaceBlock(o, ctx, at);
                    return;
                case "replace_disk":
                    replaceDisk(o, ctx, at);
                    return;
                case "run_function":
                    FunctionRunner.get().run(ModernLoot.string(o, "function", ""), ctx, target, at);
                    return;
                case "apply_impulse":
                    impulse(o, ctx, target);
                    return;
                case "apply_exhaustion":
                    if (target instanceof EntityPlayer) {
                        ((EntityPlayer) target).addExhaustion(LevelBased.value(o.get("amount"), ctx.level, 0.0F));
                    }
                    return;
                case "attribute":
                    // A location-based effect: EnchantmentEvents adds and removes it.
                    return;
                default:
                    once("entity effect " + type);
            }
        } catch (RuntimeException ex) {
            if (REPORTED.add("error " + type)) {
                BackportCore.LOGGER.warn("Enchantment effect {} failed: {}", type, ex.toString());
            }
        }
    }

    private static void mobEffect(JsonObject o, EffectContext ctx, @Nullable Entity target) {
        if (!(target instanceof EntityLivingBase)) {
            return;
        }
        List<String> ids = ids(o.get("to_apply"));
        if (ids.isEmpty()) {
            return;
        }
        String id = ids.get(ctx.random.nextInt(ids.size()));
        if (id.startsWith("#")) {
            once("mob effect tag " + id);
            return;
        }
        Potion p = AllEffects.effect(new ResourceLocation(ResourceIds.full(id)).getPath());
        if (p == null) {
            p = ForgeRegistries.POTIONS.getValue(new ResourceLocation(id));
        }
        if (p == null) {
            once("mob effect " + id);
            return;
        }
        float minD = LevelBased.value(o.get("min_duration"), ctx.level, 0.0F);
        float maxD = LevelBased.value(o.get("max_duration"), ctx.level, minD);
        float minA = LevelBased.value(o.get("min_amplifier"), ctx.level, 0.0F);
        float maxA = LevelBased.value(o.get("max_amplifier"), ctx.level, minA);
        int duration = Math.round((minD + ctx.random.nextFloat() * Math.max(0.0F, maxD - minD)) * 20.0F);
        int amplifier = Math.max(0, Math.round(minA + ctx.random.nextFloat() * Math.max(0.0F, maxA - minA)));
        ((EntityLivingBase) target).addPotionEffect(new PotionEffect(p, Math.max(1, duration), amplifier));
    }

    private static void explode(JsonObject o, EffectContext ctx, @Nullable Vec3d at) {
        if (at == null) {
            return;
        }
        Vec3d offset = vec(o.get("offset"), Vec3d.ZERO);
        float radius = Math.max(0.0F, LevelBased.value(o.get("radius"), ctx.level, 0.0F));
        String interaction = ModernLoot.name(ModernLoot.string(o, "block_interaction", "none"));
        boolean blocks = !"none".equals(interaction) && !"trigger".equals(interaction)
                && ctx.world.getGameRules().getBoolean("mobGriefing");
        boolean fire = o.has("create_fire") && o.get("create_fire").getAsBoolean();
        Entity source = o.has("attribute_to_user") && o.get("attribute_to_user").getAsBoolean() ? ctx.owner : null;
        ctx.world.newExplosion(source, at.x + offset.x, at.y + offset.y, at.z + offset.z, radius, fire, blocks);
    }

    private static void sound(JsonObject o, EffectContext ctx, @Nullable Vec3d at) {
        if (at == null) {
            return;
        }
        JsonElement s = o.get("sound");
        if (s != null && s.isJsonArray()) {
            JsonArray a = s.getAsJsonArray();
            s = a.size() == 0 ? null : a.get(ctx.random.nextInt(a.size()));
        }
        String id = s == null ? "" : s.isJsonObject() ? ModernLoot.string(s.getAsJsonObject(), "sound_id", "") : s.getAsString();
        SoundEvent event = id.isEmpty() ? null : ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(id));
        if (event == null) {
            once("sound " + id);
            return;
        }
        float volume = LevelBased.number(o.get("volume"), ctx.level, ctx.random, 1.0F);
        float pitch = LevelBased.number(o.get("pitch"), ctx.level, ctx.random, 1.0F);
        ctx.world.playSound(null, at.x, at.y, at.z, event, SoundCategory.NEUTRAL, volume, pitch);
    }

    private static final Map<String, EnumParticleTypes> PARTICLES = new HashMap<String, EnumParticleTypes>();

    static {
        String[][] names = {{"flame", "FLAME"}, {"soul_fire_flame", "FLAME"}, {"smoke", "SMOKE_NORMAL"}, {"large_smoke", "SMOKE_LARGE"},
                {"crit", "CRIT"}, {"enchanted_hit", "CRIT_MAGIC"}, {"heart", "HEART"}, {"explosion", "EXPLOSION_LARGE"},
                {"explosion_emitter", "EXPLOSION_HUGE"}, {"poof", "EXPLOSION_NORMAL"}, {"cloud", "CLOUD"}, {"dust", "REDSTONE"},
                {"note", "NOTE"}, {"portal", "PORTAL"}, {"enchant", "ENCHANTMENT_TABLE"}, {"lava", "LAVA"}, {"bubble", "WATER_BUBBLE"},
                {"splash", "WATER_SPLASH"}, {"rain", "WATER_DROP"}, {"witch", "SPELL_WITCH"}, {"effect", "SPELL"},
                {"instant_effect", "SPELL_INSTANT"}, {"entity_effect", "SPELL_MOB"}, {"angry_villager", "VILLAGER_ANGRY"},
                {"happy_villager", "VILLAGER_HAPPY"}, {"damage_indicator", "DAMAGE_INDICATOR"}, {"sweep_attack", "SWEEP_ATTACK"},
                {"totem_of_undying", "TOTEM"}, {"end_rod", "END_ROD"}, {"dragon_breath", "DRAGON_BREATH"}, {"snowflake", "SNOWBALL"},
                {"item_snowball", "SNOWBALL"}, {"spit", "SPIT"}, {"falling_dust", "FALLING_DUST"}, {"firework", "FIREWORKS_SPARK"},
                {"fishing", "WATER_WAKE"}, {"mycelium", "TOWN_AURA"}, {"dripping_lava", "DRIP_LAVA"}, {"dripping_water", "DRIP_WATER"},
                {"gust", "EXPLOSION_LARGE"}, {"gust_emitter_small", "EXPLOSION_NORMAL"}, {"gust_emitter_large", "EXPLOSION_LARGE"},
                {"small_gust", "EXPLOSION_NORMAL"}, {"sonic_boom", "EXPLOSION_LARGE"}, {"soul", "SPELL_WITCH"}, {"sculk_soul", "SPELL_WITCH"}};
        for (String[] n : names) {
            PARTICLES.put(n[0], EnumParticleTypes.valueOf(n[1]));
        }
    }

    private static void particles(JsonObject o, EffectContext ctx, @Nullable Entity target, @Nullable Vec3d at) {
        if (at == null || !(ctx.world instanceof WorldServer)) {
            return;
        }
        JsonElement p = o.get("particle");
        String id = p == null ? "" : p.isJsonObject() ? ModernLoot.string(p.getAsJsonObject(), "type", "") : p.getAsString();
        EnumParticleTypes type = PARTICLES.get(ModernLoot.name(id));
        if (type == null) {
            once("particle " + id);
            return;
        }
        double x = at.x;
        double y = at.y;
        double z = at.z;
        if (target != null) {
            JsonObject hp = EnchantmentDef.obj(o, "horizontal_position");
            JsonObject vp = EnchantmentDef.obj(o, "vertical_position");
            if ("in_bounding_box".equals(ModernLoot.name(ModernLoot.string(hp, "type", "")))) {
                x += (ctx.random.nextDouble() - 0.5D) * target.width;
                z += (ctx.random.nextDouble() - 0.5D) * target.width;
            }
            if ("in_bounding_box".equals(ModernLoot.name(ModernLoot.string(vp, "type", "")))) {
                y += ctx.random.nextDouble() * target.height;
            }
            x += hp.has("offset") ? hp.get("offset").getAsDouble() : 0.0D;
            y += vp.has("offset") ? vp.get("offset").getAsDouble() : 0.0D;
        }
        float speed = LevelBased.number(o.get("speed"), ctx.level, ctx.random, 0.0F);
        ((WorldServer) ctx.world).spawnParticle(type, x, y, z, 1, 0.0D, 0.0D, 0.0D, speed);
    }

    private static void summon(JsonObject o, EffectContext ctx, @Nullable Vec3d at) {
        if (at == null) {
            return;
        }
        List<String> ids = ids(o.get("entity"));
        if (ids.isEmpty()) {
            return;
        }
        String id = ids.get(ctx.random.nextInt(ids.size()));
        if (id.startsWith("#")) {
            List<EntityEntry> members = new ArrayList<EntityEntry>(Tags.entityType(id.substring(1)).values());
            if (members.isEmpty()) {
                return;
            }
            id = String.valueOf(members.get(ctx.random.nextInt(members.size())).getRegistryName());
        }
        Entity e;
        if ("lightning_bolt".equals(ModernLoot.name(id))) {
            e = new EntityLightningBolt(ctx.world, at.x, at.y, at.z, false);
            ctx.world.addWeatherEffect(e);
            return;
        }
        EntityEntry entry = EntityTypeTag.legacy(id);
        if (entry == null) {
            once("entity " + id);
            return;
        }
        e = entry.newInstance(ctx.world);
        e.setLocationAndAngles(at.x, at.y, at.z, ctx.random.nextFloat() * 360.0F, 0.0F);
        if (e instanceof EntityLiving) {
            ((EntityLiving) e).onInitialSpawn(ctx.world.getDifficultyForLocation(new BlockPos(e)), null);
        }
        ctx.world.spawnEntity(e);
    }

    private static void impulse(JsonObject o, EffectContext ctx, @Nullable Entity target) {
        if (target == null) {
            return;
        }
        Vec3d dir = vec(o.get("direction"), Vec3d.ZERO);
        Vec3d scale = vec(o.get("coordinate_scale"), new Vec3d(1.0D, 1.0D, 1.0D));
        float magnitude = LevelBased.value(o.get("magnitude"), ctx.level, 1.0F);
        Vec3d local = new Vec3d(dir.x * scale.x, dir.y * scale.y, dir.z * scale.z);
        // Local coordinates as commands' ^left ^up ^forward, from the entity's look.
        float rad = (float) (Math.PI / 180.0D);
        float f = MathHelper.cos((target.rotationYaw + 90.0F) * rad);
        float f1 = MathHelper.sin((target.rotationYaw + 90.0F) * rad);
        float f2 = MathHelper.cos(-target.rotationPitch * rad);
        float f3 = MathHelper.sin(-target.rotationPitch * rad);
        float f4 = MathHelper.cos((-target.rotationPitch + 90.0F) * rad);
        float f5 = MathHelper.sin((-target.rotationPitch + 90.0F) * rad);
        Vec3d forward = new Vec3d(f * f2, f3, f1 * f2);
        Vec3d up = new Vec3d(f * f4, f5, f1 * f4);
        Vec3d left = forward.crossProduct(up).scale(-1.0D);
        Vec3d v = forward.scale(local.z).add(up.scale(local.y)).add(left.scale(local.x)).scale(magnitude);
        target.motionX += v.x;
        target.motionY += v.y;
        target.motionZ += v.z;
        target.velocityChanged = true;
    }

    // ---- blocks

    private static void replaceBlock(JsonObject o, EffectContext ctx, @Nullable Vec3d at) {
        if (at == null) {
            return;
        }
        Vec3d off = vec(o.get("offset"), Vec3d.ZERO);
        BlockPos pos = new BlockPos(at).add(off.x, off.y, off.z);
        if (o.has("predicate") && !blockTest(o.get("predicate"), ctx.world, pos)) {
            return;
        }
        IBlockState state = stateProvider(o.get("block_state"), ctx.random);
        if (state != null) {
            ctx.world.setBlockState(pos, state);
        }
    }

    private static void replaceDisk(JsonObject o, EffectContext ctx, @Nullable Vec3d at) {
        if (at == null) {
            return;
        }
        Vec3d off = vec(o.get("offset"), Vec3d.ZERO);
        BlockPos center = new BlockPos(at).add(off.x, off.y, off.z);
        float radius = LevelBased.value(o.get("radius"), ctx.level, 0.0F);
        int height = Math.max(1, Math.round(LevelBased.value(o.get("height"), ctx.level, 1.0F)));
        int r = MathHelper.ceil(radius);
        IBlockState state = stateProvider(o.get("block_state"), ctx.random);
        if (state == null) {
            return;
        }
        for (BlockPos pos : BlockPos.getAllInBoxMutable(center.add(-r, 0, -r), center.add(r, height - 1, r))) {
            double dx = pos.getX() - center.getX();
            double dz = pos.getZ() - center.getZ();
            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }
            BlockPos p = pos.toImmutable();
            if (!o.has("predicate") || blockTest(o.get("predicate"), ctx.world, p)) {
                ctx.world.setBlockState(p, state);
            }
        }
    }

    /** 1.21's block state providers: {@code simple_state_provider} (and a state written in place). */
    @Nullable
    static IBlockState stateProvider(@Nullable JsonElement provider, Random random) {
        if (provider == null || !provider.isJsonObject()) {
            return null;
        }
        JsonObject p = provider.getAsJsonObject();
        JsonObject state = p.has("state") && p.get("state").isJsonObject() ? p.getAsJsonObject("state") : p.has("Name") ? p : null;
        if (state == null) {
            once("block state provider " + ModernLoot.string(p, "type", "?"));
            return null;
        }
        Map<String, String> props = new HashMap<String, String>();
        JsonObject pr = EnchantmentDef.obj(state, "Properties");
        for (Map.Entry<String, JsonElement> e : pr.entrySet()) {
            props.put(e.getKey(), e.getValue().getAsString());
        }
        ModernPalette.Resolved r = ModernPalette.resolveUpToDate(ModernLoot.string(state, "Name", "minecraft:air"), props);
        return r.state;
    }

    /** 1.21's block predicates, the ones enchantments use. */
    static boolean blockTest(@Nullable JsonElement p, World world, BlockPos pos) {
        if (p == null || !p.isJsonObject()) {
            return true;
        }
        JsonObject o = p.getAsJsonObject();
        Vec3d off = vec(o.get("offset"), Vec3d.ZERO);
        BlockPos at = pos.add(off.x, off.y, off.z);
        String type = ModernLoot.name(ModernLoot.string(o, "type", "true"));
        switch (type) {
            case "true":
                return true;
            case "all_of":
                for (JsonElement e : EnchantmentDef.list(o.get("predicates"))) {
                    if (!blockTest(e, world, pos)) {
                        return false;
                    }
                }
                return true;
            case "any_of":
                for (JsonElement e : EnchantmentDef.list(o.get("predicates"))) {
                    if (blockTest(e, world, pos)) {
                        return true;
                    }
                }
                return false;
            case "not":
                return !blockTest(o.get("predicate"), world, pos);
            case "matching_blocks":
                return blocks(o.get("blocks"), world.getBlockState(at));
            case "matching_block_tag":
                return Tags.block(ModernLoot.string(o, "tag", "")).contains(world.getBlockState(at));
            case "matching_fluids":
                return fluids(o.get("fluids"), world.getBlockState(at));
            case "replaceable":
                return world.getBlockState(at).getBlock().isReplaceable(world, at);
            case "solid":
                return world.getBlockState(at).getMaterial().isSolid();
            case "unobstructed":
                return world.checkNoEntityCollision(new AxisAlignedBB(at));
            case "would_survive": {
                IBlockState s = stateProvider(o.get("state"), RANDOM);
                return s == null || s.getBlock().canPlaceBlockAt(world, at);
            }
            case "has_sturdy_face": {
                EnumFacing face = EnumFacing.byName(ModernLoot.string(o, "direction", "up"));
                return face != null && world.getBlockState(at).isSideSolid(world, at, face);
            }
            default:
                once("block predicate " + type);
                return false;
        }
    }

    private static boolean blocks(@Nullable JsonElement set, IBlockState state) {
        for (String id : ids(set)) {
            if (id.startsWith("#")) {
                if (Tags.block(id.substring(1)).contains(state)) {
                    return true;
                }
                continue;
            }
            if ("minecraft:air".equals(id) || "air".equals(id)) {
                if (state.getMaterial() == Material.AIR) {
                    return true;
                }
                continue;
            }
            for (IBlockState s : ModernPalette.legacyStates(ResourceIds.full(id))) {
                if (s.getBlock() == state.getBlock()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean fluids(@Nullable JsonElement set, IBlockState state) {
        for (String id : ids(set)) {
            String n = ModernLoot.name(id.startsWith("#") ? id.substring(1) : id);
            if (n.contains("water") && state.getMaterial() == Material.WATER) {
                return true;
            }
            if (n.contains("lava") && state.getMaterial() == Material.LAVA) {
                return true;
            }
            if ("empty".equals(n) && state.getBlock() == Blocks.AIR) {
                return true;
            }
        }
        return false;
    }

    // ---- helpers

    static DamageSource damageSource(String type, EffectContext ctx) {
        String t = ModernLoot.name(type);
        Entity owner = ctx.owner;
        switch (t) {
            case "magic":
            case "indirect_magic":
                return owner != null ? DamageSource.causeIndirectMagicDamage(owner, owner) : DamageSource.MAGIC;
            case "in_fire":
                return DamageSource.IN_FIRE;
            case "on_fire":
                return DamageSource.ON_FIRE;
            case "lava":
                return DamageSource.LAVA;
            case "lightning_bolt":
                return DamageSource.LIGHTNING_BOLT;
            case "wither":
                return DamageSource.WITHER;
            case "fall":
                return DamageSource.FALL;
            case "drown":
                return DamageSource.DROWN;
            case "starve":
                return DamageSource.STARVE;
            case "cactus":
                return DamageSource.CACTUS;
            case "out_of_world":
                return DamageSource.OUT_OF_WORLD;
            case "explosion":
            case "player_explosion":
                return DamageSource.causeExplosionDamage(owner instanceof EntityLivingBase ? (EntityLivingBase) owner : null);
            case "thorns":
                return owner != null ? DamageSource.causeThornsDamage(owner) : DamageSource.GENERIC;
            case "player_attack":
            case "mob_attack":
                return owner instanceof EntityPlayer ? DamageSource.causePlayerDamage((EntityPlayer) owner)
                        : owner instanceof EntityLivingBase ? DamageSource.causeMobDamage((EntityLivingBase) owner) : DamageSource.GENERIC;
            default:
                return owner instanceof EntityLivingBase ? new EntityDamageSource(t, owner) : DamageSource.GENERIC;
        }
    }

    /** An id, a list of ids, or {@code #tag} (kept as written: the caller reads tags). */
    static List<String> ids(@Nullable JsonElement e) {
        List<String> out = new ArrayList<String>();
        if (e == null || e.isJsonNull()) {
            return out;
        }
        if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
                out.addAll(ids(x));
            }
            return out;
        }
        if (e.isJsonPrimitive()) {
            out.add(e.getAsString());
        }
        return out;
    }

    static Vec3d vec(@Nullable JsonElement e, Vec3d fallback) {
        if (e == null || !e.isJsonArray() || e.getAsJsonArray().size() < 3) {
            return fallback;
        }
        JsonArray a = e.getAsJsonArray();
        return new Vec3d(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    static Random random(@Nullable World world) {
        return world != null ? world.rand : RANDOM;
    }

    static void once(String what) {
        if (REPORTED.add(what)) {
            BackportCore.LOGGER.info("Data pack enchantments: {} is not on 1.12.2 yet; skipped.", what.toLowerCase(Locale.ROOT));
        }
    }
}
