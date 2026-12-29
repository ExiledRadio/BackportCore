package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.selftest.mcfunction.FunctionTests;
import com.exiledradio.backportcore.worn.AnimalGear;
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
public final class EquippableTests {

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

    public static void schedule() {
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
        then(5, "equippable: sounds", world -> {
            EntityPlayerMP p = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
            int ticks = p.ticksExisted;
            p.ticksExisted = 100;
            p.inventory.clear();
            java.util.List<net.minecraft.util.SoundEvent> heard = new java.util.ArrayList<net.minecraft.util.SoundEvent>();
            Object ear = new Object() {
                @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
                public void sound(net.minecraftforge.event.entity.PlaySoundAtEntityEvent e) {
                    heard.add(e.getSound());
                }
            };
            MinecraftForge.EVENT_BUS.register(ear);
            ItemStack iron = new ItemStack(Items.IRON_HELMET), worn = new ItemStack(Items.IRON_HELMET, 1, 5);
            com.exiledradio.backportcore.worn.EquipSounds.putOn(p, ItemStack.EMPTY, iron);
            check("equip sound: a helmet put on in the inventory", heard.equals(Collections.singletonList(net.minecraft.init.SoundEvents.ITEM_ARMOR_EQUIP_IRON)), heard);
            heard.clear();
            com.exiledradio.backportcore.worn.EquipSounds.putOn(p, iron, worn);
            com.exiledradio.backportcore.worn.EquipSounds.putOn(p, iron, ItemStack.EMPTY);
            check("equip sound: none for wear or taking it off", heard.isEmpty(), heard);
            p.setHeldItem(EnumHand.MAIN_HAND, iron);
            heard.clear();
            p.setItemStackToSlot(EntityEquipmentSlot.HEAD, iron);
            int own = heard.size();
            com.exiledradio.backportcore.worn.EquipSounds.putOn(p, ItemStack.EMPTY, iron);
            check("equip sound: a right click's is not played twice", own == 1 && heard.size() == 1, heard);
            MinecraftForge.EVENT_BUS.unregister(ear);
            p.inventory.clear();
            p.ticksExisted = ticks;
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
        then(1, "equippable: on mobs", EquippableTests::mobs);
        then(1, "equippable: dispensers", EquippableTests::dispensers);
        then(1, "equippable: gliders in other slots", world -> {
            net.minecraft.entity.monster.EntityZombie z = new net.minecraft.entity.monster.EntityZombie(world);
            ItemStack hat = with(Items.STICK, "{\"equippable\":{\"slot\":\"head\"},\"glider\":{}}");
            check("glider: none on the chest", Equippables.gliding(ItemStack.EMPTY, z).isEmpty(), "");
            z.setItemStackToSlot(EntityEquipmentSlot.HEAD, hat);
            check("glider: a hat glides", Equippables.gliding(ItemStack.EMPTY, z) == z.getItemStackFromSlot(EntityEquipmentSlot.HEAD), "");
            z.setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
            z.setItemStackToSlot(EntityEquipmentSlot.FEET, hat);
            check("glider: not a hat on the feet", Equippables.gliding(ItemStack.EMPTY, z).isEmpty(), "");
            z.setItemStackToSlot(EntityEquipmentSlot.FEET, ItemStack.EMPTY);
            z.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, with(Items.STICK, "{\"equippable\":{\"slot\":\"offhand\"},\"glider\":{}}"));
            check("glider: the off hand too", Equippables.gliding(ItemStack.EMPTY, z) == z.getHeldItemOffhand(), "");
            ItemStack elytra = new ItemStack(Items.ELYTRA);
            z.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, ItemStack.EMPTY);
            check("glider: an elytra on the chest as ever", Equippables.gliding(elytra, z) == elytra, "");
            z.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, elytra);
            check("glider: not one in the hand", Equippables.gliding(ItemStack.EMPTY, z).isEmpty(), "");
            z.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, ItemStack.EMPTY);
            ItemStack wrong = with(Items.ELYTRA, "{\"equippable\":{\"slot\":\"head\"}}");
            check("glider: not an elytra that is a hat, on the chest", Equippables.gliding(wrong, z).isEmpty(), "");
            z.setItemStackToSlot(EntityEquipmentSlot.HEAD, with(Items.IRON_HELMET, "{\"equippable\":{\"slot\":\"head\"},\"glider\":{}}"));
            z.setItemStackToSlot(EntityEquipmentSlot.CHEST, ItemStack.EMPTY);
            z.onGround = false;
            try {
                ObfuscationReflectionHelper.findMethod(net.minecraft.entity.Entity.class, "func_70052_a", void.class, int.class, boolean.class).invoke(z, 7, true);
                ObfuscationReflectionHelper.setPrivateValue(net.minecraft.entity.EntityLivingBase.class, z, 19, "field_184629_bo");
                ObfuscationReflectionHelper.findMethod(net.minecraft.entity.EntityLivingBase.class, "func_184616_r", void.class).invoke(z);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            check("glider: the one worn wears out", z.isElytraFlying() && z.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getItemDamage() == 1, "");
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

    private static net.minecraft.util.math.BlockPos at(net.minecraft.world.World world) {
        net.minecraft.util.math.BlockPos s = world.getSpawnPoint();
        net.minecraft.util.math.BlockPos at = new net.minecraft.util.math.BlockPos(s.getX() - 440, 200, s.getZ() + 440);
        world.getChunk(at);
        return at;
    }

    private static <T extends EntityLiving> T spawn(T mob, net.minecraft.util.math.BlockPos at) {
        mob.setNoAI(true);
        mob.setNoGravity(true);
        mob.setPosition(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        mob.world.spawnEntity(mob);
        return mob;
    }

    private static boolean use(EntityPlayerMP p, ItemStack held, net.minecraft.entity.Entity on) {
        p.setHeldItem(EnumHand.MAIN_HAND, held);
        return p.interactOn(on, EnumHand.MAIN_HAND) == EnumActionResult.SUCCESS;
    }

    private static java.util.List<net.minecraft.entity.item.EntityItem> items(net.minecraft.world.World world, net.minecraft.util.math.BlockPos at) {
        // 1.12.2's dispenser drops nothing, as an item of air, after the last helmet it puts on.
        return world.getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class, new net.minecraft.util.math.AxisAlignedBB(at).grow(4),
                i -> !i.isDead && !i.getItem().isEmpty());
    }

    private static void clear(net.minecraft.world.World world, net.minecraft.util.math.BlockPos at) {
        for (net.minecraft.entity.item.EntityItem i : items(world, at)) {
            i.setDead();
        }
    }

    private static void mobs(net.minecraft.world.WorldServer world) {
        net.minecraft.util.math.BlockPos at = at(world);
        EntityPlayerMP p = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(world);
        boolean creative = p.capabilities.isCreativeMode;
        p.capabilities.isCreativeMode = false;
        p.setSneaking(false);
        p.inventory.clear();

        String on = "\"equip_on_interact\":true,\"can_be_sheared\":true";
        net.minecraft.entity.monster.EntityZombie z = spawn(new net.minecraft.entity.monster.EntityZombie(world), at);
        z.setChild(false);
        ItemStack hats = with(Items.STICK, "{\"equippable\":{\"slot\":\"head\"," + on + "}}");
        hats.setCount(2);
        check("equippable: put on a zombie", use(p, hats, z) && z.getItemStackFromSlot(EntityEquipmentSlot.HEAD).getCount() == 1
                && p.getHeldItemMainhand().getCount() == 1, z.getItemStackFromSlot(EntityEquipmentSlot.HEAD));
        check("equippable: not over another", !use(p, hats, z) && hats.getCount() == 1, hats);
        ItemStack shears = new ItemStack(Items.SHEARS);
        clear(world, at);
        check("equippable: shears take it off", use(p, shears, z) && z.getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty()
                && shears.getItemDamage() == 1 && items(world, at).size() == 1 && items(world, at).get(0).getItem().getItem() == Items.STICK, items(world, at));
        check("equippable: and only once", !use(p, shears, z) && shears.getItemDamage() == 1, shears.getItemDamage());
        z.setItemStackToSlot(EntityEquipmentSlot.HEAD, with(Items.STICK, "{\"equippable\":{\"slot\":\"head\"}}"));
        check("equippable: not what cannot be sheared", !use(p, shears, z), "");
        z.setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
        check("equippable: without equip_on_interact nothing", !use(p, with(Items.STICK, "{\"equippable\":{\"slot\":\"head\"}}"), z), "");
        for (String[] c : new String[][] {{"\"minecraft:skeleton\"", ""}, {"[\"minecraft:skeleton\",\"zombie\"]", "y"}, {"\"#minecraft:skeletons\"", ""},
                {"\"#minecraft:undead\"", "y"}, {"\"minecraft:player\"", ""}}) {
            boolean went = use(p, with(Items.STICK, "{\"equippable\":{\"slot\":\"feet\"," + on + ",\"allowed_entities\":" + c[0] + "}}"), z);
            check("equippable: allowed_entities " + c[0], went != c[1].isEmpty(), went);
            z.setItemStackToSlot(EntityEquipmentSlot.FEET, ItemStack.EMPTY);
        }
        check("equippable: an armor slot asks allowed_entities", !Items.IRON_HELMET.isValidArmor(with(Items.IRON_HELMET,
                "{\"equippable\":{\"slot\":\"head\",\"allowed_entities\":\"zombie\"}}"), EntityEquipmentSlot.HEAD, p) && Items.IRON_HELMET.isValidArmor(
                with(Items.IRON_HELMET, "{\"equippable\":{\"slot\":\"head\",\"allowed_entities\":[\"player\"]}}"), EntityEquipmentSlot.HEAD, p), "");

        // Picking up.
        java.lang.reflect.Method pick = ObfuscationReflectionHelper.findMethod(EntityLiving.class, "func_175445_a", void.class, net.minecraft.entity.item.EntityItem.class);
        try {
            net.minecraft.entity.item.EntityItem i = new net.minecraft.entity.item.EntityItem(world, at.getX(), at.getY(), at.getZ(),
                    with(Items.STICK, "{\"equippable\":{\"slot\":\"legs\",\"allowed_entities\":\"minecraft:skeleton\"}}"));
            pick.invoke(z, i);
            check("equippable: a zombie leaves what is not for it", !i.isDead && z.getItemStackFromSlot(EntityEquipmentSlot.LEGS).isEmpty(), "");
            ItemStack two = with(Items.STICK, "{\"equippable\":{\"slot\":\"legs\"}}");
            two.setCount(2);
            i.setItem(two);
            pick.invoke(z, i);
            check("equippable: and picks up one of what is", !i.isDead && i.getItem().getCount() == 1 && z.getItemStackFromSlot(EntityEquipmentSlot.LEGS).getCount() == 1, i.getItem());
            i.setItem(with(Items.IRON_LEGGINGS, "{\"equippable\":{\"slot\":\"legs\"}}"));
            pick.invoke(z, i);
            check("equippable: better armor takes its place", i.isDead && z.getItemStackFromSlot(EntityEquipmentSlot.LEGS).getItem() == Items.IRON_LEGGINGS, "");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        z.setDead();

        // The slots 1.12.2 lacks.
        String body = "{\"equippable\":{\"slot\":\"body\"," + on + "},\"attribute_modifiers\":[{\"type\":\"armor\",\"id\":\"bcst:a\",\"amount\":5,"
                + "\"operation\":\"add_value\",\"slot\":\"body\"}]}";
        net.minecraft.entity.passive.EntityCow cow = spawn(new net.minecraft.entity.passive.EntityCow(world), at);
        check("equippable: a cow's body", use(p, with(Items.STICK, body), cow) && AnimalGear.get(cow, false).getItem() == Items.STICK, AnimalGear.get(cow, false));
        check("equippable: with its armor", cow.getTotalArmorValue() == 5, cow.getTotalArmorValue());
        net.minecraft.nbt.NBTTagCompound saved = cow.writeToNBT(new net.minecraft.nbt.NBTTagCompound());
        net.minecraft.entity.passive.EntityCow again = new net.minecraft.entity.passive.EntityCow(world);
        again.readFromNBT(saved);
        check("equippable: saved with it", AnimalGear.get(again, false).getItem() == Items.STICK && again.getTotalArmorValue() == 5, saved);
        clear(world, at);
        cow.attackEntityFrom(net.minecraft.util.DamageSource.OUT_OF_WORLD, 100);
        boolean dropped = false;
        for (net.minecraft.entity.item.EntityItem i : items(world, at)) {
            dropped |= i.getItem().getItem() == Items.STICK;
        }
        check("equippable: dropped with it", dropped, items(world, at));
        cow.setDead();
        net.minecraft.entity.passive.EntityPig pig = spawn(new net.minecraft.entity.passive.EntityPig(world), at);
        check("equippable: a pig's saddle", use(p, with(Items.STICK, "{\"equippable\":{\"slot\":\"saddle\"," + on + "}}"), pig) && pig.getSaddled()
                && AnimalGear.get(pig, true).getItem() == Items.STICK, AnimalGear.get(pig, true));
        clear(world, at);
        check("equippable: shorn of it", use(p, new ItemStack(Items.SHEARS), pig) && !pig.getSaddled() && items(world, at).size() == 1, items(world, at));
        pig.setDead();

        net.minecraft.entity.passive.EntityHorse horse = spawn(new net.minecraft.entity.passive.EntityHorse(world), at);
        horse.setGrowingAge(0);
        ItemStack barding = with(Items.STICK, body.replace(on, "\"asset_id\":\"bcst:x\""));
        check("equippable: not on a wild horse", !horse.isArmor(with(Items.STICK, "{\"equippable\":{\"slot\":\"head\"}}")) && horse.isArmor(barding)
                && use(p, barding.copy(), horse) && AnimalGear.get(horse, false).isEmpty(), "");
        horse.setHorseTamed(true);
        check("equippable: a tame horse is given its body armor", use(p, barding.copy(), horse) && AnimalGear.get(horse, false).getItem() == Items.STICK
                && AnimalGear.kept(horse, false).getItem() == Items.STICK && horse.getTotalArmorValue() == 5, horse.getTotalArmorValue());
        p.dismountRidingEntity();
        ItemStack saddle = with(Items.STICK, "{\"equippable\":{\"slot\":\"saddle\"," + on + "}}");
        check("equippable: a horse's saddle", use(p, saddle.copy(), horse) && horse.isHorseSaddled(), AnimalGear.get(horse, true));
        net.minecraft.entity.passive.EntityHorse other = new net.minecraft.entity.passive.EntityHorse(world);
        other.readFromNBT(horse.writeToNBT(new net.minecraft.nbt.NBTTagCompound()));
        check("equippable: both saved", other.isHorseSaddled() && AnimalGear.get(other, true).getItem() == Items.STICK
                && AnimalGear.get(other, false).getItem() == Items.STICK, "");
        net.minecraft.inventory.IInventory chest = new net.minecraft.inventory.InventoryBasic("x", false, 17);
        net.minecraft.inventory.ContainerHorseInventory gui = new net.minecraft.inventory.ContainerHorseInventory(p.inventory, chest, horse, p);
        String taken = "";
        for (ItemStack s : new ItemStack[] {saddle, new ItemStack(Items.SADDLE), barding, with(Items.SADDLE, "{\"!equippable\":{}}"), new ItemStack(Items.IRON_HORSE_ARMOR)}) {
            taken += (gui.getSlot(0).isItemValid(s) ? "s" : "-") + (gui.getSlot(1).isItemValid(s) ? "a " : "- ");
        }
        check("equippable: the horse's own slots take them", "s- s- -a -- -a ".equals(taken), taken);
        ItemStack iron = with(Items.IRON_HORSE_ARMOR, "{\"equippable\":{\"slot\":\"body\"}}");
        AnimalGear.set(horse, false, new ItemStack(Items.DIAMOND_HORSE_ARMOR));
        check("equippable: horse armor as ever", horse.getTotalArmorValue() == 11 && AnimalGear.kept(horse, false).isEmpty(), horse.getTotalArmorValue());
        AnimalGear.set(horse, false, with(Items.IRON_CHESTPLATE, "{\"equippable\":{\"slot\":\"body\"}}"));
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingHurtEvent(horse, net.minecraft.util.DamageSource.CACTUS, 12));
        check("equippable: a horse's armor wears", AnimalGear.get(horse, false).getItemDamage() == 3, AnimalGear.get(horse, false).getItemDamage());
        check("equippable: iron armor with the component", horse.isArmor(iron), "");
        horse.setDead();

        net.minecraft.entity.passive.EntityWolf wolf = spawn(new net.minecraft.entity.passive.EntityWolf(world), at);
        check("equippable: nothing for a wild wolf", !use(p, barding.copy(), wolf) && AnimalGear.get(wolf, false).isEmpty(), "");
        wolf.setTamed(true);
        wolf.setOwnerId(p.getUniqueID());
        check("equippable: a wolf's owner dresses it", use(p, barding.copy(), wolf) && !AnimalGear.get(wolf, false).isEmpty(), "");
        wolf.setDead();

        // Commands.
        String xyz = at.getX() + " " + at.getY() + " " + at.getZ();
        FunctionTests.run("summon minecraft:wolf " + xyz + " {Tags:[bcst_eq],NoAI:1b,equipment:{body:{id:\"minecraft:wolf_armor\",count:1,components:"
                + "{\"minecraft:equippable\":{slot:\"body\",asset_id:\"bcst:x\"}}},saddle:{id:\"minecraft:stick\",count:1}},drop_chances:{body:2.0f}}");
        net.minecraft.entity.passive.EntityWolf w = null;
        for (net.minecraft.entity.passive.EntityWolf e : world.getEntitiesWithinAABB(net.minecraft.entity.passive.EntityWolf.class, new net.minecraft.util.math.AxisAlignedBB(at).grow(3))) {
            w = e.getTags().contains("bcst_eq") ? e : w;
        }
        check("equippable: summoned in its gear", w != null && AnimalGear.get(w, true).getItem() == Items.STICK, w == null ? "" : AnimalGear.get(w, true));
        FunctionTests.run("item replace entity @e[tag=bcst_eq,limit=1] armor.body with minecraft:iron_ingot");
        check("equippable: /item armor.body", w != null && AnimalGear.get(w, false).getItem() == Items.IRON_INGOT, w == null ? "" : AnimalGear.get(w, false));
        FunctionTests.run("data merge entity @e[tag=bcst_eq,limit=1] {equipment:{body:{id:\"minecraft:gold_ingot\",count:1}}}");
        check("equippable: /data merge", w != null && AnimalGear.get(w, false).getItem() == Items.GOLD_INGOT, w == null ? "" : AnimalGear.get(w, false));
        check("equippable: /data reads it", FunctionTests.run("execute if data entity @e[tag=bcst_eq,limit=1] equipment.body{id:\"minecraft:gold_ingot\"}") == 1, "");
        FunctionTests.run("kill @e[tag=bcst_eq]");

        // Wear.
        p.inventory.clear();
        ItemStack plain = with(Items.IRON_CHESTPLATE, "{\"equippable\":{\"slot\":\"chest\",\"damage_on_hurt\":false}}");
        ItemStack tool = with(Items.IRON_PICKAXE, "{\"equippable\":{\"slot\":\"head\"}}");
        p.inventory.armorInventory.set(2, plain);
        p.inventory.armorInventory.set(3, tool);
        p.inventory.armorInventory.set(1, new ItemStack(Items.IRON_LEGGINGS));
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingHurtEvent(p, net.minecraft.util.DamageSource.CACTUS, 8));
        p.getEntityAttribute(net.minecraft.entity.SharedMonsterAttributes.ARMOR).setBaseValue(5); // armor's own comes with a tick
        net.minecraftforge.common.ISpecialArmor.ArmorProperties.applyArmor(p, p.inventory.armorInventory, net.minecraft.util.DamageSource.CACTUS, 8);
        p.getEntityAttribute(net.minecraft.entity.SharedMonsterAttributes.ARMOR).setBaseValue(0);
        check("equippable: damage_on_hurt", plain.getItemDamage() == 0 && tool.getItemDamage() == 2 && p.inventory.armorInventory.get(1).getItemDamage() > 0,
                plain.getItemDamage() + " " + tool.getItemDamage() + " " + p.inventory.armorInventory.get(1).getItemDamage());
        p.inventory.clear();
        p.capabilities.isCreativeMode = creative;
        clear(world, at);
    }

    private static void dispensers(net.minecraft.world.WorldServer world) {
        net.minecraft.util.math.BlockPos at = at(world).east(8);
        world.setBlockState(at, net.minecraft.init.Blocks.DISPENSER.getDefaultState().withProperty(net.minecraft.block.BlockDispenser.FACING, net.minecraft.util.EnumFacing.EAST));
        net.minecraft.tileentity.TileEntityDispenser d = (net.minecraft.tileentity.TileEntityDispenser) world.getTileEntity(at);
        java.lang.reflect.Method m = ObfuscationReflectionHelper.findMethod(net.minecraft.block.BlockDispenser.class, "func_176439_d", void.class,
                net.minecraft.world.World.class, net.minecraft.util.math.BlockPos.class);
        net.minecraft.entity.item.EntityArmorStand stand = new net.minecraft.entity.item.EntityArmorStand(world, at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
        stand.setNoGravity(true);
        world.spawnEntity(stand);
        String[][] cases = {
                {"iron_helmet", "{\"equippable\":{\"slot\":\"head\"}}", "y"}, {"iron_helmet", "{\"equippable\":{\"slot\":\"head\",\"dispensable\":false}}", ""},
                {"iron_helmet", "{\"!equippable\":{}}", ""}, {"iron_helmet", "{\"equippable\":{\"slot\":\"head\",\"allowed_entities\":\"player\"}}", ""},
                {"stick", "{\"equippable\":{\"slot\":\"head\"}}", ""}, {"stick", "{\"equippable\":{\"slot\":\"head\"},\"dispense_behavior\":\"minecraft:equipment\"}", "y"},
                {"stick", "{\"equippable\":{\"slot\":\"head\"},\"dispense_behavior\":[{\"type\":\"equip\"},{\"type\":\"drop_item\"}]}", "y"},
                {"iron_helmet", "{\"dispense_behavior\":\"default\"}", ""}, {"iron_helmet", "{}", "y"}};
        for (String[] c : cases) {
            clear(world, at);
            d.clear();
            stand.setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
            d.setInventorySlotContents(0, with(Item.getByNameOrId(c[0]), c[1]));
            try {
                m.invoke(net.minecraft.init.Blocks.DISPENSER, world, at);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            boolean on = !stand.getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty();
            check("equippable: dispensed " + c[0] + " " + c[1], on != c[2].isEmpty() && items(world, at).size() == (on ? 0 : 1) && d.isEmpty(), on + " " + items(world, at));
        }
        stand.setDead();
        net.minecraft.entity.passive.EntityPig pig = spawn(new net.minecraft.entity.passive.EntityPig(world), at.east());
        d.setInventorySlotContents(0, with(Items.SADDLE, "{\"equippable\":{\"slot\":\"saddle\"}}"));
        try {
            m.invoke(net.minecraft.init.Blocks.DISPENSER, world, at);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        check("equippable: a dispenser saddles a pig", pig.getSaddled(), "");
        pig.setDead();
        clear(world, at);
        world.setBlockToAir(at);
    }
}
