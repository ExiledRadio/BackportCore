package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.structure.ModernPalette;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * An item tag. An entry is an item with any metadata ({@code minecraft:wool}, or {@code minecraft:wool@*}), or with one
 * metadata ({@code minecraft:wool@14}). Tools and armor keep their damage in metadata: name them without {@code @}.
 * A {@code minecraft:} name 1.12.2 lacks is read as today's ({@code minecraft:melon_slice} is melon).
 *
 * @since 1.6.0
 */
public final class ItemTag extends Tag<Item> {

    ItemTag(ResourceLocation id) {
        super(TagRegistry.ITEM, id);
    }

    /** @return true if the stack's item, with its metadata, is in the tag; false for an empty stack */
    public boolean contains(ItemStack stack) {
        return stack != null && !stack.isEmpty() && contains(stack.getItem(), stack.getMetadata());
    }

    /**
     * @return one stack per entry, for showing the tag (JEI, a tooltip): an item with every metadata has
     * {@link OreDictionary#WILDCARD_VALUE}
     */
    public List<ItemStack> stacks() {
        List<ItemStack> out = new ArrayList<ItemStack>();
        Contents<Item> c = contents();
        for (Item item : c.values) {
            if (c.whole.contains(item)) {
                out.add(new ItemStack(item, 1, OreDictionary.WILDCARD_VALUE));
            } else {
                BitSet bits = c.metas.get(item);
                for (int m = bits.nextSetBit(0); m >= 0; m = bits.nextSetBit(m + 1)) {
                    out.add(new ItemStack(item, 1, m));
                }
            }
        }
        return out;
    }

    @Override
    protected boolean add(TagEntry entry, Contents<Item> out) {
        // A data pack's vanilla id is that release's name, read through the catalog before 1.12.2's registry: a 1.20
        // pack's minecraft:grass is today's short grass, and its minecraft:stone is not granite.
        String today = Tags.todayName(entry, false);
        if (today != null && addModern(today, out)) {
            return true;
        }
        ResourceLocation rl = Tags.location(entry.id);
        if (!ForgeRegistries.ITEMS.containsKey(rl)) {
            return entry.properties == null && entry.meta == TagEntry.ANY && "minecraft".equals(rl.getNamespace())
                    && addModern(entry.id, out);
        }
        Item item = ForgeRegistries.ITEMS.getValue(rl);
        if (entry.properties != null) {
            throw new IllegalArgumentException("an item entry takes @metadata, not [properties]: " + entry);
        }
        if (entry.meta == TagEntry.ANY || entry.meta == OreDictionary.WILDCARD_VALUE) {
            out.addWhole(item);
        } else {
            out.addMeta(item, entry.meta);
        }
        return true;
    }

    /**
     * A name of today's game 1.12.2 lacks ({@code minecraft:salmon} is fish 1): {@link ModernItems}, else the item of
     * the block it names ({@link ModernPalette#legacyStates}). Since 1.7.1.
     */
    private static boolean addModern(String id, Contents<Item> out) {
        ItemStack stack = ModernItems.stack(id);
        if (stack.getItem() == Items.SPAWN_EGG) {
            // a tag holds items and metadata, and every mob's egg is one item here
            return false;
        }
        if (!stack.isEmpty()) {
            add(stack.getItem(), stack.getMetadata(), out);
            return true;
        }
        boolean any = false;
        for (IBlockState state : ModernPalette.legacyStates(id)) {
            Item item = Item.getItemFromBlock(state.getBlock());
            if (item != Items.AIR) {
                add(item, state.getBlock().damageDropped(state), out);
                any = true;
            }
        }
        if (!any) {
            Item own = Tags.family(ForgeRegistries.ITEMS, id);
            if (own != null) {
                out.addWhole(own);
                any = true;
            }
        }
        return any;
    }

    private static void add(Item item, int meta, Contents<Item> out) {
        if (item.getHasSubtypes()) {
            out.addMeta(item, meta);
        } else {
            out.addWhole(item);
        }
    }
}
