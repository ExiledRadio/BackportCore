package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.boat.BoatWood;
import com.exiledradio.backportcore.boat.ItemWoodBoat;
import com.exiledradio.backportcore.supply.SuppliedBlocks;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemDoor;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemRecord;
import net.minecraft.item.ItemSeeds;
import net.minecraft.item.ItemShears;
import net.minecraft.item.ItemShield;
import net.minecraft.item.ItemSign;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;

/**
 * The vanilla 1.12.2 item nearest to one a client does not know: a block's nearest block, else an item used the same way.
 *
 * @since 1.9.0
 */
final class NearestItems {

    private NearestItems() {
    }

    /** @return {item number, damage} */
    static int[] of(Item item, int damage) {
        ItemStack near = ItemStack.EMPTY;
        try {
            near = pick(item, damage);
        } catch (RuntimeException e) {
            // An item that asks more of its stack than there is: by its stack size.
        }
        if (near.isEmpty()) {
            near = plain(item.getItemStackLimit(new ItemStack(item, 1, damage)));
        }
        return new int[] {Item.getIdFromItem(near.getItem()), near.getMetadata()};
    }

    /** An item that does nothing when used, of the same stack size: the client's own idea of stacking stays right. */
    private static ItemStack plain(int size) {
        return new ItemStack(size == 1 ? Items.IRON_HORSE_ARMOR : size <= 16 ? Items.BUCKET : Items.PAPER);
    }

    private static ItemStack pick(Item item, int damage) {
        if (item instanceof ItemWoodBoat) {
            return new ItemStack(boat(((ItemWoodBoat) item).wood()));
        }
        Block block = Block.getBlockFromItem(item);
        String name = item.getRegistryName() == null ? "" : item.getRegistryName().getPath();
        if (block == Blocks.AIR && (item instanceof ItemDoor || item instanceof ItemSign || item.getRegistryName() != null)) {
            Block own = SuppliedBlocks.block(name);
            block = own == null ? Blocks.AIR : own;
        }
        if (block != Blocks.AIR) {
            IBlockState state = block.getDefaultState();
            if (item instanceof ItemBlock) {
                state = block.getStateFromMeta(item.getMetadata(damage) & 15);
            }
            return block(NearestBlocks.of(state));
        }
        if (item instanceof ItemSword) {
            return new ItemStack(tool(((ItemSword) item).getToolMaterialName(), Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD,
                    Items.GOLDEN_SWORD, Items.DIAMOND_SWORD));
        }
        if (item instanceof ItemPickaxe) {
            return new ItemStack(tool(((ItemPickaxe) item).getToolMaterialName(), Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE,
                    Items.GOLDEN_PICKAXE, Items.DIAMOND_PICKAXE));
        }
        if (item instanceof ItemAxe) {
            return new ItemStack(tool(((ItemAxe) item).getToolMaterialName(), Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE, Items.GOLDEN_AXE,
                    Items.DIAMOND_AXE));
        }
        if (item instanceof ItemSpade) {
            return new ItemStack(tool(((ItemSpade) item).getToolMaterialName(), Items.WOODEN_SHOVEL, Items.STONE_SHOVEL, Items.IRON_SHOVEL,
                    Items.GOLDEN_SHOVEL, Items.DIAMOND_SHOVEL));
        }
        if (item instanceof ItemHoe) {
            return new ItemStack(tool(((ItemHoe) item).getMaterialName(), Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE, Items.GOLDEN_HOE,
                    Items.DIAMOND_HOE));
        }
        if (item instanceof ItemArmor) {
            return new ItemStack(armor(((ItemArmor) item).armorType, ((ItemArmor) item).getArmorMaterial()));
        }
        if (item instanceof ItemBow) {
            return new ItemStack(Items.BOW);
        }
        if (item instanceof ItemShield) {
            return new ItemStack(Items.SHIELD);
        }
        if (item instanceof ItemFishingRod) {
            return new ItemStack(Items.FISHING_ROD);
        }
        if (item instanceof ItemShears) {
            return new ItemStack(Items.SHEARS);
        }
        if (item instanceof ItemRecord) {
            return new ItemStack(Items.RECORD_CAT);
        }
        if (item instanceof ItemPotion) {
            return new ItemStack(Items.POTIONITEM);
        }
        if (item instanceof ItemFood) {
            // The client must let its player eat it whenever the server would.
            return new ItemStack(item.getItemStackLimit(new ItemStack(item)) == 1 ? Items.MUSHROOM_STEW : Items.BREAD);
        }
        if (item instanceof ItemSeeds) {
            return new ItemStack(Items.WHEAT_SEEDS);
        }
        return ItemStack.EMPTY;
    }

    /** @return the item of a vanilla state (a door's, a sign's, a log with its wood) */
    private static ItemStack block(IBlockState state) {
        Block b = state.getBlock();
        if (b == Blocks.STANDING_SIGN || b == Blocks.WALL_SIGN) {
            return new ItemStack(Items.SIGN);
        }
        if (b == Blocks.AIR) {
            return ItemStack.EMPTY;
        }
        if (b instanceof BlockBush || b.hasTileEntity(state)) {
            return new ItemStack(b, 1, b.damageDropped(state));
        }
        ItemStack s = b.getItem(null, BlockPos.ORIGIN, state);
        return s.isEmpty() ? new ItemStack(b, 1, b.damageDropped(state)) : s;
    }

    private static Item tool(String material, Item wood, Item stone, Item iron, Item gold, Item diamond) {
        String m = material == null ? "" : material.toUpperCase(Locale.ROOT);
        return m.contains("WOOD") ? wood : m.contains("STONE") ? stone : m.contains("GOLD") ? gold : m.contains("DIAMOND") || m.contains("NETHERITE")
                ? diamond : iron;
    }

    private static Item armor(EntityEquipmentSlot slot, ItemArmor.ArmorMaterial material) {
        boolean best = material.getDamageReductionAmount(EntityEquipmentSlot.CHEST) >= 8;
        switch (slot) {
            case HEAD:
                return best ? Items.DIAMOND_HELMET : Items.IRON_HELMET;
            case CHEST:
                return best ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE;
            case LEGS:
                return best ? Items.DIAMOND_LEGGINGS : Items.IRON_LEGGINGS;
            default:
                return best ? Items.DIAMOND_BOOTS : Items.IRON_BOOTS;
        }
    }

    /** @return the vanilla boat a wood looks most like */
    static EntityBoat.Type type(BoatWood wood) {
        return wood.vanilla != null ? wood.vanilla : EntityBoat.Type.byId(NearestBlocks.species(wood.name));
    }

    private static Item boat(BoatWood wood) {
        switch (type(wood)) {
            case SPRUCE:
                return Items.SPRUCE_BOAT;
            case BIRCH:
                return Items.BIRCH_BOAT;
            case JUNGLE:
                return Items.JUNGLE_BOAT;
            case ACACIA:
                return Items.ACACIA_BOAT;
            case DARK_OAK:
                return Items.DARK_OAK_BOAT;
            default:
                return Items.BOAT;
        }
    }
}
