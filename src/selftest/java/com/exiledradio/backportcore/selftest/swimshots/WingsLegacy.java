package com.exiledradio.backportcore.selftest.swimshots;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.lang.reflect.Method;

/**
 * Wings Legacy (modid wings, by reflection) for {@link ClientSwimShots}: angel wings worn in the chest slot or carried
 * in the inventory, and its flight state, which stays on in water until the flyer lands.
 */
final class WingsLegacy {

    private static Method get;
    private static Method setFlying;
    private static Method isFlying;
    private static boolean looked;

    private WingsLegacy() {
    }

    /** Server thread: {@code mode} worn or flying puts angel wings on the chest, carried puts them in the inventory. */
    static void equip(EntityPlayer player, String mode) {
        if ("none".equals(mode)) {
            return;
        }
        Item item = Item.getByNameOrId("wings:angel_wings");
        if (item == null) {
            BackportCore.LOGGER.error("SWIM SHOTS: wings:angel_wings is not registered (Wings Legacy missing?)");
            return;
        }
        if ("carried".equals(mode)) {
            player.inventory.addItemStackToInventory(new ItemStack(item));
        } else {
            player.setItemStackToSlot(EntityEquipmentSlot.CHEST, new ItemStack(item));
        }
    }

    /** Turns this side's Wings flight on for the player, telling no one (both sides are set by the caller). */
    static void fly(EntityPlayer player) {
        Object flight = flight(player);
        if (flight != null) {
            try {
                setFlying.invoke(flight, Boolean.TRUE);
            } catch (ReflectiveOperationException e) {
                BackportCore.LOGGER.error("SWIM SHOTS: Wings setIsFlying", e);
            }
        }
    }

    static String flying(EntityPlayer player) {
        Object flight = flight(player);
        if (flight == null) {
            return "n/a";
        }
        try {
            return String.valueOf(isFlying.invoke(flight));
        } catch (ReflectiveOperationException e) {
            return "error";
        }
    }

    private static Object flight(EntityPlayer player) {
        if (!looked) {
            looked = true;
            try {
                Class<?> flights = Class.forName("me.paulf.wings.server.flight.Flights");
                Class<?> flight = Class.forName("me.paulf.wings.server.flight.Flight");
                get = flights.getMethod("get", EntityPlayer.class);
                setFlying = flight.getMethod("setIsFlying", boolean.class);
                isFlying = flight.getMethod("isFlying");
            } catch (ReflectiveOperationException e) {
                get = null;
            }
        }
        if (get == null || player == null) {
            return null;
        }
        try {
            return get.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
