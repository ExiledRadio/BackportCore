package com.exiledradio.backportcore.worn;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.advancement.ModernTrigger;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.datapack.registry.DamageTypes;
import com.exiledradio.backportcore.structure.ModernNbt;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.exiledradio.backportcore.tag.Tags;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBehaviorDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.INpc;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityLlama;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.passive.HorseArmorType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemElytra;
import net.minecraft.item.ItemShield;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.play.server.SPacketCustomSound;
import net.minecraft.stats.StatList;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntitySelectors;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;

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
        return named(equippable.getString("slot"));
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

    /** @return whether {@code allowed_entities} (one type, a list of them or a tag) has the entity, or is not there */
    public static boolean allowed(NBTTagCompound own, Entity entity) {
        NBTBase a = own.getTag("allowed_entities");
        if (a == null) {
            return true;
        }
        if (a instanceof NBTTagList) {
            for (int i = 0; i < ((NBTTagList) a).tagCount(); i++) {
                if (is(((NBTTagList) a).getStringTagAt(i), entity)) {
                    return true;
                }
            }
            return false;
        }
        return is(((NBTTagString) a).getString(), entity);
    }

    private static boolean is(String type, Entity entity) {
        if (type.startsWith("#")) {
            return Tags.entityType(type.substring(1)).contains(entity);
        }
        String id = Components.full(type);
        if (entity instanceof EntityPlayer || id.equals(ModernNbt.todayEntity(entity))) {
            return entity instanceof EntityPlayer == id.equals("minecraft:player");
        }
        EntityEntry e = EntityTypeTag.legacy(id);
        return e != null && e.getEntityClass() == entity.getClass();
    }

    // ---- the slots by today's names: 1.12.2's six, body and saddle

    /** @return whether {@code entity} has the slot now ({@code canUseSlot}) */
    private static boolean has(EntityLivingBase entity, String slot) {
        boolean saddle = slot.equals("saddle");
        if (entity instanceof EntityPlayer) {
            return !saddle && !slot.equals("body");
        }
        if (entity instanceof EntityArmorStand) {
            EntityEquipmentSlot s = named(slot);
            int off = ObfuscationReflectionHelper.<Integer, EntityArmorStand>getPrivateValue(EntityArmorStand.class, (EntityArmorStand) entity,
                    "field_175442_bg");
            return s != null && (off & 1 << s.getSlotIndex()) == 0;
        }
        if (saddle && entity instanceof AbstractHorse && !(entity instanceof EntityHorse) && !(entity instanceof EntityLlama)) {
            return entity.isEntityAlive() && !entity.isChild() && ((AbstractHorse) entity).isTame();
        }
        return !(saddle && entity instanceof EntityPig) || entity.isEntityAlive() && !entity.isChild();
    }

    @Nullable
    private static EntityEquipmentSlot named(String slot) {
        for (EntityEquipmentSlot e : EntityEquipmentSlot.values()) {
            if (e.getName().equals(slot)) {
                return e;
            }
        }
        return null;
    }

    /** @return what is in a slot by today's name */
    public static ItemStack in(EntityLivingBase entity, String slot) {
        EntityEquipmentSlot s = named(slot);
        return s != null ? entity.getItemStackFromSlot(s) : AnimalGear.get(entity, slot.equals("saddle"));
    }

    private static void put(EntityLivingBase entity, String slot, ItemStack stack) {
        EntityEquipmentSlot s = named(slot);
        if (s != null) {
            entity.setItemStackToSlot(s, stack);
        } else {
            AnimalGear.set(entity, slot.equals("saddle"), stack);
        }
    }

    /** @return whether the entity may wear it in its slot ({@code isEquippableInSlot}) */
    private static boolean fits(EntityLivingBase entity, NBTTagCompound own) {
        String slot = own.getString("slot");
        return (named(slot) != null || slot.equals("body") || slot.equals("saddle")) && has(entity, slot) && allowed(own, entity);
    }

    /** Puts one of {@code stack} on, with its sound; it drops when a mob that has it dies. */
    private static void equip(EntityLivingBase entity, NBTTagCompound own, ItemStack one) {
        String slot = own.getString("slot");
        put(entity, slot, one);
        EntityEquipmentSlot s = named(slot);
        if (entity instanceof EntityLiving && s != null) {
            ((EntityLiving) entity).setDropChance(s, 2.0F);
        } else if (s == null) {
            AnimalGear.sure(entity, slot.equals("saddle"));
        }
        if (!entity.isSilent()) {
            play(entity, sound(own, "equip_sound", "minecraft:item.armor.equip_generic"));
        }
    }

    // ---- on other mobs

    /**
     * Head of {@code ItemStack.interactWithEntity} (P196), {@code equip_on_interact}: @return whether it went on
     * {@code target}, by 26.4's {@code Equippable.equipOnTarget}.
     */
    public static boolean interact(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        if (!stack.hasTagCompound()) {
            return false;
        }
        NBTTagCompound own = own(stack);
        if (own == null || !flag(own, "equip_on_interact", false) || !fits(target, own) || !in(target, own.getString("slot")).isEmpty()
                || !target.isEntityAlive()) {
            return false;
        }
        if (!player.world.isRemote) {
            equip(target, own, stack.splitStack(1));
        }
        return true;
    }

    /** Shears take off what {@code can_be_sheared}; a tame horse, llama or wolf is given its {@code body} item. */
    @SubscribeEvent
    public void onMob(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof EntityLiving) || !event.getTarget().isEntityAlive() || event.getEntityPlayer().isSpectator()) {
            return;
        }
        ItemStack held = event.getItemStack();
        EntityPlayer player = event.getEntityPlayer();
        EntityLiving target = (EntityLiving) event.getTarget();
        if (held.getItem() == Items.SHEARS ? shear(player, event.getHand(), held, target) : dress(player, held, target)) {
            event.setCancellationResult(EnumActionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    private static final String[] SLOTS = {"mainhand", "offhand", "feet", "legs", "chest", "head", "body", "saddle"};

    /** As 26.4's {@code Mob.attemptToShearEquipment}. */
    private static boolean shear(EntityPlayer player, EnumHand hand, ItemStack shears, EntityLiving target) {
        if (player.isSneaking() || target instanceof INpc
                || (target instanceof EntityWolf ? !player.getUniqueID().equals(((EntityWolf) target).getOwnerId()) : target.isBeingRidden())) {
            return false;
        }
        for (String slot : SLOTS) {
            ItemStack worn = in(target, slot);
            NBTTagCompound own = worn.isEmpty() || !worn.hasTagCompound() ? null : own(worn);
            if (own == null || !flag(own, "can_be_sheared", false) || !own.getString("slot").equals(slot)
                    || EnchantmentHelper.hasBindingCurse(worn) && !player.capabilities.isCreativeMode) {
                continue;
            }
            if (!player.world.isRemote) {
                ItemStack off = worn.copy();
                shears.damageItem(1, player);
                put(target, slot, ItemStack.EMPTY);
                target.entityDropItem(off, (float) target.getMountedYOffset());
                play(target, sound(own, "shearing_sound", "minecraft:item.shears.snip"));
                if (player instanceof EntityPlayerMP) {
                    ModernTrigger.INSTANCE.fire((EntityPlayerMP) player, "minecraft:player_sheared_equipment", i -> i.only("item", "entity")
                            && i.item("item", off) && i.entity("entity", target, (EntityPlayerMP) player));
                }
            }
            return true;
        }
        return false;
    }

    private static boolean dress(EntityPlayer player, ItemStack held, EntityLiving target) {
        if (held.isEmpty() || !held.hasTagCompound() || target.isChild()) {
            return false;
        }
        if (target instanceof EntityWolf ? !((EntityWolf) target).isTamed() || !player.getUniqueID().equals(((EntityWolf) target).getOwnerId())
                : !(target instanceof AbstractHorse) || !((AbstractHorse) target).isTame() || target.isBeingRidden() || player.isSneaking()) {
            return false;
        }
        NBTTagCompound own = own(held);
        if (own == null || !"body".equals(own.getString("slot")) || !fits(target, own) || !AnimalGear.get(target, false).isEmpty()) {
            return false;
        }
        if (!player.world.isRemote) {
            ItemStack one = held.copy();
            one.setCount(1);
            if (!player.capabilities.isCreativeMode) {
                held.shrink(1);
            }
            equip(target, own, one);
        }
        return true;
    }

    private static Method canEquip;

    /** Head of {@code EntityLiving.updateEquipmentIfNeeded} (P196): @return whether the item is done with */
    public static boolean pickUp(EntityLiving mob, EntityItem item) {
        ItemStack stack = item.getItem();
        NBTTagCompound own = stack.hasTagCompound() ? own(stack) : null;
        if (own == null) {
            return false;
        }
        String slot = own.getString("slot");
        if (!fits(mob, own)) {
            return true;
        }
        ItemStack worn = in(mob, slot);
        if (named(slot) != null && named(slot).getSlotType() == EntityEquipmentSlot.Type.HAND) {
            return false;
        }
        boolean better = worn.isEmpty() || named(slot) != null && better(stack, worn, named(slot));
        if (!better) {
            slot = "mainhand"; // no better than what it wears: for the hand, when that is empty
            worn = mob.getHeldItemMainhand();
        }
        try {
            if (canEquip == null) {
                canEquip = ObfuscationReflectionHelper.findMethod(EntityLiving.class, "func_175448_a", boolean.class, ItemStack.class);
            }
            if (!better && !worn.isEmpty() || !(Boolean) canEquip.invoke(mob, stack)) {
                return true;
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        if (!worn.isEmpty() && mob.getRNG().nextFloat() - 0.1F < chance(mob, named(slot))) {
            mob.entityDropItem(worn, 0.0F);
        }
        ItemStack taken = better ? stack.splitStack(1) : stack.splitStack(stack.getCount());
        if (better) {
            equip(mob, own, taken);
        } else {
            mob.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, taken);
            mob.setDropChance(EntityEquipmentSlot.MAINHAND, 2.0F);
        }
        mob.enablePersistence();
        mob.onItemPickup(item, taken.getCount());
        if (stack.isEmpty()) {
            item.setDead();
        } else {
            item.setItem(stack.copy());
        }
        return true;
    }

    private static float chance(EntityLiving mob, EntityEquipmentSlot slot) {
        float[] c = ObfuscationReflectionHelper.getPrivateValue(EntityLiving.class, mob,
                slot.getSlotType() == EntityEquipmentSlot.Type.HAND ? "field_82174_bp" : "field_184655_bs");
        return c[slot.getIndex()];
    }

    /** As 26.4's {@code Mob.compareArmor} and {@code canReplaceEqualItem}. */
    private static boolean better(ItemStack now, ItemStack worn, EntityEquipmentSlot slot) {
        if (EnchantmentHelper.hasBindingCurse(worn)) {
            return false;
        }
        for (String a : new String[] {SharedMonsterAttributes.ARMOR.getName(), SharedMonsterAttributes.ARMOR_TOUGHNESS.getName()}) {
            double x = sum(now, a, slot);
            double y = sum(worn, a, slot);
            if (x != y) {
                return x > y;
            }
        }
        int e = EnchantmentHelper.getEnchantments(now).size() - EnchantmentHelper.getEnchantments(worn).size();
        int d = now.getItemDamage() - worn.getItemDamage();
        return e != 0 ? e > 0 : d != 0 ? d < 0 : now.hasDisplayName() && !worn.hasDisplayName();
    }

    private static double sum(ItemStack s, String attribute, EntityEquipmentSlot slot) {
        double n = 0;
        for (AttributeModifier m : s.getAttributeModifiers(slot).get(attribute)) {
            n += m.getOperation() == 0 ? m.getAmount() : 0;
        }
        return n;
    }

    // ---- dispensers

    private static final IBehaviorDispenseItem DROP = new BehaviorDefaultDispenseItem();
    private static final IBehaviorDispenseItem WEAR = new BehaviorDefaultDispenseItem() {
        @Override
        protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
            return onto(source, stack) ? stack : super.dispenseStack(source, stack);
        }
    };

    /**
     * Head of {@code BlockDispenser.getBehavior} (P196): what a dispenser does with an item that has its own
     * {@code equippable} or {@code dispense_behavior}, or null for 1.12.2's. As in 26.4 only what is dispensed as
     * equipment goes on: armor, saddles, carpets and the like, else by {@code dispense_behavior}.
     */
    @Nullable
    public static IBehaviorDispenseItem behavior(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            return null;
        }
        JsonElement how = Components.value(stack, "minecraft:dispense_behavior");
        if (how != null) {
            if (how.isJsonPrimitive()) {
                String id = Components.full(how.getAsString());
                return id.equals("minecraft:equipment") ? WEAR : id.equals("minecraft:default") ? DROP : null;
            }
            if (how.isJsonArray()) {
                boolean wear = false;
                for (JsonElement e : how.getAsJsonArray()) {
                    String type = e.isJsonObject() && e.getAsJsonObject().has("type") ? Components.full(e.getAsJsonObject().get("type").getAsString()) : "";
                    wear |= type.equals("minecraft:equip");
                    if (!type.equals("minecraft:equip") && !type.equals("minecraft:drop_item") && !type.equals("minecraft:equip_sulfur_cube")) {
                        return null;
                    }
                }
                return wear ? WEAR : DROP;
            }
            return null;
        }
        boolean own = own(stack) != null;
        if (!own && !Components.removed(stack, ID)) {
            return null;
        }
        Item item = stack.getItem();
        if (BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(item) == ItemArmor.DISPENSER_BEHAVIOR) {
            return own ? WEAR : DROP;
        }
        return own && (item == Items.SADDLE || item instanceof ItemShield || item.getHorseArmorType(stack) != HorseArmorType.NONE
                || item == Item.getItemFromBlock(Blocks.CARPET)) ? WEAR : null;
    }

    /** Head of {@code ItemArmor.dispenseArmor} (P196), which a skull's and a pumpkin's behavior use: null for 1.12.2's own. */
    @Nullable
    public static ItemStack dispenseArmor(IBlockSource source, ItemStack stack) {
        if (!stack.hasTagCompound() || own(stack) == null && !Components.removed(stack, ID)) {
            return null;
        }
        return onto(source, stack) ? stack : ItemStack.EMPTY;
    }

    private static boolean onto(IBlockSource source, ItemStack stack) {
        NBTTagCompound own = own(stack);
        if (own == null && !Components.removed(stack, ID)) {
            return !ItemArmor.dispenseArmor(source, stack).isEmpty();
        }
        if (own == null || !flag(own, "dispensable", true)) {
            return false;
        }
        BlockPos pos = source.getBlockPos().offset(source.getBlockState().getValue(BlockDispenser.FACING));
        for (EntityLivingBase e : source.getWorld().getEntitiesWithinAABB(EntityLivingBase.class, new AxisAlignedBB(pos), EntitySelectors.NOT_SPECTATING)) {
            String slot = own.getString("slot");
            if (!e.isEntityAlive() || !fits(e, own) || !in(e, slot).isEmpty() || !takes(e, slot)) {
                continue;
            }
            equip(e, own, stack.splitStack(1));
            if (e instanceof EntityLiving) {
                ((EntityLiving) e).enablePersistence();
            }
            return true;
        }
        return false;
    }

    /** {@code canDispenserEquipIntoSlot}. */
    private static boolean takes(EntityLivingBase e, String slot) {
        boolean animal = slot.equals("body") || slot.equals("saddle");
        return !(e instanceof EntityLiving) || ((EntityLiving) e).canPickUpLoot() || animal && e instanceof AbstractHorse && ((AbstractHorse) e).isTame()
                || slot.equals("saddle") && e instanceof EntityPig;
    }

    // ---- a horse's own slots

    /** P196, where {@code AbstractHorse} and its container test for a saddle: the item the stack counts as. */
    public static Item saddle(Item item, ItemStack stack, AbstractHorse horse) {
        if (!stack.hasTagCompound()) {
            return item;
        }
        NBTTagCompound own = own(stack);
        if (own != null) {
            return "saddle".equals(own.getString("slot")) && fits(horse, own) ? Items.SADDLE : Items.AIR;
        }
        return item == Items.SADDLE && Components.removed(stack, ID) ? Items.AIR : item;
    }

    /** Head of {@code isArmor} of the horse and the llama (P196): 1 for armor, 0 for none, -1 for 1.12.2's answer. */
    public static int armor(AbstractHorse horse, ItemStack stack) {
        if (!stack.hasTagCompound()) {
            return -1;
        }
        NBTTagCompound own = own(stack);
        if (own != null) {
            return "body".equals(own.getString("slot")) && fits(horse, own) ? 1 : 0;
        }
        return Components.removed(stack, ID) ? 0 : -1;
    }

    /** Head of {@code Item.isValidArmor} (P196): @return whether the stack is not for {@code entity} ({@code allowed_entities}) */
    public static boolean barred(ItemStack stack, @Nullable Entity entity) {
        NBTTagCompound own = entity == null || !stack.hasTagCompound() ? null : own(stack);
        return own != null && !allowed(own, entity);
    }

    // ---- wear

    /** {@code damage_on_hurt}: what is worn and no 1.12.2 armor wears out as armor does; a horse's and a wolf's body armor too. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void hurt(LivingHurtEvent event) {
        EntityLivingBase e = event.getEntityLiving();
        if (e.world.isRemote || event.getAmount() <= 0 || event.getSource().isUnblockable()) {
            return;
        }
        int amount = (int) Math.max(1.0F, event.getAmount() / 4.0F);
        if (e instanceof EntityPlayer) {
            for (ItemStack s : ((EntityPlayer) e).inventory.armorInventory) {
                if (!s.isEmpty() && s.hasTagCompound() && !(s.getItem() instanceof ItemArmor) && own(s) != null && wears(s, event.getSource())) {
                    s.damageItem(amount, e);
                }
            }
        } else if (e instanceof EntityHorse || e instanceof EntityWolf) {
            ItemStack s = AnimalGear.get(e, false);
            if (!s.isEmpty() && s.hasTagCompound() && own(s) != null && s.isItemStackDamageable() && wears(s, event.getSource())) {
                AnimalGear.wear(e, amount);
            }
        }
    }

    private static boolean wears(ItemStack s, DamageSource source) {
        NBTTagCompound own = own(s);
        if (own == null ? Components.removed(s, ID) : !flag(own, "damage_on_hurt", true)) {
            return false;
        }
        JsonElement r = Components.value(s, "minecraft:damage_resistant");
        JsonElement t = r == null || !r.isJsonObject() ? null : r.getAsJsonObject().get("types");
        for (JsonElement e : t == null ? new JsonArray() : list(t)) {
            String id = e.getAsString();
            if (id.startsWith("#") ? DamageTypes.is(source, Components.full(id.substring(1))) : Components.full(id).equals(DamageTypes.of(source))) {
                return false;
            }
        }
        return true;
    }

    private static JsonArray list(JsonElement e) {
        if (e.isJsonArray()) {
            return e.getAsJsonArray();
        }
        JsonArray a = new JsonArray();
        a.add(e);
        return a;
    }

    /**
     * P196, in Forge's {@code ArmorProperties.applyArmor}, the stack that {@code stack.damageItem} is called on.
     *
     * @return the stack, or the empty one, which {@code damageItem} does nothing to, for a stack that this source does not
     *         wear out. An amount of 0 would not do: a mod that redirects the call may work out its own amount.
     */
    public static ItemStack worn(ItemStack stack, DamageSource source) {
        return !stack.hasTagCompound() || wears(stack, source) ? stack : ItemStack.EMPTY;
    }

    // ---- gliding

    /**
     * P196, for the chest's stack where a fall may become a glide: the stack to glide with, from any slot its
     * {@code equippable} names ({@code LivingEntity.canGlideUsing}); of several a random one, which wears.
     */
    public static ItemStack gliding(ItemStack chest, EntityLivingBase entity) {
        List<ItemStack> found = new ArrayList<>(1);
        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            ItemStack s = slot == EntityEquipmentSlot.CHEST ? chest : entity.getItemStackFromSlot(slot);
            if (elytra(s.getItem(), s) != Items.ELYTRA || !ItemElytra.isUsable(s)) {
                continue;
            }
            NBTTagCompound own = s.hasTagCompound() ? own(s) : null;
            if (own != null ? slot(own) == slot : slot != EntityEquipmentSlot.MAINHAND && EntityLiving.getSlotForItemStack(s) == slot) {
                found.add(s);
            }
        }
        if (found.isEmpty()) {
            return chest.hasTagCompound() && (own(chest) != null || Components.removed(chest, ID) || Components.kept(chest, GLIDER) != null)
                    ? ItemStack.EMPTY : chest;
        }
        return found.get(found.size() == 1 ? 0 : entity.getRNG().nextInt(found.size()));
    }

    private static final Map<Class<?>, Boolean> USED = new ConcurrentHashMap<>();

    /** @return whether a right click does something of the item's own (armor only puts itself on) */
    private static boolean hasUse(Item item) {
        if (item instanceof ItemArmor || item instanceof ItemElytra) {
            return false;
        }
        return USED.computeIfAbsent(item.getClass(), c -> {
            for (Class<?> k = c; k != null && k != Item.class; k = k.getSuperclass()) {
                for (Method m : k.getDeclaredMethods()) {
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
        EnumActionResult r = not || !flag(own, "swappable", true) || !allowed(own, event.getEntityPlayer()) ? EnumActionResult.PASS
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
            play(player, sound(own, "equip_sound", "minecraft:item.armor.equip_generic"));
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

    private static String sound(NBTTagCompound own, String key, String or) {
        NBTBase s = own.getTag(key);
        return s == null ? or : Components.full(s instanceof NBTTagCompound ? ((NBTTagCompound) s).getString("sound_id") : ((NBTTagString) s).getString());
    }

    /** A sound of the entity's, which may be one only a resource pack has. */
    private static void play(EntityLivingBase e, String id) {
        if (id.equals("minecraft:item.shears.snip") && !SoundEvent.REGISTRY.containsKey(new ResourceLocation(id))) {
            id = "minecraft:entity.sheep.shear"; // what 1.12.2's shears sound like
        }
        if (e.getServer() != null) {
            e.getServer().getPlayerList().sendToAllNearExcept(null, e.posX, e.posY, e.posZ, 16, e.world.provider.getDimension(),
                    new SPacketCustomSound(id, e.getSoundCategory(), e.posX, e.posY, e.posZ, 1, 1));
        }
    }
}
