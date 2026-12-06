package com.exiledradio.backportcore.block.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.block.CoreBlocks;
import com.exiledradio.backportcore.block.TestBlockMode;
import com.exiledradio.backportcore.block.TestBlocksNetwork;
import com.exiledradio.backportcore.block.TileEntityTestBlock;
import com.exiledradio.backportcore.block.TileEntityTestInstance;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The test blocks' item models, renderer and screens. Since Core 1.8.0. */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class TestBlocksClient {

    private TestBlocksClient() {
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        for (TestBlockMode mode : TestBlockMode.values()) {
            ModelLoader.setCustomModelResourceLocation(CoreBlocks.testBlockItem, mode.ordinal(),
                    new ModelResourceLocation(BackportCore.MOD_ID + ":test_block_" + mode.getName(), "inventory"));
        }
        ModelLoader.setCustomModelResourceLocation(CoreBlocks.testInstanceItem, 0, new ModelResourceLocation(CoreBlocks.TEST_INSTANCE_BLOCK_ID,
                "inventory"));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityTestInstance.class, new TestInstanceRenderer());
    }

    /** Today's {@code openTestBlock}. */
    public static void openTestBlock(BlockPos pos) {
        Minecraft mc = Minecraft.getMinecraft();
        TileEntity te = mc.world == null ? null : mc.world.getTileEntity(pos);
        if (te instanceof TileEntityTestBlock) {
            mc.displayGuiScreen(new TestBlockScreen((TileEntityTestBlock) te));
        }
    }

    /** Today's {@code openTestInstanceBlock}. */
    public static void openTestInstanceBlock(BlockPos pos) {
        Minecraft mc = Minecraft.getMinecraft();
        TileEntity te = mc.world == null ? null : mc.world.getTileEntity(pos);
        if (te instanceof TileEntityTestInstance) {
            mc.displayGuiScreen(new TestInstanceScreen((TileEntityTestInstance) te));
        }
    }

    /** Today's {@code handleTestInstanceBlockStatus}: shown on the open test instance screen. */
    public static void status(TestBlocksNetwork.InstanceStatus message) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(() -> {
            if (mc.currentScreen instanceof TestInstanceScreen) {
                ((TestInstanceScreen) mc.currentScreen).setStatus(message.status(), message.size());
            }
        });
    }
}
