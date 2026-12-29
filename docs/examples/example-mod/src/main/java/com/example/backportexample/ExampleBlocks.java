package com.example.backportexample;

import com.example.backportexample.blocks.BlockBronze;
import com.example.backportexample.blocks.BlockListener;
import com.example.backportexample.blocks.BlockPedestal;
import com.exiledradio.backportcore.block.ModernWall;
import com.exiledradio.backportcore.creative.CreativePlacement;

import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;

import java.util.ArrayList;
import java.util.List;

/** Every block and item of this mod, and their places in the creative tabs. */
@Mod.EventBusSubscriber(modid = ExampleMod.MOD_ID)
public final class ExampleBlocks {

    public static final List<Block> BLOCKS = new ArrayList<Block>();
    public static final List<Item> ITEMS = new ArrayList<Item>();

    public static Block marble;
    /** A wall as today's game has them: low and tall sides, no post on a straight run, and it holds water. */
    public static Block marbleWall;
    public static Block pedestal;
    public static Block bronze, exposedBronze, weatheredBronze, oxidizedBronze, waxedBronze;
    public static Block listener;
    public static Item springBoots;

    private ExampleBlocks() {
    }

    @SubscribeEvent
    public static void blocks(RegistryEvent.Register<Block> event) {
        marble = add("marble", new Marble());
        marbleWall = add("marble_wall", new ModernWall(marble.getDefaultState())); // takes marble's sound and hardness
        pedestal = add("pedestal", new BlockPedestal());
        bronze = add("bronze", new BlockBronze(true));
        exposedBronze = add("exposed_bronze", new BlockBronze(true));
        weatheredBronze = add("weathered_bronze", new BlockBronze(true));
        oxidizedBronze = add("oxidized_bronze", new BlockBronze(false));
        waxedBronze = add("waxed_bronze", new BlockBronze(false));
        listener = add("listener", new BlockListener());
        for (Block b : BLOCKS) {
            event.getRegistry().register(b);
        }
        GameRegistry.registerTileEntity(BlockListener.Tile.class, listener.getRegistryName());
    }

    @SubscribeEvent
    public static void items(RegistryEvent.Register<Item> event) {
        for (Block b : BLOCKS) {
            ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        }
        springBoots = new ItemSpringBoots().setRegistryName("spring_boots").setTranslationKey(ExampleMod.MOD_ID + ".spring_boots");
        ITEMS.add(springBoots);
        for (Item i : ITEMS) {
            event.getRegistry().register(i);
        }

        // Creative tabs. The third word is the vanilla item to stand beside, by its name in today's game.
        CreativePlacement.placeAfter(marble, 0, CreativeTabs.BUILDING_BLOCKS, "minecraft:polished_andesite");
        CreativePlacement.placeAfter(marbleWall, 0, CreativeTabs.DECORATIONS, "minecraft:mossy_cobblestone_wall");
        CreativePlacement.placeAfter(pedestal, 0, CreativeTabs.DECORATIONS, "minecraft:enchanting_table");
        for (Block b : new Block[] {bronze, exposedBronze, weatheredBronze, oxidizedBronze, waxedBronze}) {
            CreativePlacement.placeAfter(b, 0, CreativeTabs.BUILDING_BLOCKS, "minecraft:gold_block");
        }
        CreativePlacement.placeAfter(listener, 0, CreativeTabs.REDSTONE, "minecraft:daylight_detector");
        CreativePlacement.placeAfter(springBoots, 0, CreativeTabs.COMBAT, "minecraft:leather_boots");
    }

    private static Block add(String name, Block block) {
        block.setRegistryName(ExampleMod.MOD_ID, name).setTranslationKey(ExampleMod.MOD_ID + "." + name);
        BLOCKS.add(block);
        return block;
    }

    /** An ordinary block, nothing of Core's in it. */
    private static final class Marble extends Block {
        Marble() {
            super(Material.ROCK);
            setHardness(1.5F);
            setResistance(10.0F);
            setSoundType(SoundType.STONE);
        }
    }
}
