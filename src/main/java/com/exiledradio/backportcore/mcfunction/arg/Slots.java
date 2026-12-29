package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.worn.AnimalGear;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

/**
 * Today's slot names ({@code container.5}, {@code hotbar.*}, {@code armor.head}, {@code weapon.offhand},
 * {@code enderchest.3}, {@code horse.saddle}, {@code villager.2}, {@code player.cursor}, {@code contents}...) on 1.12.2's
 * inventories, for {@code execute if items}, {@code /item} and {@code /loot}.
 *
 * @since 1.9.0
 */
public final class Slots {

    private Slots() {
    }

    /** One slot of one holder. */
    public interface Slot {
        ItemStack get();

        /** @return false when the slot cannot hold it */
        boolean set(ItemStack stack);
    }

    /** A parsed slot name: a family and an index, or {@code -1} for {@code *}. */
    public static final class Range {
        public final String family;
        public final int index;
        public final String text;

        Range(String family, int index, String text) {
            this.family = family;
            this.index = index;
            this.text = text;
        }

        public boolean single() {
            return index >= 0 || !family.endsWith("*") && sized(family) == 1;
        }

        @Override
        public String toString() {
            return text;
        }
    }

    private static int sized(String family) {
        switch (family) {
            case "container":
                return 54;
            case "hotbar":
                return 9;
            case "inventory":
            case "enderchest":
                return 27;
            case "horse":
                return 15;
            case "villager":
                return 8;
            case "player.crafting":
                return 4;
            default:
                return 1;
        }
    }

    private static final String[] NAMED = {"weapon", "weapon.mainhand", "weapon.offhand", "armor.head", "armor.chest", "armor.legs", "armor.feet",
            "armor.body", "horse.saddle", "horse.chest", "horse.armor", "player.cursor", "contents", "saddle"};
    private static final String[] INDEXED = {"container", "hotbar", "inventory", "enderchest", "horse", "villager", "player.crafting"};

    public static ArgumentType<Range> range(boolean wildcards) {
        return r -> {
            int start = r.getCursor();
            while (r.canRead() && (Character.isLetterOrDigit(r.peek()) || r.peek() == '.' || r.peek() == '_' || r.peek() == '*')) {
                r.skip();
            }
            String text = r.getString().substring(start, r.getCursor());
            for (String n : NAMED) {
                if (n.equals(text)) {
                    return new Range(n, -1, text);
                }
            }
            int dot = text.lastIndexOf('.');
            if (dot > 0) {
                String family = text.substring(0, dot);
                String rest = text.substring(dot + 1);
                for (String f : INDEXED) {
                    if (f.equals(family)) {
                        if (rest.equals("*") && wildcards) {
                            return new Range(family, -1, text);
                        }
                        try {
                            int i = Integer.parseInt(rest);
                            if (i >= 0 && i < sized(family)) {
                                return new Range(family, i, text);
                            }
                        } catch (NumberFormatException ignored) {
                            // Not a number, so not a slot of this family.
                        }
                    }
                }
                if (wildcards && rest.equals("*") && (family.equals("armor") || family.equals("weapon"))) {
                    return new Range(family + ".*", -1, text);
                }
            }
            r.setCursor(start);
            throw Errors.dynamic("Unknown slot '%s'").createWithContext(r, text);
        };
    }

    /** Every slot of the family a slot belongs to ({@code container.3} gives {@code container.*}); a named slot is itself. */
    public static Range family(Range r) {
        return isIndexed(r.family) ? new Range(r.family, -1, r.family + ".*") : r;
    }

    public static Range range(CommandContext<Source> ctx, String name) {
        return ctx.getArgument(name, Range.class);
    }

    // ---- holders

    public static List<Slot> of(Entity e, Range range) {
        List<Slot> out = new ArrayList<Slot>();
        if (range.index >= 0) {
            Slot s = entitySlot(e, range.family, range.index);
            if (s != null) {
                out.add(s);
            }
            return out;
        }
        String f = range.family;
        if (f.equals("armor.*")) {
            for (String n : new String[] {"armor.head", "armor.chest", "armor.legs", "armor.feet"}) {
                add(out, entitySlot(e, n, 0));
            }
        } else if (f.equals("weapon.*")) {
            add(out, entitySlot(e, "weapon.mainhand", 0));
            add(out, entitySlot(e, "weapon.offhand", 0));
        } else if (isIndexed(f)) {
            for (int i = 0; i < sized(f); i++) {
                add(out, entitySlot(e, f, i));
            }
        } else {
            add(out, entitySlot(e, f, 0));
        }
        return out;
    }

    public static List<Slot> of(TileEntity te, Range range) {
        List<Slot> out = new ArrayList<Slot>();
        if (!(te instanceof IInventory) || !range.family.equals("container")) {
            return out;
        }
        IInventory inv = (IInventory) te;
        if (range.index >= 0) {
            add(out, inventory(inv, range.index));
        } else {
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                add(out, inventory(inv, i));
            }
        }
        return out;
    }

    private static boolean isIndexed(String f) {
        for (String n : INDEXED) {
            if (n.equals(f)) {
                return true;
            }
        }
        return false;
    }

    private static void add(List<Slot> out, Slot s) {
        if (s != null) {
            out.add(s);
        }
    }

    private static Slot inventory(IInventory inv, int i) {
        if (i < 0 || i >= inv.getSizeInventory()) {
            return null;
        }
        return new Slot() {
            @Override
            public ItemStack get() {
                return inv.getStackInSlot(i);
            }

            @Override
            public boolean set(ItemStack stack) {
                if (!stack.isEmpty() && !inv.isItemValidForSlot(i, stack)) {
                    return false;
                }
                inv.setInventorySlotContents(i, stack);
                inv.markDirty();
                return true;
            }
        };
    }

    private static Slot equipment(EntityLivingBase e, EntityEquipmentSlot slot) {
        return new Slot() {
            @Override
            public ItemStack get() {
                return e.getItemStackFromSlot(slot);
            }

            @Override
            public boolean set(ItemStack stack) {
                e.setItemStackToSlot(slot, stack);
                return true;
            }
        };
    }

    private static Slot entitySlot(Entity e, String family, int i) {
        if (family.startsWith("weapon") || family.startsWith("armor.") || family.equals("saddle")) {
            return worn(e, family);
        }
        if (e instanceof EntityPlayer) {
            return ofPlayer((EntityPlayer) e, family, i);
        }
        if (e instanceof EntityItem && family.equals("contents")) {
            EntityItem item = (EntityItem) e;
            return new Slot() {
                @Override
                public ItemStack get() {
                    return item.getItem();
                }

                @Override
                public boolean set(ItemStack stack) {
                    if (stack.isEmpty()) {
                        item.setDead();
                    } else {
                        item.setItem(stack);
                    }
                    return true;
                }
            };
        }
        if (e instanceof EntityVillager && family.equals("villager")) {
            return inventory(((EntityVillager) e).getVillagerInventory(), i);
        }
        if (e instanceof AbstractHorse) {
            AbstractHorse h = (AbstractHorse) e;
            switch (family) {
                case "horse.saddle":
                    return horseChest(h, 0);
                case "horse.armor":
                    return horseChest(h, 1);
                case "horse":
                    return horseChest(h, 2 + i);
                default:
                    break;
            }
        }
        if (e instanceof IInventory && family.equals("container")) {
            return inventory((IInventory) e, i);
        }
        return null;
    }

    /** Hands, armor and the saddle. */
    @Nullable
    private static Slot worn(Entity e, String family) {
        if (!(e instanceof EntityLivingBase)) {
            return null;
        }
        EntityLivingBase l = (EntityLivingBase) e;
        switch (family) {
            case "weapon":
            case "weapon.mainhand":
                return equipment(l, EntityEquipmentSlot.MAINHAND);
            case "weapon.offhand":
                return equipment(l, EntityEquipmentSlot.OFFHAND);
            case "armor.head":
                return equipment(l, EntityEquipmentSlot.HEAD);
            case "armor.chest":
                return equipment(l, EntityEquipmentSlot.CHEST);
            case "armor.legs":
                return equipment(l, EntityEquipmentSlot.LEGS);
            case "armor.feet":
                return equipment(l, EntityEquipmentSlot.FEET);
            case "armor.body":
                return gear(l, false);
            case "saddle":
                return gear(l, true);
            default:
                return null;
        }
    }

    /** A player's inventory, ender chest, cursor and crafting grid. */
    @Nullable
    private static Slot ofPlayer(EntityPlayer p, String family, int i) {
        switch (family) {
            case "container":
                return i < 36 ? inventory(p.inventory, i) : null;
            case "hotbar":
                return inventory(p.inventory, i);
            case "inventory":
                return inventory(p.inventory, 9 + i);
            case "enderchest":
                return inventory(p.getInventoryEnderChest(), i);
            case "player.cursor":
                return new Slot() {
                    @Override
                    public ItemStack get() {
                        return p.inventory.getItemStack();
                    }

                    @Override
                    public boolean set(ItemStack stack) {
                        p.inventory.setItemStack(stack);
                        if (p instanceof EntityPlayerMP) {
                            ((EntityPlayerMP) p).updateHeldItem();
                        }
                        return true;
                    }
                };
            case "player.crafting":
                return inventory(p.inventoryContainer.getSlot(1 + i).inventory, p.inventoryContainer.getSlot(1 + i).getSlotIndex());
            default:
                return null;
        }
    }

    /** {@code armor.body} and {@code saddle}, which every mob has. */
    private static Slot gear(EntityLivingBase l, boolean saddle) {
        if (l instanceof EntityPlayer || l instanceof EntityArmorStand) {
            return null;
        }
        return new Slot() {
            @Override
            public ItemStack get() {
                return AnimalGear.get(l, saddle);
            }

            @Override
            public boolean set(ItemStack stack) {
                AnimalGear.set(l, saddle, stack);
                return true;
            }
        };
    }

    private static Slot horseChest(AbstractHorse h, int i) {
        try {
            IInventory chest = ObfuscationReflectionHelper.getPrivateValue(AbstractHorse.class, h, "field_110296_bG");
            return chest == null ? null : inventory(chest, i);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
