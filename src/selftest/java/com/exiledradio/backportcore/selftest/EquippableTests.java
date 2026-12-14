package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.worn.Equippables;

import com.google.gson.JsonParser;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.util.Collections;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/** The {@code equippable} component, and what item models read of a stack. Group {@code equippable}. */
final class EquippableTests {

    private EquippableTests() {
    }

    private static ItemStack with(Item item, String json) {
        return Components.apply(new ItemStack(item), new JsonParser().parse(json).getAsJsonObject(), PackFormat.of(107));
    }

    private static PlayerInteractEvent.RightClickItem click(EntityPlayerMP p) {
        PlayerInteractEvent.RightClickItem e = new PlayerInteractEvent.RightClickItem(p, EnumHand.MAIN_HAND);
        MinecraftForge.EVENT_BUS.post(e);
        return e;
    }

    /** Whether a mob in the air that glides still does after a tick of {@code updateElytra}. */
    private static boolean glides(net.minecraft.world.World world, ItemStack chest) {
        net.minecraft.entity.monster.EntityZombie z = new net.minecraft.entity.monster.EntityZombie(world);
        z.setItemStackToSlot(EntityEquipmentSlot.CHEST, chest);
        z.onGround = false;
        try {
            ObfuscationReflectionHelper.findMethod(net.minecraft.entity.Entity.class, "func_70052_a", void.class, int.class, boolean.class).invoke(z, 7, true);
            ObfuscationReflectionHelper.findMethod(net.minecraft.entity.EntityLivingBase.class, "func_184616_r", void.class).invoke(z);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return z.isElytraFlying();
    }

    static void schedule() {
        then(1, "equippable: slots", world -> {
            ItemStack hat = with(Items.STICK, "{\"minecraft:equippable\":{\"slot\":\"head\",\"asset_id\":\"bcst:hat\"}}");
            check("equippable: a stick worn on the head", EntityLiving.getSlotForItemStack(hat) == EntityEquipmentSlot.HEAD
                    && "bcst:hat".equals(Equippables.asset(Equippables.own(hat))), hat.getTagCompound());
            check("equippable: a helmet worn on the feet", EntityLiving.getSlotForItemStack(
                    with(Items.IRON_HELMET, "{\"equippable\":{\"slot\":\"feet\"}}")) == EntityEquipmentSlot.FEET, "");
            check("equippable: a helmet without the component is none", EntityLiving.getSlotForItemStack(
                    with(Items.IRON_HELMET, "{\"!minecraft:equippable\":{}}")) == EntityEquipmentSlot.MAINHAND, "");
            check("equippable: the component put back", EntityLiving.getSlotForItemStack(Components.apply(with(Items.IRON_HELMET,
                    "{\"!equippable\":{}}"), new JsonParser().parse("{\"equippable\":{\"slot\":\"legs\"}}").getAsJsonObject(), PackFormat.of(107)))
                    == EntityEquipmentSlot.LEGS, "");
            check("equippable: 1.12.2's answer else", EntityLiving.getSlotForItemStack(new ItemStack(Items.IRON_HELMET)) == EntityEquipmentSlot.HEAD
                    && EntityLiving.getSlotForItemStack(new ItemStack(Items.STICK)) == EntityEquipmentSlot.MAINHAND, "");
            check("equippable: an animal's is nobody's slot", EntityLiving.getSlotForItemStack(
                    with(Items.STICK, "{\"equippable\":{\"slot\":\"body\"}}")) == EntityEquipmentSlot.MAINHAND, "");
        });
        then(1, "equippable: right click", world -> {
            EntityPlayerMP p = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
            boolean creative = p.capabilities.isCreativeMode; // another group's player too
            p.capabilities.isCreativeMode = false;
            p.inventory.clear();
            ItemStack hat = with(Items.STICK, "{\"equippable\":{\"slot\":\"head\"}}");
            hat.setCount(3);
            p.setHeldItem(EnumHand.MAIN_HAND, hat);
            PlayerInteractEvent.RightClickItem e = click(p);
            ItemStack head = p.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
            check("equippable: one of three goes on", e.isCanceled() && e.getCancellationResult() == EnumActionResult.SUCCESS && head.getItem() == Items.STICK
                    && head.getCount() == 1 && p.getHeldItemMainhand().getCount() == 2, head + " / " + p.getHeldItemMainhand());
            check("equippable: the same again does not", click(p).getCancellationResult() == EnumActionResult.FAIL, "");
            ItemStack other = with(Items.IRON_HELMET, "{\"equippable\":{\"slot\":\"head\"}}");
            p.setHeldItem(EnumHand.MAIN_HAND, other);
            click(p);
            check("equippable: what was worn comes to the hand", p.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItem() == Items.IRON_HELMET
                    && p.getHeldItemMainhand().getItem() == Items.STICK, p.getHeldItemMainhand());
            EnchantmentHelper.setEnchantments(Collections.singletonMap(Enchantments.BINDING_CURSE, 1), p.getItemStackFromSlot(EntityEquipmentSlot.HEAD));
            check("equippable: not over the curse of binding", click(p).getCancellationResult() == EnumActionResult.FAIL, "");
            p.inventory.clear();
            p.setHeldItem(EnumHand.MAIN_HAND, with(Items.STICK, "{\"equippable\":{\"slot\":\"head\",\"swappable\":false}}"));
            click(p);
            check("equippable: not swappable", p.getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty(), "");
            p.setHeldItem(EnumHand.MAIN_HAND, with(Items.STICK, "{\"equippable\":{\"slot\":\"head\",\"allowed_entities\":\"minecraft:zombie\"}}"));
            click(p);
            check("equippable: for zombies only", p.getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty(), "");
            p.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.STICK));
            check("equippable: an ordinary item is left alone", !click(p).isCanceled(), "");
            p.inventory.clear();
            p.capabilities.isCreativeMode = creative;
        });
        then(1, "equippable: glider", world -> {
            String chest = "{\"equippable\":{\"slot\":\"chest\"},\"glider\":{}}";
            check("glider: a chestplate glides", glides(world, with(Items.IRON_CHESTPLATE, chest)), "");
            check("glider: a stick worn on the chest glides", glides(world, with(Items.STICK, chest)), "");
            check("glider: an elytra as ever", glides(world, new ItemStack(Items.ELYTRA)), "");
            check("glider: not a plain chestplate", !glides(world, new ItemStack(Items.IRON_CHESTPLATE)), "");
            check("glider: not an elytra without it", !glides(world, with(Items.ELYTRA, "{\"!minecraft:glider\":{}}")), "");
            ItemStack worn = with(Items.IRON_CHESTPLATE, chest);
            worn.setItemDamage(worn.getMaxDamage() - 1);
            check("glider: not one about to break", !glides(world, worn), "");
        });
        then(1, "equippable: what item models read", world -> {
            ItemStack s = with(Items.STICK, "{\"item_model\":\"bcst:x\",\"custom_model_data\":{\"floats\":[1.5,2],\"flags\":[true],\"strings\":[\"a\"],"
                    + "\"colors\":[255]}}");
            String data = String.valueOf(Components.value(s, "minecraft:custom_model_data"));
            check("item models: custom_model_data whole", data.contains("1.5") && data.contains("\"a\"") && data.contains("255") && data.contains("flags"), data);
            check("item models: item_model", "\"bcst:x\"".equals(String.valueOf(Components.value(s, "minecraft:item_model"))), s.getTagCompound());
            ItemStack old = with(Items.STICK, "{\"custom_model_data\":{\"floats\":[7]}}");
            check("item models: a whole first float is CustomModelData too", old.getTagCompound().getInteger("CustomModelData") == 7
                    && String.valueOf(Components.value(old, "minecraft:custom_model_data")).contains("7"), old.getTagCompound());
            check("item models: nothing of an ordinary stack", Components.value(new ItemStack(Items.STICK), "minecraft:custom_model_data") == null, "");
            ItemStack lore = with(Items.STICK, "{\"lore\":[{\"translate\":\"bcst.no.such.key\",\"color\":\"dark_green\"},\"plain\"]}");
            net.minecraft.nbt.NBTTagList lines = lore.getSubCompound("display").getTagList("Lore", 8);
            net.minecraft.nbt.NBTTagCompound styled = new net.minecraft.nbt.NBTTagCompound();
            styled.setString("text", "b");
            String mixed = com.exiledradio.backportcore.mcfunction.text.Texts.nbtToJson(com.exiledradio.backportcore.mcfunction.nbt.Snbt.list(
                    java.util.Arrays.asList(new net.minecraft.nbt.NBTTagString("a"), styled)), false).toString();
            check("text: a list of plain and styled parts keeps both", "[\"a\",{\"text\":\"b\"}]".equals(mixed), mixed);
            check("lore: a translation keeps its color", "\u00a72bcst.no.such.key".equals(lines.getStringTagAt(0)) && "plain".equals(lines.getStringTagAt(1)), lines);
            check("item models: today's names of mobs", "minecraft:zombified_piglin".equals(com.exiledradio.backportcore.structure.ModernNbt.todayEntity(
                    new net.minecraft.entity.monster.EntityPigZombie(world))) && "minecraft:zombie".equals(
                    com.exiledradio.backportcore.structure.ModernNbt.todayEntity(new net.minecraft.entity.monster.EntityZombie(world))), "");
        });
    }
}
