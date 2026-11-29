package com.exiledradio.backportcore.mechanics;

import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 1.15's eating in Creative: any food can be eaten (1.15's {@code Player.canEat} lets an invulnerable player eat whether
 * hungry or not; 1.12.2 only the always-edible golden apples and chorus fruit), and nothing is used up (1.15's
 * {@code LivingEntity.eat} shrinks the stack only when the player is not in Creative; a soup or stew stays as it is
 * instead of turning into a bowl). Potions and milk were already kept in 1.12.2. With a 1.15 or later backport
 * installed, as the family's other version changes follow the newest installed backport. No patch: two Forge events.
 */
public final class CreativeEating {

    /** @return true with a 1.15 or later backport installed */
    public static boolean active() {
        return Presentation.installedNewest().isAtLeast("1.15");
    }

    /** Any food starts being eaten by an invulnerable (Creative) player, hungry or not. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void use(PlayerInteractEvent.RightClickItem event) {
        EntityPlayer player = event.getEntityPlayer();
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof ItemFood) || !player.capabilities.disableDamage || player.isSpectator() || !active()) {
            return;
        }
        if (player.canEat(false)) {
            return; // vanilla starts it already
        }
        player.setActiveHand(event.getHand());
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.SUCCESS);
    }

    /** A Creative player keeps the food they ate. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void finish(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntityLiving() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        ItemStack before = event.getItem();
        if (!player.capabilities.isCreativeMode || !(before.getItem() instanceof ItemFood) || !active()) {
            return;
        }
        event.setResultStack(before.copy());
    }

    /** For the self-tests: what the Finish event leaves in a player's hand, from the stack before and the stack after. */
    public static ItemStack kept(EntityPlayer player, ItemStack before, ItemStack after) {
        LivingEntityUseItemEvent.Finish event = new LivingEntityUseItemEvent.Finish(player, before, 0, after);
        new CreativeEating().finish(event);
        return event.getResultStack();
    }
}
