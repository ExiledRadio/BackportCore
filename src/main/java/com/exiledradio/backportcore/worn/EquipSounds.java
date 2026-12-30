package com.exiledradio.backportcore.worn;

import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.sound.ModernSounds;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 1.19's {@code LivingEntity.onEquipItem}: armor put on in the inventory (clicked, shift clicked, from Creative or a
 * command) makes its sound. 1.12.2 plays it for a right click and a dispenser only. Since Core 1.9.1.
 */
public final class EquipSounds {

    /** When a player last put something on with 1.12.2's own sound: that one is not played again. */
    private static final Map<EntityPlayer, Long> PLAYED = new WeakHashMap<EntityPlayer, Long>();

    public static boolean active() {
        return ModernSounds.on() && Presentation.isAtLeast("1.19");
    }

    /** 1.12.2's {@code EntityLivingBase.playEquipSound}, as everything that plays it goes: the server's {@code World.playSound}. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void played(PlaySoundAtEntityEvent event) {
        if (event.getEntity() instanceof EntityPlayerMP && event.getSound() != null && worn((EntityPlayer) event.getEntity(), event.getSound())) {
            PLAYED.put((EntityPlayer) event.getEntity(), event.getEntity().world.getTotalWorldTime());
        }
    }

    private static boolean worn(EntityPlayer p, SoundEvent sound) {
        for (ItemStack s : p.inventory.armorInventory) {
            if (!s.isEmpty() && sound(s) == sound) {
                return true;
            }
        }
        // setItemStackToSlot plays the sound before the stack is in its slot.
        return sound(p.getHeldItemMainhand()) == sound || sound(p.getHeldItemOffhand()) == sound;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void changed(LivingEquipmentChangeEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayerMP && event.getSlot().getSlotType() == EntityEquipmentSlot.Type.ARMOR && active()) {
            putOn((EntityPlayerMP) event.getEntityLiving(), event.getFrom(), event.getTo());
        }
    }

    /** Plays what {@code to} sounds like put on in place of {@code from}, unless 1.12.2 just did. */
    public static void putOn(EntityPlayerMP p, ItemStack from, ItemStack to) {
        // Only another item: worn armor loses durability and some mods write to its tag. Not what was worn on joining.
        if (to.isEmpty() || to.getItem() == from.getItem() || p.ticksExisted < 2 || p.isSpectator() || p.isSilent()) {
            return;
        }
        Long played = PLAYED.remove(p);
        SoundEvent sound = sound(to);
        // A data pack's own equippable plays its own sound (Equippables).
        if (sound == null || Equippables.own(to) != null || played != null && p.world.getTotalWorldTime() - played <= 2) {
            return;
        }
        p.world.playSound(null, p.posX, p.posY, p.posZ, sound, p.getSoundCategory(), 1.0F, 1.0F);
    }

    /** @return what 1.12.2 plays for a stack put on, or null when it is nothing that is worn */
    private static SoundEvent sound(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (stack.getItem() instanceof ItemArmor) {
            return ((ItemArmor) stack.getItem()).getArmorMaterial().getSoundEvent();
        }
        if (stack.getItem() == Items.ELYTRA) {
            return SoundEvents.ITEM_ARMOR_EQIIP_ELYTRA;
        }
        return EntityLiving.getSlotForItemStack(stack).getSlotType() == EntityEquipmentSlot.Type.ARMOR
                ? SoundEvents.ITEM_ARMOR_EQUIP_GENERIC : null;
    }
}
