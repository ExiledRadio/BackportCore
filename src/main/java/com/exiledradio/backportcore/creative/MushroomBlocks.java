package com.exiledradio.backportcore.creative;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.presentation.LookArea;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.text.translation.I18n;
import net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 1.12.2 blocks with an item but no creative tab that 1.13 put in Decorations (and 1.19.3 in Natural Blocks): the
 * brown and red mushroom blocks, the mushroom stem (the brown block at meta 15, {@link MushroomStem}), farmland and the
 * dirt path. Hooks of patch P122 ({@code asm.ItemBlockTransformer}). Since Core 1.7.0.
 *
 * <ul>
 *   <li>{@link #subItems}: with the inventory part of the look at 1.13 or later, the items list themselves for
 *       Decorations and the search tab (so 1.19.3's tabs, the search tree and the search tab's own list find them).
 *       At 1.12.2's look vanilla's listing (none) is kept.</li>
 *   <li>{@link #translationKey}: their 1.13 names, Brown Mushroom Block, Red Mushroom Block and Mushroom Stem, where
 *       the language has them ({@code look/1.13/vanilla_text}); 1.12.2's "Mushroom" otherwise.</li>
 *   <li>{@link #fuel}: the mushroom blocks are not furnace fuel, as in 1.13 and later (1.12.2 burns any
 *       {@code Material.WOOD} item block for 300 ticks).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class MushroomBlocks {

    /** The version whose creative menu lists them (1.13, Decorations). */
    public static final String VERSION = "1.13";

    static final String BROWN_KEY = "tile.brownMushroomBlock";
    static final String RED_KEY = "tile.redMushroomBlock";
    static final String STEM_KEY = "tile.mushroomStem";

    private MushroomBlocks() {
    }

    /** @return true while the creative menu lists them: on a client whose inventory looks like 1.13 or later */
    public static boolean listed() {
        return FMLCommonHandler.instance().getSide().isClient() && Presentation.isAtLeast(LookArea.INVENTORY, VERSION);
    }

    /** P122-sub: head of {@code ItemBlock.getSubItems}. @return true when the stacks were listed here */
    public static boolean subItems(ItemBlock item, CreativeTabs tab, NonNullList<ItemStack> items) {
        Block block = item.getBlock();
        if (block != Blocks.BROWN_MUSHROOM_BLOCK && block != Blocks.RED_MUSHROOM_BLOCK && block != Blocks.FARMLAND
                && block != Blocks.GRASS_PATH) {
            return false;
        }
        if ((tab != CreativeTabs.DECORATIONS && tab != CreativeTabs.SEARCH) || !listed()) {
            return false;
        }
        items.add(new ItemStack(item));
        if (block == Blocks.BROWN_MUSHROOM_BLOCK) {
            items.add(new ItemStack(item, 1, MushroomStem.META));
        }
        return true;
    }

    /**
     * P122-name: head of {@code ItemBlock.getTranslationKey(ItemStack)}. @return the stack's 1.13 key when the
     * language has it, or null for vanilla's ({@code tile.mushroom})
     */
    @SuppressWarnings("deprecation")
    public static String translationKey(ItemBlock item, ItemStack stack) {
        Block block = item.getBlock();
        String key;
        if (block == Blocks.BROWN_MUSHROOM_BLOCK) {
            key = stack.getMetadata() == MushroomStem.META ? STEM_KEY : BROWN_KEY;
        } else if (block == Blocks.RED_MUSHROOM_BLOCK) {
            key = stack.getMetadata() == MushroomStem.META ? STEM_KEY : RED_KEY;
        } else {
            return null;
        }
        return I18n.canTranslate(key + ".name") ? key : null;
    }

    /** @return true for a brown or red mushroom block stack (any meta, the stem included) */
    public static boolean isMushroomBlock(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        return item == Item.getItemFromBlock(Blocks.BROWN_MUSHROOM_BLOCK) || item == Item.getItemFromBlock(Blocks.RED_MUSHROOM_BLOCK);
    }

    /** 1.13 and later: the mushroom blocks and the stem burn for nothing (1.12.2: 300 ticks, as wood). */
    @SubscribeEvent
    public static void fuel(FurnaceFuelBurnTimeEvent event) {
        if (isMushroomBlock(event.getItemStack())) {
            event.setBurnTime(0);
        }
    }
}
