package com.exiledradio.backportcore.wood;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraftforge.registries.IForgeRegistry;

/**
 * How a backport registers the blocks and items of its {@link WoodSet}s: its own {@code Content} helpers, which name
 * each one in its namespace, set its translation key, place it in the creative menu and ask for its models. Core
 * never names anything in a backport's namespace by itself.
 */
public interface WoodRegistrar {

    /** Names, registers and returns a block that axes harvest ({@code Content.block(registry, name, block, "axe")}). */
    <B extends Block> B block(IForgeRegistry<Block> registry, String name, B block);

    /** Declares a block whose blockstate file is multipart (the fence). */
    void multipart(Block block);

    /** Registers a block's item under the block's name ({@code Content.blockItem}). */
    <I extends Item> I blockItem(IForgeRegistry<Item> registry, Block block, I item);

    /** Names and registers an item of its own (the door and sign items: {@code Content.item}). */
    <I extends Item> I item(IForgeRegistry<Item> registry, String name, I item);
}
