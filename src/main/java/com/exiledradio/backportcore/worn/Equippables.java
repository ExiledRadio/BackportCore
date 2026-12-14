package com.exiledradio.backportcore.worn;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.datapack.component.Components;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemElytra;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketCustomSound;
import net.minecraft.stats.StatList;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * The {@code minecraft:equippable} component (1.21.2) of a stack a data pack made: the slot it is worn in, putting it on
 * by right click, its sound. What it looks like worn is the client's ({@code worn.client.WornEquipment}). Patch P196
 * asks {@link #slot} in {@code EntityLiving.getSlotForItemStack}, which the armor slots and shift click go by.
 *
 * @since 1.9.0
 */
public final class Equippables {

    public static final String ID = "minecraft:equippable";

    /** @return the stack's own component as it is kept, or null */
    @Nullable
    public static NBTTagCompound own(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            return null;
        }
        NBTBase n = Components.kept(stack, ID);
        return n instanceof NBTTagCompound ? (NBTTagCompound) n : null;
    }

    /** @return the slot of a kept component; null for an animal's ({@code body}, {@code saddle}) */
    @Nullable
    public static EntityEquipmentSlot slot(NBTTagCompound equippable) {
        String s = equippable.getString("slot");
        for (EntityEquipmentSlot e : EntityEquipmentSlot.values()) {
            if (e.getName().equals(s)) {
                return e;
            }
        }
        return null;
    }

    /** @return the id of its look when worn ({@code asset_id}, 1.21.2's {@code model}), or null when it has none */
    @Nullable
    public static String asset(NBTTagCompound equippable) {
        String s = equippable.getString(equippable.hasKey("asset_id", 8) ? "asset_id" : "model");
        return s.isEmpty() ? null : Components.full(s);
    }

    /** Head of {@code EntityLiving.getSlotForItemStack} (P196): the component's slot, or null for 1.12.2's answer. */
    @Nullable
    public static EntityEquipmentSlot slot(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound own = own(stack);
        if (own != null) {
            EntityEquipmentSlot s = slot(own);
            return s == null ? EntityEquipmentSlot.MAINHAND : s;
        }
        return Components.removed(stack, ID) ? EntityEquipmentSlot.MAINHAND : null;
    }

    private static final String GLIDER = "minecraft:glider";

    /** P196: the item a worn stack glides as, {@code item} itself unless the {@code glider} component says otherwise. */
    public static Item elytra(Item item, ItemStack stack) {
        if (!stack.hasTagCompound()) {
            return item;
        }
        if (Components.kept(stack, GLIDER) != null) {
            return Items.ELYTRA;
        }
        return item == Items.ELYTRA && Components.removed(stack, GLIDER) ? Items.AIR : item;
    }

    /** P196, {@code ItemElytra.isUsable}: a glider that takes no damage never wears out. */
    public static boolean unbreaking(ItemStack stack) {
        return !stack.isItemStackDamageable() && stack.hasTagCompound() && Components.kept(stack, GLIDER) != null;
    }

    private static boolean flag(NBTTagCompound t, String key, boolean or) {
        return t.hasKey(key, 99) ? t.getByte(key) != 0 : or;
    }

    /** {@code allowed_entities}: one type, a list, or a tag, which is taken to have the player. */
    private static boolean player(ItemStack stack) {
        JsonElement e = Components.value(stack, ID);
        JsonElement a = e == null || !e.isJsonObject() ? null : ((JsonObject) e).get("allowed_entities");
        if (a == null) {
            return true;
        }
        JsonArray list = new JsonArray();
        if (a.isJsonArray()) {
            list = a.getAsJsonArray();
        } else {
            list.add(a);
        }
        for (JsonElement t : list) {
            if (t.getAsString().startsWith("#") || Components.full(t.getAsString()).equals("minecraft:player")) {
                return true;
            }
        }
        return false;
    }

    private static final java.util.Map<Class<?>, Boolean> USED = new java.util.concurrent.ConcurrentHashMap<>();

    /** @return whether a right click does something of the item's own (armor only puts itself on) */
    private static boolean hasUse(Item item) {
        if (item instanceof ItemArmor || item instanceof ItemElytra) {
            return false;
        }
        return USED.computeIfAbsent(item.getClass(), c -> {
            for (Class<?> k = c; k != null && k != Item.class; k = k.getSuperclass()) {
                for (java.lang.reflect.Method m : k.getDeclaredMethods()) {
                    if ((m.getName().equals("onItemRightClick") || m.getName().equals("func_77659_a")) && m.getParameterCount() == 3) {
                        return true;
                    }
                }
            }
            return false;
        });
    }

    /** Right click puts it on, what was worn going to the hand ({@code swappable}). */
    @SubscribeEvent
    public void use(PlayerInteractEvent.RightClickItem event) {
        ItemStack hand = event.getItemStack();
        if (hand.isEmpty() || !hand.hasTagCompound() || event.isCanceled()) {
            return;
        }
        NBTTagCompound own = own(hand);
        boolean not = own == null && Components.removed(hand, ID) && (hand.getItem() instanceof ItemArmor || hand.getItem() instanceof ItemElytra);
        if (own == null && !not || hasUse(hand.getItem())) {
            return;
        }
        EnumActionResult r = not || !flag(own, "swappable", true) || !player(hand) ? EnumActionResult.PASS
                : swap(event.getEntityPlayer(), event.getHand(), hand, own);
        event.setCancellationResult(r);
        event.setCanceled(true);
    }

    /** As 26.4's {@code Equippable.swapWithEquipmentSlot}. Public for self-tests. */
    public static EnumActionResult swap(EntityPlayer player, EnumHand hand, ItemStack held, NBTTagCompound own) {
        EntityEquipmentSlot slot = slot(own);
        if (slot == null || slot == EntityEquipmentSlot.MAINHAND) {
            return EnumActionResult.PASS;
        }
        ItemStack worn = player.getItemStackFromSlot(slot);
        if (EnchantmentHelper.hasBindingCurse(worn) && !player.capabilities.isCreativeMode
                || ItemStack.areItemsEqual(held, worn) && ItemStack.areItemStackTagsEqual(held, worn)) {
            return EnumActionResult.FAIL;
        }
        if (!player.world.isRemote) {
            player.addStat(StatList.getObjectUseStats(held.getItem()));
        }
        ItemStack on = held.copy();
        on.setCount(1);
        ItemStack off = worn.copy();
        if (held.getCount() <= 1) {
            put(player, slot, on);
            if (!off.isEmpty()) {
                player.setHeldItem(hand, off);
            } else if (!player.capabilities.isCreativeMode) {
                player.setHeldItem(hand, ItemStack.EMPTY);
            }
        } else {
            if (!player.capabilities.isCreativeMode) {
                held.shrink(1);
            }
            put(player, slot, on);
            if (!off.isEmpty() && !player.world.isRemote && !player.inventory.addItemStackToInventory(off)) {
                player.dropItem(off, false);
            }
        }
        if (player instanceof EntityPlayerMP && ((EntityPlayerMP) player).connection != null) {
            sound((EntityPlayerMP) player, on);
            ((EntityPlayerMP) player).sendContainerToPlayer(player.inventoryContainer);
        }
        return EnumActionResult.SUCCESS;
    }

    private static void put(EntityPlayer player, EntityEquipmentSlot slot, ItemStack stack) {
        if (slot == EntityEquipmentSlot.OFFHAND) {
            player.inventory.offHandInventory.set(0, stack);
        } else {
            player.inventory.armorInventory.set(slot.getIndex(), stack);
        }
    }

    /** {@code equip_sound}, which may be one only a resource pack has. */
    private static void sound(EntityPlayerMP player, ItemStack stack) {
        JsonElement e = Components.value(stack, ID);
        JsonElement s = e == null || !e.isJsonObject() ? null : ((JsonObject) e).get("equip_sound");
        String id = s == null ? "item.armor.equip_generic" : s.isJsonObject() ? s.getAsJsonObject().get("sound_id").getAsString() : s.getAsString();
        player.server.getPlayerList().sendToAllNearExcept(null, player.posX, player.posY, player.posZ, 16, player.world.provider.getDimension(),
                new SPacketCustomSound(Components.full(id), SoundCategory.PLAYERS, player.posX, player.posY, player.posZ, 1, 1));
    }
}
