package com.exiledradio.backportcore.block;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.ModernPalette;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;

/**
 * Core's own blocks: today's jigsaw block ({@code backportcore:jigsaw}, with its tile entity and item; since 1.4.5),
 * and 1.21.5's test block and test instance block ({@code backportcore:test_block}, {@code
 * backportcore:test_instance_block}; since 1.8.0).
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class CoreBlocks {

    public static final ResourceLocation JIGSAW_ID = new ResourceLocation(BackportCore.MOD_ID, "jigsaw");

    public static final ResourceLocation TEST_BLOCK_ID = new ResourceLocation(BackportCore.MOD_ID, "test_block");
    public static final ResourceLocation TEST_INSTANCE_BLOCK_ID = new ResourceLocation(BackportCore.MOD_ID, "test_instance_block");

    public static BlockJigsaw jigsaw;
    public static ItemJigsaw jigsawItem;
    public static BlockTestBlock testBlock;
    public static ItemTestBlock testBlockItem;
    public static BlockTestInstance testInstanceBlock;
    public static ItemJigsaw testInstanceItem;

    private CoreBlocks() {
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        jigsaw = new BlockJigsaw();
        jigsaw.setRegistryName(JIGSAW_ID);
        jigsaw.setTranslationKey(BackportCore.MOD_ID + ".jigsaw");
        event.getRegistry().register(jigsaw);
        GameRegistry.registerTileEntity(TileEntityJigsaw.class, JIGSAW_ID);
        // A structure file's minecraft:jigsaw is this block wherever a file's block is wanted as it stands (the
        // jigsaws a template places stay their final state unless kept: ModernTemplate).
        ModernPalette.map("minecraft:jigsaw", () -> jigsaw);

        testBlock = new BlockTestBlock();
        testBlock.setRegistryName(TEST_BLOCK_ID);
        testBlock.setTranslationKey(BackportCore.MOD_ID + ".test_block");
        event.getRegistry().register(testBlock);
        GameRegistry.registerTileEntity(TileEntityTestBlock.class, TEST_BLOCK_ID);
        ModernPalette.map("minecraft:test_block", () -> testBlock);

        testInstanceBlock = new BlockTestInstance();
        testInstanceBlock.setRegistryName(TEST_INSTANCE_BLOCK_ID);
        testInstanceBlock.setTranslationKey(BackportCore.MOD_ID + ".test_instance_block");
        event.getRegistry().register(testInstanceBlock);
        GameRegistry.registerTileEntity(TileEntityTestInstance.class, TEST_INSTANCE_BLOCK_ID);
        ModernPalette.map("minecraft:test_instance_block", () -> testInstanceBlock);
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        jigsawItem = new ItemJigsaw(jigsaw);
        jigsawItem.setRegistryName(JIGSAW_ID);
        jigsawItem.setTranslationKey(BackportCore.MOD_ID + ".jigsaw");
        event.getRegistry().register(jigsawItem);

        testBlockItem = new ItemTestBlock(testBlock);
        testBlockItem.setRegistryName(TEST_BLOCK_ID);
        testBlockItem.setTranslationKey(BackportCore.MOD_ID + ".test_block");
        event.getRegistry().register(testBlockItem);

        testInstanceItem = new ItemJigsaw(testInstanceBlock);
        testInstanceItem.setRegistryName(TEST_INSTANCE_BLOCK_ID);
        testInstanceItem.setTranslationKey(BackportCore.MOD_ID + ".test_instance_block");
        event.getRegistry().register(testInstanceItem);
    }

    /** Today's game-master rule: only a player who may use operator blocks breaks one, even in creative mode. */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        net.minecraft.block.Block b = event.getState().getBlock();
        if ((b instanceof BlockJigsaw || b instanceof BlockTestBlock || b instanceof BlockTestInstance)
                && !event.getPlayer().canUseCommandBlock()) {
            event.setCanceled(true);
        }
    }
}
