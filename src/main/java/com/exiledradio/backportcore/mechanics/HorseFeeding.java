package com.exiledradio.backportcore.mechanics;

import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityDonkey;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityMule;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Method;

/**
 * 1.16's horse feeding (26.3's {@code AbstractHorse.fedFood}): a horse, donkey or mule given its food it will not eat
 * (full health, temper at its most) ignores it. 1.12.2's {@code processInteract} made an untamed one angry (the angry
 * call and a rear, each time) and put the player on a tamed one. Food is used up only when eaten, as 26.3. With a 1.16
 * or later backport installed, as the family's other version changes follow the newest installed backport. No patch:
 * the interaction runs here in place of vanilla's for its food, through vanilla's own {@code handleEating}; everything
 * else (saddles, armor, chests, sneaking, riding) is vanilla's.
 */
public final class HorseFeeding {

    private static final Method HANDLE_EATING = ReflectionHelper.findMethod(AbstractHorse.class, "handleEating", "func_190678_b",
            EntityPlayer.class, ItemStack.class);

    /** @return true with a 1.16 or later backport installed */
    public static boolean active() {
        return Presentation.installedNewest().isAtLeast("1.16");
    }

    /** @return true for the food 1.12.2's {@code handleEating} knows */
    static boolean food(ItemStack stack) {
        Item item = stack.getItem();
        return item == Items.WHEAT || item == Items.SUGAR || item == Item.getItemFromBlock(Blocks.HAY_BLOCK)
                || item == Items.APPLE || item == Items.GOLDEN_CARROT || item == Items.GOLDEN_APPLE;
    }

    @SubscribeEvent
    public void interact(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        Class<?> type = target.getClass();
        if (type != EntityHorse.class && type != EntityDonkey.class && type != EntityMule.class) {
            return; // another mod's horse runs its own processInteract
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !food(stack) || !active()) {
            return;
        }
        if (!feed((AbstractHorse) target, event.getEntityPlayer(), stack)) {
            return;
        }
        // 26.3 answers SUCCESS on the client whatever the server decides, so the food is not then used as an item.
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.SUCCESS);
    }

    /**
     * Feeds the horse its food 26.3's way: vanilla's {@code handleEating}, the stack shrunk only when it ate.
     *
     * @return false when vanilla's interaction runs instead (sneaking at a tamed horse, a ridden horse)
     */
    public static boolean feed(AbstractHorse horse, EntityPlayer player, ItemStack stack) {
        if (!horse.isChild() && (horse.isTame() && player.isSneaking() || horse.isBeingRidden())) {
            return false; // vanilla's inventory screen, or the rider's interaction
        }
        boolean ate;
        try {
            ate = (Boolean) HANDLE_EATING.invoke(horse, player, stack);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false; // vanilla's way
        }
        if (ate && !player.capabilities.isCreativeMode) {
            stack.shrink(1);
        }
        return true;
    }
}
