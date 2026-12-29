package com.exiledradio.backportcore.worn;

import java.util.UUID;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.attachment.AttachmentType;
import com.exiledradio.backportcore.attachment.Attachments;
import com.exiledradio.backportcore.attachment.NbtCodec;
import com.exiledradio.backportcore.attachment.SyncMode;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Today's {@code body} and {@code saddle} slots, which every mob has. A horse's and a llama's are in its chest and a
 * pig's saddle is its flag, as ever; whatever those cannot hold is kept here, with a copy of any stack that has its own
 * {@code equippable}, which the clients need to draw it.
 *
 * @since 1.9.0
 */
public final class AnimalGear {

    public static final String ID = "backportcore:animal_gear";
    private static final UUID HORSE_ARMOR = UUID.fromString("556E1665-8B10-40C8-8F9D-CF9B1667F295");

    private static final float CHANCE = 0.085F;

    /** What one mob wears. Never changed in place. */
    public static final class Gear {
        final ItemStack body;
        final ItemStack saddle;
        /** {@code drop_chances}: above 1 it always drops, whole. */
        final float bodyDrop;
        final float saddleDrop;

        Gear(ItemStack body, ItemStack saddle, float bodyDrop, float saddleDrop) {
            this.body = body;
            this.saddle = saddle;
            this.bodyDrop = bodyDrop;
            this.saddleDrop = saddleDrop;
        }
    }

    private static final AttachmentType<Gear> GEAR = Attachments.register(new ResourceLocation(ID), AttachmentType.builder(
            () -> new Gear(ItemStack.EMPTY, ItemStack.EMPTY, CHANCE, CHANCE), NbtCodec.of(g -> {
                NBTTagCompound t = new NBTTagCompound();
                if (!g.body.isEmpty()) {
                    t.setTag("body", g.body.writeToNBT(new NBTTagCompound()));
                    t.setFloat("bodyDrop", g.bodyDrop);
                }
                if (!g.saddle.isEmpty()) {
                    t.setTag("saddle", g.saddle.writeToNBT(new NBTTagCompound()));
                    t.setFloat("saddleDrop", g.saddleDrop);
                }
                return t;
            }, n -> read((NBTTagCompound) n)))
            .sync(SyncMode.TRACKING));

    private static Gear read(NBTTagCompound t) {
        return new Gear(new ItemStack(t.getCompoundTag("body")), new ItemStack(t.getCompoundTag("saddle")),
                t.hasKey("bodyDrop", 99) ? t.getFloat("bodyDrop") : CHANCE, t.hasKey("saddleDrop", 99) ? t.getFloat("saddleDrop") : CHANCE);
    }

    private AnimalGear() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new Drops());
    }

    private static boolean inChest(EntityLivingBase e, boolean saddle) {
        return e instanceof AbstractHorse && (saddle ? ((AbstractHorse) e).canBeSaddled() : ((AbstractHorse) e).wearsArmor());
    }

    @Nullable
    private static IInventory chest(AbstractHorse h) {
        return ObfuscationReflectionHelper.getPrivateValue(AbstractHorse.class, h, "field_110296_bG");
    }

    /** @return what is kept here: all a client knows of a horse's saddle or a llama's decor */
    public static ItemStack kept(EntityLivingBase e, boolean saddle) {
        Gear g = GEAR.getExisting(e);
        return g == null ? ItemStack.EMPTY : saddle ? g.saddle : g.body;
    }

    /** @return what {@code e} wears on its body or as its saddle */
    public static ItemStack get(EntityLivingBase e, boolean saddle) {
        if (!e.world.isRemote && inChest(e, saddle)) {
            IInventory chest = chest((AbstractHorse) e);
            return chest == null ? ItemStack.EMPTY : chest.getStackInSlot(saddle ? 0 : 1);
        }
        ItemStack s = kept(e, saddle);
        if (saddle && e instanceof EntityPig) {
            return !((EntityPig) e).getSaddled() ? ItemStack.EMPTY : s.isEmpty() ? new ItemStack(Items.SADDLE) : s;
        }
        return s;
    }

    /** Puts {@code stack} in the slot; server side. */
    public static void set(EntityLivingBase e, boolean saddle, ItemStack stack) {
        if (inChest(e, saddle)) {
            IInventory chest = chest((AbstractHorse) e);
            if (chest != null) {
                // The component's sound is the only one.
                boolean silent = e.isSilent();
                e.setSilent(true);
                chest.setInventorySlotContents(saddle ? 0 : 1, stack);
                e.setSilent(silent);
            }
            return;
        }
        if (saddle && e instanceof EntityPig) {
            ((EntityPig) e).setSaddled(!stack.isEmpty());
        }
        keep(e, saddle, stack);
    }

    private static void keep(EntityLivingBase e, boolean saddle, ItemStack stack) {
        ItemStack was = kept(e, saddle);
        if (ItemStack.areItemStacksEqual(was, stack)) {
            return;
        }
        modifiers(e, was, saddle, false);
        modifiers(e, stack, saddle, true);
        ItemStack other = kept(e, !saddle);
        if (stack.isEmpty() && other.isEmpty()) {
            GEAR.remove(e);
        } else {
            Gear g = GEAR.getExisting(e);
            float body = g == null ? CHANCE : g.bodyDrop;
            float back = g == null ? CHANCE : g.saddleDrop;
            GEAR.set(e, saddle ? new Gear(other, stack.copy(), body, stack.isEmpty() ? CHANCE : back)
                    : new Gear(stack.copy(), other, stack.isEmpty() ? CHANCE : body, back));
        }
    }

    /** What was put on by hand, by a dispenser or picked up always drops. */
    static void sure(EntityLivingBase e, boolean saddle) {
        Gear g = GEAR.getExisting(e);
        if (g != null) {
            GEAR.set(e, new Gear(g.body, g.saddle, saddle ? g.bodyDrop : 2, saddle ? 2 : g.saddleDrop));
        }
    }

    /** End of {@code AbstractHorse.updateHorseSlots} (P196): the clients learn what has its own {@code equippable}. */
    public static void changed(AbstractHorse h) {
        if (h.world.isRemote || Attachments.holder(h) == null) {
            return;
        }
        for (boolean saddle : new boolean[] {false, true}) {
            if (inChest(h, saddle)) {
                ItemStack s = get(h, saddle);
                keep(h, saddle, !s.isEmpty() && s.hasTagCompound() && Equippables.own(s) != null ? s : ItemStack.EMPTY);
            }
        }
    }

    /** The horse's armor bonus is the item's; modifiers of the stack's own are in its place, as in today's game. Called from P196. */
    public static void armored(EntityHorse h) {
        ItemStack s = h.world.isRemote ? ItemStack.EMPTY : get(h, false);
        if (!s.isEmpty() && s.hasTagCompound() && Equippables.own(s) != null && s.getTagCompound().hasKey("AttributeModifiers", 9)) {
            h.getEntityAttribute(SharedMonsterAttributes.ARMOR).removeModifier(HORSE_ARMOR);
        }
    }

    /** {@code attribute_modifiers} of the {@code body} (kept under 1.12.2's {@code chest}), {@code saddle} and {@code any} groups. */
    private static void modifiers(EntityLivingBase e, ItemStack s, boolean saddle, boolean on) {
        if (s.isEmpty() || !s.hasTagCompound()) {
            return;
        }
        NBTTagList l = s.getTagCompound().getTagList("AttributeModifiers", 10);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound n = l.getCompoundTagAt(i);
            if (n.hasKey("Slot", 8) && !n.getString("Slot").equals(saddle ? "saddle" : "chest")) {
                continue;
            }
            IAttributeInstance a = e.getAttributeMap().getAttributeInstanceByName(n.getString("AttributeName"));
            AttributeModifier m = SharedMonsterAttributes.readAttributeModifierFromNBT(n);
            if (a != null && m != null) {
                a.removeModifier(m.getID());
                if (on) {
                    a.applyModifier(m);
                }
            }
        }
    }

    /** Around a live entity's {@code readFromNBT} ({@code /data merge entity}): the gear it read counts and is sent. */
    public static void reread(Entity entity, Runnable read) {
        EntityLivingBase e = entity instanceof EntityLiving ? (EntityLivingBase) entity : null;
        Gear was = e == null ? null : GEAR.getExisting(e);
        read.run();
        Gear now = e == null ? null : GEAR.getExisting(e);
        for (boolean saddle : new boolean[] {false, true}) {
            if (was != null) {
                modifiers(e, saddle ? was.saddle : was.body, saddle, false);
            }
            if (now != null) {
                modifiers(e, saddle ? now.saddle : now.body, saddle, true);
            }
        }
        if (now != null) {
            GEAR.markChanged(e);
        } else if (was != null) {
            GEAR.set(e, was); // so that the clients hear of its going
            GEAR.remove(e);
        }
    }

    /** Takes durability off what is on the body ({@code damage_on_hurt}). */
    static void wear(EntityLivingBase e, int amount) {
        ItemStack s = get(e, false).copy();
        s.damageItem(amount, e);
        set(e, false, s);
    }

    private static final class Drops {

        /** A mob that came with its gear in its NBT: the attribute modifiers are not on it yet. */
        @SubscribeEvent
        public void join(EntityJoinWorldEvent event) {
            if (event.getWorld().isRemote || !(event.getEntity() instanceof EntityLiving)) {
                return;
            }
            EntityLivingBase e = (EntityLivingBase) event.getEntity();
            if (GEAR.getExisting(e) != null) {
                modifiers(e, kept(e, false), false, true);
                modifiers(e, kept(e, true), true, true);
            }
        }

        /** As 26.4's {@code Mob.dropCustomDeathLoot}; a horse's own slots are its chest's to drop. */
        @SubscribeEvent
        public void drop(LivingDropsEvent event) {
            EntityLivingBase e = event.getEntityLiving();
            Gear g = GEAR.getExisting(e);
            if (g == null || !(e instanceof EntityLiving) || e.world.isRemote || !e.world.getGameRules().getBoolean("doMobLoot")) {
                return;
            }
            for (boolean saddle : new boolean[] {false, true}) {
                ItemStack s = kept(e, saddle).isEmpty() ? ItemStack.EMPTY : get(e, saddle).copy();
                if (inChest(e, saddle) || s.isEmpty()) {
                    continue;
                }
                float chance = saddle ? g.saddleDrop : g.bodyDrop;
                set(e, saddle, ItemStack.EMPTY); // a pig would drop a plain saddle as well
                if (e.isChild() || EnchantmentHelper.hasVanishingCurse(s) || !event.isRecentlyHit() && chance <= 1 || e.getRNG().nextFloat() >= chance) {
                    continue;
                }
                if (chance <= 1 && s.isItemStackDamageable()) {
                    s.setItemDamage(s.getMaxDamage() - e.getRNG().nextInt(1 + e.getRNG().nextInt(Math.max(s.getMaxDamage() - 3, 1))));
                }
                EntityItem i = new EntityItem(e.world, e.posX, e.posY, e.posZ, s);
                i.setDefaultPickupDelay();
                event.getDrops().add(i);
            }
        }
    }

    /** @return the saved form of what an entity's NBT keeps here, or null */
    @Nullable
    public static NBTTagCompound saved(NBTTagCompound entity) {
        NBTTagCompound t = entity.getCompoundTag("ForgeCaps").getCompoundTag(Attachments.KEY.toString()).getCompoundTag(ID);
        return t.isEmpty() ? null : t;
    }

    /** Puts a 1.12.2 stack's NBT in an entity's NBT as the mob's {@code body} or {@code saddle}. */
    public static void save(NBTTagCompound entity, String slot, NBTTagCompound stack, float chance) {
        NBTTagCompound caps = entity.getCompoundTag("ForgeCaps");
        NBTTagCompound all = caps.getCompoundTag(Attachments.KEY.toString());
        NBTTagCompound gear = all.getCompoundTag(ID);
        gear.setTag(slot, stack.copy());
        gear.setFloat(slot + "Drop", chance);
        all.setTag(ID, gear);
        caps.setTag(Attachments.KEY.toString(), all);
        entity.setTag("ForgeCaps", caps);
    }
}
