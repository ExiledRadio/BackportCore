package com.exiledradio.backportcore.attribute;

import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.UUID;

/**
 * The attributes Forge has an event for: putting them on entities, scale and step height each tick, the
 * interaction ranges' creative bonus and block reach, jumps, falls and mining speed.
 */
final class AttributeEvents {

    /** Today's {@code minecraft:creative_mode_block_range} (+0.5) and {@code minecraft:creative_mode_entity_range} (+2). */
    static final UUID CREATIVE_BLOCK = UUID.nameUUIDFromBytes("minecraft:creative_mode_block_range".getBytes());
    static final UUID CREATIVE_ENTITY = UUID.nameUUIDFromBytes("minecraft:creative_mode_entity_range".getBytes());
    /** Block interaction range's change, handed to Forge's own {@code generic.reachDistance}, which the game reads. */
    static final UUID FORGE_REACH = UUID.nameUUIDFromBytes("backportcore:block_interaction_range".getBytes());

    @SubscribeEvent
    public void constructing(EntityEvent.EntityConstructing event) {
        if (event.getEntity() instanceof EntityLivingBase) {
            CoreAttributes.addTo((EntityLivingBase) event.getEntity());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public void livingTick(LivingEvent.LivingUpdateEvent event) {
        EntityLivingBase entity = event.getEntityLiving();
        AttributeHooks.refreshScale(entity);
        AttributeHooks.step(entity);
        if (entity instanceof EntityPlayer) {
            ranges((EntityPlayer) entity);
        }
    }

    /** Creative's bonus on both ranges, and block range's change passed on to Forge's reach attribute. */
    static void ranges(EntityPlayer player) {
        boolean creative = player.capabilities.isCreativeMode;
        IAttributeInstance block = player.getEntityAttribute(CoreAttributes.BLOCK_INTERACTION_RANGE);
        IAttributeInstance entity = player.getEntityAttribute(CoreAttributes.ENTITY_INTERACTION_RANGE);
        if (block == null || entity == null) {
            return;
        }
        bonus(block, CREATIVE_BLOCK, "minecraft:creative_mode_block_range", 0.5D, creative);
        bonus(entity, CREATIVE_ENTITY, "minecraft:creative_mode_entity_range", 2.0D, creative);
        // Forge's reach is 5 and takes 0.5 off outside creative; today's is 4.5 and creative adds 0.5. The same
        // numbers at the defaults, so only the change from 4.5 (creative's bonus aside) goes on.
        double change = block.getAttributeValue() - (block.getModifier(CREATIVE_BLOCK) != null ? 0.5D : 0.0D)
                - CoreAttributes.BLOCK_INTERACTION_RANGE.getDefaultValue();
        IAttributeInstance forge = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE);
        if (forge == null) {
            return;
        }
        AttributeModifier now = forge.getModifier(FORGE_REACH);
        if (now != null && now.getAmount() == change) {
            return;
        }
        if (now != null) {
            forge.removeModifier(FORGE_REACH);
        }
        if (change != 0.0D) {
            forge.applyModifier(new AttributeModifier(FORGE_REACH, "minecraft:block_interaction_range", change, 0).setSaved(false));
        }
    }

    private static void bonus(IAttributeInstance instance, UUID id, String name, double amount, boolean on) {
        boolean has = instance.getModifier(id) != null;
        if (on && !has) {
            instance.applyModifier(new AttributeModifier(id, name, amount, 0).setSaved(false));
        } else if (!on && has) {
            instance.removeModifier(id);
        }
    }

    /** Jump strength: what the jump's upward speed is (Jump Boost still adds its 0.1 a level); none at 0. */
    @SubscribeEvent
    public void jump(LivingEvent.LivingJumpEvent event) {
        EntityLivingBase entity = event.getEntityLiving();
        if (entity instanceof AbstractHorse) {
            return; // a horse's own jump strength is 1.12.2's horse.jumpStrength, which its own code reads
        }
        IAttributeInstance i = entity.getAttributeMap().getAttributeInstance(CoreAttributes.JUMP_STRENGTH);
        if (i == null) {
            return;
        }
        double strength = i.getAttributeValue();
        if (strength == CoreAttributes.JUMP_STRENGTH.getDefaultValue()) {
            return;
        }
        double boost = entity.isPotionActive(MobEffects.JUMP_BOOST)
                ? (entity.getActivePotionEffect(MobEffects.JUMP_BOOST).getAmplifier() + 1) * 0.1F : 0.0D;
        if (strength + boost <= 1.0E-5D) {
            entity.motionY = 0.0D; // today's jump does nothing at all with no strength
            entity.isAirBorne = false;
            return;
        }
        entity.motionY += strength - CoreAttributes.JUMP_STRENGTH.getDefaultValue();
    }

    /** Safe fall distance and fall damage multiplier, as changes from the falls 1.12.2's own code works out. */
    @SubscribeEvent
    public void fall(LivingFallEvent event) {
        EntityLivingBase entity = event.getEntityLiving();
        IAttributeInstance safe = entity.getAttributeMap().getAttributeInstance(CoreAttributes.SAFE_FALL_DISTANCE);
        IAttributeInstance times = entity.getAttributeMap().getAttributeInstance(CoreAttributes.FALL_DAMAGE_MULTIPLIER);
        if (safe != null) {
            double extra = safe.getAttributeValue() - AttributeHooks.nativeBase(entity, CoreAttributes.SAFE_FALL_DISTANCE);
            if (extra != 0.0D) {
                event.setDistance((float) (event.getDistance() - extra));
            }
        }
        if (times != null) {
            double native0 = AttributeHooks.nativeBase(entity, CoreAttributes.FALL_DAMAGE_MULTIPLIER);
            double m = times.getAttributeValue();
            if (m != native0) {
                event.setDamageMultiplier((float) (event.getDamageMultiplier() * m / native0));
            }
        }
    }

    /**
     * Mining efficiency, submerged mining speed and block break speed, put into 1.12.2's mining speed where today's
     * {@code Player.getDestroySpeed} has them: efficiency added to a tool's speed with Efficiency's bonus, before
     * Haste and Mining Fatigue; the break speed multiplied after; under water the submerged speed in place of 1.12.2's
     * fifth (Aqua Affinity makes it whole).
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void breakSpeed(PlayerEvent.BreakSpeed event) {
        EntityPlayer player = event.getEntityPlayer();
        double efficiency = CoreAttributes.value(player, CoreAttributes.MINING_EFFICIENCY);
        double submerged = CoreAttributes.value(player, CoreAttributes.SUBMERGED_MINING_SPEED);
        double times = CoreAttributes.value(player, CoreAttributes.BLOCK_BREAK_SPEED);
        if (efficiency == 0.0D && submerged == CoreAttributes.SUBMERGED_MINING_SPEED.getDefaultValue() && times == 1.0D) {
            return;
        }
        boolean underWater = player.isInsideOfMaterial(Material.WATER);
        boolean aqua = EnchantmentHelper.getAquaAffinityModifier(player);
        double vanillaWater = underWater && !aqua ? 0.2D : 1.0D;
        double water = !underWater ? 1.0D : aqua ? submerged * 5.0D : submerged;
        double speed = event.getNewSpeed() / vanillaWater * water * times;
        if (efficiency != 0.0D && player.inventory.getDestroySpeed(event.getState()) > 1.0F) {
            double extra = efficiency;
            if (player.isPotionActive(MobEffects.HASTE)) {
                extra *= 1.0F + (player.getActivePotionEffect(MobEffects.HASTE).getAmplifier() + 1) * 0.2F;
            }
            if (player.isPotionActive(MobEffects.MINING_FATIGUE)) {
                switch (player.getActivePotionEffect(MobEffects.MINING_FATIGUE).getAmplifier()) {
                    case 0: extra *= 0.3F; break;
                    case 1: extra *= 0.09F; break;
                    case 2: extra *= 0.0027F; break;
                    default: extra *= 8.1E-4F; break;
                }
            }
            if (!player.onGround) {
                extra /= 5.0D;
            }
            speed += extra * water * times;
        }
        event.setNewSpeed((float) Math.max(0.0D, speed));
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            AttributeHooks.resetEyes();
        }
    }

    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            AttributeHooks.resetEyes();
        }
    }
}
